package com.example.core.network

import com.example.core.files.AudioUtils
import com.example.core.model.ApiProtocol
import com.example.core.model.AttachmentKind
import com.example.core.model.AuthMethod
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.CustomHeader
import com.example.core.model.MessageAttachment
import com.example.core.model.MessageRole
import com.example.core.model.ModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed interface StreamEvent {
    data class ConnectionAdapted(val updatedConnection: ConnectionConfig) : StreamEvent
    data class Delta(val textDelta: String = "", val reasoningDelta: String = "") : StreamEvent
    data class Completed(
        val fullText: String,
        val fullReasoning: String,
        val promptTokens: Int? = null,
        val completionTokens: Int? = null,
        val latencyMs: Long
    ) : StreamEvent
    data class Failed(
        val message: String,
        val httpCode: Int? = null,
        val isAuthError: Boolean = false,
        val isRateLimited: Boolean = false,
        val isNetworkError: Boolean = false
    ) : StreamEvent
}

data class RequestSanitization(
    val dropTemperature: Boolean = false,
    val dropTopP: Boolean = false,
    val useMaxCompletionTokens: Boolean = false,
    val forceNonStreaming: Boolean = false
)

data class GatewayRetryDecision(
    val connection: ConnectionConfig,
    val sanitization: RequestSanitization,
    val adapted: Boolean
)

object GatewayCompatibility {
    private const val COMPATIBLE_CLIENT_USER_AGENT = "opencode/1.0.0"
    private const val CLAUDE_CODE_USER_AGENT = "claude-cli/2.1.2 (external, cli)"
    private const val CLAUDE_CODE_SYSTEM_PREFIX = "You are Claude Code, Anthropic's official CLI for Claude."
    private val AUTO_MANAGED_USER_AGENTS = setOf(
        COMPATIBLE_CLIENT_USER_AGENT.lowercase(),
        CLAUDE_CODE_USER_AGENT.lowercase()
    )

    fun normalizeConnectionInput(
        connection: ConnectionConfig,
        plainApiKey: String
    ): ConnectionConfig {
        val normalizedBase = EndpointResolver.normalizeBaseUrl(connection.baseUrl).ifEmpty { connection.baseUrl.trim() }
        var updated = if (normalizedBase != connection.baseUrl) {
            connection.copy(baseUrl = normalizedBase)
        } else {
            connection
        }
        if (updated.customEndpointPath.isBlank() &&
            updated.protocol == ApiProtocol.OPENAI_CHAT_COMPLETIONS &&
            updated.authMethod == AuthMethod.BEARER_TOKEN
        ) {
            val inferred = EndpointResolver.inferProviderDefaults(updated.baseUrl, plainApiKey)
            if (inferred != null) {
                updated = updated.copy(protocol = inferred.first, authMethod = inferred.second)
            }
        }
        return updated
    }

    fun currentUserAgent(connection: ConnectionConfig): String =
        connection.customHeaders.firstOrNull {
            it.enabled && it.name.equals("User-Agent", ignoreCase = true)
        }?.value?.trim().orEmpty()

    fun hasUserDefinedUserAgent(connection: ConnectionConfig): Boolean {
        val ua = currentUserAgent(connection)
        return ua.isNotEmpty() && ua.lowercase() !in AUTO_MANAGED_USER_AGENTS
    }

    fun shouldFallbackToResponsesApi(
        connection: ConnectionConfig,
        httpCode: Int,
        rawBody: String
    ): Boolean {
        if (connection.protocol != ApiProtocol.OPENAI_CHAT_COMPLETIONS) return false
        if (connection.customEndpointPath.isNotBlank()) return false
        if (httpCode !in listOf(400, 404, 405, 501)) return false
        val lower = rawBody.lowercase()
        return lower.contains("chat_completions_disabled") ||
            (lower.contains("/v1/responses") && lower.contains("responses")) ||
            (lower.contains("use responses") || lower.contains("responses api"))
    }

    fun isClaudeCodeOnlyError(rawBody: String): Boolean {
        val lower = rawBody.lowercase()
        val mentionsClaudeCode = lower.contains("claude code") ||
            lower.contains("claude-code") ||
            (lower.contains("claude") && lower.contains("client_not_allowed"))
        return mentionsClaudeCode && !lower.contains("opencode") && !lower.contains("codex")
    }

    fun requiresClaudeCodeCompat(connection: ConnectionConfig): Boolean =
        currentUserAgent(connection).startsWith("claude-cli/", ignoreCase = true)

    fun shouldRetryWithClaudeCodeCompat(
        connection: ConnectionConfig,
        httpCode: Int,
        rawBody: String
    ): Boolean {
        if (httpCode != 403 && httpCode != 400 && httpCode != 401) return false
        if (requiresClaudeCodeCompat(connection)) return false
        if (hasUserDefinedUserAgent(connection)) return false
        return isClaudeCodeOnlyError(rawBody)
    }

    fun shouldRetryWithCompatibleUserAgent(
        connection: ConnectionConfig,
        httpCode: Int,
        rawBody: String
    ): Boolean {
        if (httpCode != 403 && httpCode != 400 && httpCode != 401) return false
        if (hasUserDefinedUserAgent(connection)) return false
        if (currentUserAgent(connection).equals(COMPATIBLE_CLIENT_USER_AGENT, ignoreCase = true)) return false
        val lower = rawBody.lowercase()
        return lower.contains("client_not_allowed") ||
            (lower.contains("codex") && lower.contains("claude code") && lower.contains("opencode"))
    }

    fun applyResponsesFallback(connection: ConnectionConfig): ConnectionConfig =
        connection.copy(protocol = ApiProtocol.OPENAI_RESPONSES)

    fun applyCompatibleUserAgent(connection: ConnectionConfig): ConnectionConfig {
        val filtered = connection.customHeaders.filterNot {
            it.name.equals("User-Agent", ignoreCase = true) ||
                (it.name.equals("x-app", ignoreCase = true) && it.value.equals("cli", ignoreCase = true))
        }
        return connection.copy(
            customHeaders = filtered + CustomHeader(
                name = "User-Agent",
                value = COMPATIBLE_CLIENT_USER_AGENT,
                enabled = true
            )
        )
    }

    fun applyClaudeCodeCompat(connection: ConnectionConfig): ConnectionConfig {
        val filtered = connection.customHeaders.filterNot {
            it.name.equals("User-Agent", ignoreCase = true) ||
                it.name.equals("x-app", ignoreCase = true)
        }
        return connection.copy(
            customHeaders = filtered + listOf(
                CustomHeader(
                    name = "User-Agent",
                    value = CLAUDE_CODE_USER_AGENT,
                    enabled = true
                ),
                CustomHeader(
                    name = "x-app",
                    value = "cli",
                    enabled = true
                )
            )
        )
    }

    fun detectExplicitAuthSchemeMismatch(
        connection: ConnectionConfig,
        httpCode: Int,
        rawBody: String
    ): ConnectionConfig? {
        if (httpCode != 401 && httpCode != 403) return null
        val lower = rawBody.lowercase()
        return when {
            (lower.contains("x-api-key") || lower.contains("anthropic-version")) &&
                connection.authMethod != AuthMethod.X_API_KEY -> {
                val nextProtocol = if (connection.customEndpointPath.isBlank() && lower.contains("anthropic")) {
                    ApiProtocol.ANTHROPIC_MESSAGES
                } else {
                    connection.protocol
                }
                connection.copy(protocol = nextProtocol, authMethod = AuthMethod.X_API_KEY)
            }
            (lower.contains("api-key") && !lower.contains("x-api-key") &&
                (lower.contains("header") || lower.contains("missing") || lower.contains("azure"))) &&
                (connection.authMethod != AuthMethod.CUSTOM_HEADER ||
                    !connection.authHeaderName.equals("api-key", ignoreCase = true)) ->
                connection.copy(authMethod = AuthMethod.CUSTOM_HEADER, authHeaderName = "api-key")
            (lower.contains("query param") ||
                lower.contains("url parameter") ||
                lower.contains("api_key_invalid") ||
                (lower.contains("googleapis") && lower.contains("key"))) &&
                connection.authMethod != AuthMethod.QUERY_PARAM ->
                connection.copy(authMethod = AuthMethod.QUERY_PARAM, authQueryParamName = "key")
            (lower.contains("bearer") && (lower.contains("authorization") || lower.contains("header"))) &&
                connection.authMethod != AuthMethod.BEARER_TOKEN ->
                connection.copy(authMethod = AuthMethod.BEARER_TOKEN)
            else -> null
        }
    }

    fun stateKey(conn: ConnectionConfig, sanitization: RequestSanitization = RequestSanitization()): String =
        buildString {
            append(conn.protocol.name).append('|')
            append(conn.authMethod.name).append('|')
            append(conn.authHeaderName.lowercase()).append('|')
            append(conn.authQueryParamName.lowercase()).append('|')
            append(conn.customModelsEndpointPath).append('|')
            append(currentUserAgent(conn).lowercase()).append('|')
            append(sanitization.dropTemperature).append(',')
            append(sanitization.dropTopP).append(',')
            append(sanitization.useMaxCompletionTokens).append(',')
            append(sanitization.forceNonStreaming)
        }

    fun decideNextAttempt(
        currentConn: ConnectionConfig,
        currentSanitization: RequestSanitization,
        modelId: String,
        httpCode: Int,
        rawBody: String,
        stream: Boolean,
        visitedKeys: Set<String>
    ): GatewayRetryDecision? {
        val lower = rawBody.lowercase()
        val modelLower = modelId.lowercase()

        fun acceptConn(candidate: ConnectionConfig): GatewayRetryDecision? {
            val key = stateKey(candidate, currentSanitization)
            if (key in visitedKeys) return null
            return GatewayRetryDecision(
                connection = candidate,
                sanitization = currentSanitization,
                adapted = candidate != currentConn
            )
        }

        // 1. Explicit auth header / query-param mismatch (never trigger on generic invalid-key 401)
        detectExplicitAuthSchemeMismatch(currentConn, httpCode, rawBody)?.let { candidate ->
            acceptConn(candidate)?.let { return it }
        }

        // 2. Client / User-Agent gating (supports swapping in BOTH directions between Claude Code & OpenCode/Codex)
        if (httpCode in listOf(400, 401, 403) && !hasUserDefinedUserAgent(currentConn)) {
            if (isClaudeCodeOnlyError(rawBody)) {
                acceptConn(applyClaudeCodeCompat(currentConn))?.let { return it }
            }
            if (lower.contains("client_not_allowed") ||
                (lower.contains("codex") && lower.contains("claude code")) ||
                (lower.contains("opencode") && lower.contains("client"))
            ) {
                acceptConn(applyCompatibleUserAgent(currentConn))?.let { return it }
                acceptConn(applyClaudeCodeCompat(currentConn))?.let { return it }
            }
        }

        // 3. Bidirectional protocol / endpoint fallback when user has not locked customEndpointPath
        if (currentConn.customEndpointPath.isBlank() && httpCode in listOf(400, 404, 405, 501)) {
            val explicitModelMissing = lower.contains("model") &&
                (lower.contains("does not exist") || lower.contains("no such model") || lower.contains("model_not_found")) &&
                !lower.contains("/v1/") && !lower.contains("endpoint") && !lower.contains("protocol")

            if (!explicitModelMissing) {
                when (currentConn.protocol) {
                    ApiProtocol.OPENAI_CHAT_COMPLETIONS -> {
                        if (shouldFallbackToResponsesApi(currentConn, httpCode, rawBody) ||
                            (httpCode in listOf(404, 405) &&
                                (modelLower.contains("codex") || lower.contains("responses") || lower.contains("unrecognized request")))
                        ) {
                            acceptConn(applyResponsesFallback(currentConn))?.let { return it }
                        }
                        if (lower.contains("/v1/messages") ||
                            lower.contains("anthropic") ||
                            (modelLower.contains("claude") && (httpCode in listOf(404, 405) || lower.contains("unsupported") || lower.contains("not support")))
                        ) {
                            val nextAuth = if (lower.contains("x-api-key")) AuthMethod.X_API_KEY else currentConn.authMethod
                            acceptConn(currentConn.copy(protocol = ApiProtocol.ANTHROPIC_MESSAGES, authMethod = nextAuth))?.let { return it }
                        }
                    }
                    ApiProtocol.OPENAI_RESPONSES -> {
                        if (lower.contains("chat/completions") ||
                            lower.contains("unsupported") ||
                            lower.contains("not supported") ||
                            lower.contains("unrecognized") ||
                            lower.contains("unknown") ||
                            httpCode in listOf(404, 405, 501) ||
                            modelLower.contains("claude") ||
                            modelLower.contains("gemini") ||
                            modelLower.contains("deepseek")
                        ) {
                            acceptConn(currentConn.copy(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS))?.let { return it }
                        }
                    }
                    ApiProtocol.ANTHROPIC_MESSAGES -> {
                        if (lower.contains("chat/completions") ||
                            lower.contains("openai") ||
                            httpCode in listOf(404, 405, 501) ||
                            lower.contains("unrecognized") ||
                            !modelLower.contains("claude")
                        ) {
                            val nextAuth = if (lower.contains("bearer") || currentConn.authMethod == AuthMethod.X_API_KEY && httpCode in listOf(404, 405)) {
                                if (lower.contains("bearer")) AuthMethod.BEARER_TOKEN else currentConn.authMethod
                            } else {
                                currentConn.authMethod
                            }
                            acceptConn(currentConn.copy(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS, authMethod = nextAuth))?.let { return it }
                        }
                    }
                    ApiProtocol.GOOGLE_GEMINI -> {
                        if (httpCode in listOf(404, 405, 501) && !lower.contains("googleapis")) {
                            val nextAuth = if (currentConn.authMethod == AuthMethod.QUERY_PARAM) AuthMethod.BEARER_TOKEN else currentConn.authMethod
                            acceptConn(currentConn.copy(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS, authMethod = nextAuth))?.let { return it }
                        }
                    }
                }
            }
        }

        // 4. Model-specific HTTP 400 parameter sanitization (reasoning models / strict relays)
        if (httpCode == 400) {
            var nextSan = currentSanitization
            if (lower.contains("max_tokens") &&
                (lower.contains("max_completion_tokens") || lower.contains("unsupported") || lower.contains("not supported") || lower.contains("use 'max_completion_tokens'"))
            ) {
                nextSan = nextSan.copy(useMaxCompletionTokens = true)
            }
            if (lower.contains("temperature") &&
                (lower.contains("unsupported") || lower.contains("not supported") || lower.contains("default (1)") || lower.contains("only support") || lower.contains("invalid"))
            ) {
                nextSan = nextSan.copy(dropTemperature = true)
            }
            if (lower.contains("top_p") &&
                (lower.contains("unsupported") || lower.contains("not supported") || lower.contains("invalid"))
            ) {
                nextSan = nextSan.copy(dropTopP = true)
            }
            if (stream && !nextSan.forceNonStreaming &&
                lower.contains("stream") &&
                (lower.contains("unsupported") || lower.contains("not supported") || lower.contains("must be false") || lower.contains("cannot stream"))
            ) {
                nextSan = nextSan.copy(forceNonStreaming = true)
            }

            if (nextSan != currentSanitization) {
                val key = stateKey(currentConn, nextSan)
                if (key !in visitedKeys) {
                    return GatewayRetryDecision(
                        connection = currentConn,
                        sanitization = nextSan,
                        adapted = false
                    )
                }
            }
        }

        return null
    }

    fun clearAutoManagedClientHeaders(connection: ConnectionConfig): ConnectionConfig {
        val filtered = connection.customHeaders.filterNot {
            (it.name.equals("User-Agent", ignoreCase = true) && it.value.trim().lowercase() in AUTO_MANAGED_USER_AGENTS) ||
                (it.name.equals("x-app", ignoreCase = true) && it.value.trim().equals("cli", ignoreCase = true))
        }
        return if (filtered.size == connection.customHeaders.size) connection else connection.copy(customHeaders = filtered)
    }

    fun applyEffectiveSystemPrompt(connection: ConnectionConfig, systemPrompt: String): String {
        if (!requiresClaudeCodeCompat(connection)) return systemPrompt
        if (systemPrompt.contains("You are Claude Code", ignoreCase = true)) return systemPrompt
        return if (systemPrompt.isBlank()) {
            CLAUDE_CODE_SYSTEM_PREFIX
        } else {
            "$CLAUDE_CODE_SYSTEM_PREFIX\n\n$systemPrompt"
        }
    }
}

object HttpClientProvider {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

class UniversalAiClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client
) {

    fun sendChat(
        connection: ConnectionConfig,
        plainApiKey: String,
        modelId: String,
        modelConfig: ModelConfig?,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean
    ): Flow<StreamEvent> = callbackFlow {
        val startNs = System.nanoTime()
        var currentCall: Call? = null

        try {
            val urlError = EndpointResolver.validateBaseUrl(connection.baseUrl)
            if (urlError != null) {
                trySend(StreamEvent.Failed(message = urlError))
                close()
                return@callbackFlow
            }

            var effectiveConn = GatewayCompatibility.normalizeConnectionInput(connection, plainApiKey)
            var sanitization = RequestSanitization()
            var adapted = effectiveConn != connection
            val visitedKeys = mutableSetOf(GatewayCompatibility.stateKey(effectiveConn, sanitization))
            var effectiveStream = stream && !sanitization.forceNonStreaming

            var response = executeChatCall(
                connection = effectiveConn,
                plainApiKey = plainApiKey,
                modelId = modelId,
                modelConfig = modelConfig,
                messages = messages,
                systemPrompt = systemPrompt,
                stream = effectiveStream,
                sanitization = sanitization
            ) { call -> currentCall = call }

            repeat(5) {
                if (response.isSuccessful) return@repeat
                val rawErr = response.body?.string().orEmpty()
                val errCode = response.code
                response.close()

                val decision = GatewayCompatibility.decideNextAttempt(
                    currentConn = effectiveConn,
                    currentSanitization = sanitization,
                    modelId = modelId,
                    httpCode = errCode,
                    rawBody = rawErr,
                    stream = effectiveStream,
                    visitedKeys = visitedKeys
                )

                if (decision == null) {
                    val parsedMsg = ErrorParser.extractApiError(errCode, rawErr)
                    trySend(
                        StreamEvent.Failed(
                            message = parsedMsg,
                            httpCode = errCode,
                            isAuthError = errCode == 401 || errCode == 403,
                            isRateLimited = errCode == 429
                        )
                    )
                    close()
                    return@callbackFlow
                }

                effectiveConn = decision.connection
                sanitization = decision.sanitization
                if (decision.adapted) adapted = true
                visitedKeys.add(GatewayCompatibility.stateKey(effectiveConn, sanitization))
                effectiveStream = stream && !sanitization.forceNonStreaming

                response = executeChatCall(
                    connection = effectiveConn,
                    plainApiKey = plainApiKey,
                    modelId = modelId,
                    modelConfig = modelConfig,
                    messages = messages,
                    systemPrompt = systemPrompt,
                    stream = effectiveStream,
                    sanitization = sanitization
                ) { call -> currentCall = call }
            }

            response.use { resp ->
                if (!resp.isSuccessful) {
                    val rawErr = resp.body?.string().orEmpty()
                    val parsedMsg = ErrorParser.extractApiError(resp.code, rawErr)
                    trySend(
                        StreamEvent.Failed(
                            message = parsedMsg,
                            httpCode = resp.code,
                            isAuthError = resp.code == 401 || resp.code == 403,
                            isRateLimited = resp.code == 429
                        )
                    )
                    close()
                    return@callbackFlow
                }

                if (adapted) {
                    trySend(StreamEvent.ConnectionAdapted(effectiveConn))
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val body = resp.body
                if (body == null) {
                    trySend(StreamEvent.Failed("Empty response body from server", httpCode = resp.code))
                    close()
                    return@callbackFlow
                }

                val activeProtocol = effectiveConn.protocol
                val isSse = effectiveStream && (contentType.contains("text/event-stream") || contentType.contains("event-stream") || activeProtocol == ApiProtocol.GOOGLE_GEMINI)
                if (isSse) {
                    val accText = StringBuilder()
                    val accReasoning = StringBuilder()
                    var promptTokens: Int? = null
                    var completionTokens: Int? = null

                    val source = body.source()
                    val dataBuffer = StringBuilder()

                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (line.isEmpty()) {
                            if (dataBuffer.isNotEmpty()) {
                                val payload = dataBuffer.toString().trim()
                                dataBuffer.clear()
                                if (payload == "[DONE]") break
                                val parsed = ResponseParser.parseStreamChunk(activeProtocol, payload)
                                if (parsed.error != null) {
                                    trySend(StreamEvent.Failed(parsed.error))
                                    close()
                                    return@callbackFlow
                                }
                                if (parsed.textDelta.isNotEmpty() || parsed.reasoningDelta.isNotEmpty()) {
                                    accText.append(parsed.textDelta)
                                    accReasoning.append(parsed.reasoningDelta)
                                    trySend(StreamEvent.Delta(parsed.textDelta, parsed.reasoningDelta))
                                }
                                if (parsed.promptTokens != null) promptTokens = parsed.promptTokens
                                if (parsed.completionTokens != null) completionTokens = parsed.completionTokens
                            }
                        } else if (line.startsWith("data:")) {
                            val chunk = line.removePrefix("data:").trimStart()
                            if (chunk == "[DONE]") break
                            if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                            dataBuffer.append(chunk)
                        } else if (line.startsWith("{")) {
                            // Some OpenAI/Ollama gateways emit NDJSON lines without "data:" prefix
                            val parsed = ResponseParser.parseStreamChunk(activeProtocol, line)
                            if (parsed.error != null) {
                                trySend(StreamEvent.Failed(parsed.error))
                                close()
                                return@callbackFlow
                            }
                            if (parsed.textDelta.isNotEmpty() || parsed.reasoningDelta.isNotEmpty()) {
                                accText.append(parsed.textDelta)
                                accReasoning.append(parsed.reasoningDelta)
                                trySend(StreamEvent.Delta(parsed.textDelta, parsed.reasoningDelta))
                            }
                            if (parsed.promptTokens != null) promptTokens = parsed.promptTokens
                            if (parsed.completionTokens != null) completionTokens = parsed.completionTokens
                        }
                    }

                    // Flush trailing SSE buffer if stream closed without blank line
                    if (dataBuffer.isNotEmpty()) {
                        val payload = dataBuffer.toString().trim()
                        if (payload != "[DONE]") {
                            val parsed = ResponseParser.parseStreamChunk(activeProtocol, payload)
                            if (parsed.error != null) {
                                trySend(StreamEvent.Failed(parsed.error))
                                close()
                                return@callbackFlow
                            }
                            if (parsed.textDelta.isNotEmpty() || parsed.reasoningDelta.isNotEmpty()) {
                                accText.append(parsed.textDelta)
                                accReasoning.append(parsed.reasoningDelta)
                                trySend(StreamEvent.Delta(parsed.textDelta, parsed.reasoningDelta))
                            }
                            if (parsed.promptTokens != null) promptTokens = parsed.promptTokens
                            if (parsed.completionTokens != null) completionTokens = parsed.completionTokens
                        }
                    }

                    val latencyMs = (System.nanoTime() - startNs) / 1_000_000
                    trySend(
                        StreamEvent.Completed(
                            fullText = accText.toString(),
                            fullReasoning = accReasoning.toString(),
                            promptTokens = promptTokens,
                            completionTokens = completionTokens,
                            latencyMs = latencyMs
                        )
                    )
                } else {
                    val raw = body.string()
                    val trimmedRaw = raw.trimStart()
                    if (effectiveStream && (trimmedRaw.startsWith("data:") || trimmedRaw.startsWith("event:"))) {
                        // Proxy returned SSE text under non-event-stream Content-Type
                        val sseParsed = ResponseParser.parseSseTextPayload(activeProtocol, raw)
                        if (sseParsed.error != null) {
                            trySend(StreamEvent.Failed(sseParsed.error, httpCode = resp.code))
                        } else {
                            val latencyMs = (System.nanoTime() - startNs) / 1_000_000
                            trySend(
                                StreamEvent.Completed(
                                    fullText = sseParsed.textDelta,
                                    fullReasoning = sseParsed.reasoningDelta,
                                    promptTokens = sseParsed.promptTokens,
                                    completionTokens = sseParsed.completionTokens,
                                    latencyMs = latencyMs
                                )
                            )
                        }
                    } else {
                        val parsed = ResponseParser.parseFullResponse(activeProtocol, raw)
                        if (parsed.error != null) {
                            trySend(StreamEvent.Failed(parsed.error, httpCode = resp.code))
                        } else {
                            val latencyMs = (System.nanoTime() - startNs) / 1_000_000
                            trySend(
                                StreamEvent.Completed(
                                    fullText = parsed.textDelta,
                                    fullReasoning = parsed.reasoningDelta,
                                    promptTokens = parsed.promptTokens,
                                    completionTokens = parsed.completionTokens,
                                    latencyMs = latencyMs
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            currentCall?.cancel()
            throw e
        } catch (e: IOException) {
            if (currentCall?.isCanceled() != true) {
                trySend(
                    StreamEvent.Failed(
                        message = ErrorParser.classifyNetworkException(e),
                        isNetworkError = true
                    )
                )
            }
        } catch (e: Exception) {
            trySend(StreamEvent.Failed(message = e.message ?: "Unexpected error"))
        }

        close()
        awaitClose {
            currentCall?.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun executeChatCall(
        connection: ConnectionConfig,
        plainApiKey: String,
        modelId: String,
        modelConfig: ModelConfig?,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        sanitization: RequestSanitization = RequestSanitization(),
        onCallCreated: (Call) -> Unit
    ): okhttp3.Response {
        val resolved = EndpointResolver.resolveChatEndpoint(
            connection = connection,
            modelId = modelId,
            streaming = stream,
            plainApiKey = plainApiKey
        )
        val headers = EndpointResolver.buildHeaders(connection, plainApiKey)
        val effectiveSystemPrompt = GatewayCompatibility.applyEffectiveSystemPrompt(connection, systemPrompt)
        val bodyJson = RequestBuilder.buildChatPayload(
            protocol = connection.protocol,
            modelId = modelId,
            messages = messages,
            systemPrompt = effectiveSystemPrompt,
            stream = stream,
            connectionParamsJson = connection.customParametersJson,
            modelParamsJson = modelConfig?.additionalParamsJson ?: "{}",
            modelConfig = modelConfig,
            sanitization = sanitization
        )
        val requestBuilder = Request.Builder()
            .url(resolved.url)
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        headers.forEach { (k, v) -> requestBuilder.header(k, v) }

        val call = httpClient.newCall(requestBuilder.build())
        onCallCreated(call)
        return call.execute()
    }

    suspend fun transcribeAudio(
        connection: ConnectionConfig,
        plainApiKey: String,
        audioFile: File,
        languageCode: String? = null,
        preferredSttModels: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        val urlError = EndpointResolver.validateBaseUrl(connection.baseUrl)
        if (urlError != null) return@withContext Result.failure(IllegalArgumentException(urlError))
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Audio file is empty or missing"))
        }

        val normalizedConn = GatewayCompatibility.normalizeConnectionInput(connection, plainApiKey)
        if (normalizedConn.protocol == ApiProtocol.GOOGLE_GEMINI) {
            val gemModel = normalizedConn.defaultModelId.trim()
                .takeIf { it.contains("gemini", ignoreCase = true) }
                ?: "gemini-2.5-flash"
            return@withContext transcribeAudioViaChatModel(normalizedConn, plainApiKey, gemModel, null, audioFile)
        }

        val candidateModels = (preferredSttModels + listOf("whisper-1", "gpt-4o-mini-transcribe", "gpt-4o-transcribe"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        // Strip Claude-specific auto headers (claude-cli / x-app) so Whisper /v1/audio/transcriptions is not blocked on multi-model gateways
        var activeConn = GatewayCompatibility.clearAutoManagedClientHeaders(normalizedConn)
        var lastError = "Audio transcription failed"

        for (sttModel in candidateModels) {
            var attempt = 0
            while (attempt < 3) {
                attempt++
                val resolved = EndpointResolver.resolveAudioTranscriptionEndpoint(activeConn, plainApiKey)
                val headers = EndpointResolver.buildHeaders(activeConn, plainApiKey)
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        audioFile.name.ifBlank { "voice.wav" },
                        audioFile.asRequestBody("audio/wav".toMediaType())
                    )
                    .addFormDataPart("model", sttModel)
                    .apply {
                        if (!languageCode.isNullOrBlank()) {
                            addFormDataPart("language", languageCode)
                        }
                    }
                    .build()

                val reqBuilder = Request.Builder()
                    .url(resolved.url)
                    .post(multipart)
                headers.forEach { (k, v) -> reqBuilder.header(k, v) }

                try {
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            val parsedText = try {
                                val json = JSONObject(raw)
                                json.optString("text").ifBlank { json.optString("transcript") }
                            } catch (_: Exception) {
                                raw.trim()
                            }
                            if (parsedText.isNotBlank()) {
                                return@withContext Result.success(parsedText.trim())
                            }
                            return@withContext Result.failure(IllegalStateException("Empty transcription returned"))
                        }
                        val nextAuth = GatewayCompatibility.detectExplicitAuthSchemeMismatch(activeConn, resp.code, raw)
                        when {
                            nextAuth != null && nextAuth != activeConn -> {
                                activeConn = nextAuth
                                continue
                            }
                            GatewayCompatibility.shouldRetryWithCompatibleUserAgent(activeConn, resp.code, raw) -> {
                                activeConn = GatewayCompatibility.applyCompatibleUserAgent(activeConn)
                                continue
                            }
                            GatewayCompatibility.shouldRetryWithClaudeCodeCompat(activeConn, resp.code, raw) -> {
                                activeConn = GatewayCompatibility.applyClaudeCodeCompat(activeConn)
                                continue
                            }
                        }
                        lastError = ErrorParser.extractApiError(resp.code, raw)
                        // Continue trying next STT candidate model on model/endpoint/permission-for-model errors
                        if (resp.code !in listOf(400, 403, 404, 422)) {
                            return@withContext Result.failure(IllegalStateException(lastError))
                        }
                        break
                    }
                } catch (e: IOException) {
                    return@withContext Result.failure(IllegalStateException(ErrorParser.classifyNetworkException(e)))
                }
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    suspend fun transcribeAudioViaChatModel(
        connection: ConnectionConfig,
        plainApiKey: String,
        modelId: String,
        modelConfig: ModelConfig?,
        audioFile: File
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Audio file is empty or missing"))
        }
        val b64 = try {
            android.util.Base64.encodeToString(audioFile.readBytes(), android.util.Base64.NO_WRAP)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val cleanConn = if (connection.protocol == ApiProtocol.ANTHROPIC_MESSAGES) {
            connection.copy(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS)
        } else {
            GatewayCompatibility.clearAutoManagedClientHeaders(connection)
        }
        val probeMsg = ChatMessage(
            conversationId = "stt_probe",
            role = MessageRole.USER,
            content = "Transcribe the attached spoken audio accurately word-for-word in its original language. Output ONLY the transcription text.",
            attachments = listOf(
                MessageAttachment(
                    name = audioFile.name.ifBlank { "voice.wav" },
                    mimeType = "audio/wav",
                    sizeBytes = audioFile.length(),
                    kind = AttachmentKind.AUDIO,
                    localFilePath = audioFile.absolutePath,
                    base64Data = b64
                )
            )
        )
        var transcript = ""
        var errorMsg: String? = null
        sendChat(
            connection = cleanConn,
            plainApiKey = plainApiKey,
            modelId = modelId,
            modelConfig = modelConfig?.copy(audio = CapabilityState.SUPPORTED),
            messages = listOf(probeMsg),
            systemPrompt = "",
            stream = false
        ).collect { ev ->
            when (ev) {
                is StreamEvent.Completed -> transcript = ev.fullText.trim()
                is StreamEvent.Failed -> errorMsg = ev.message
                else -> Unit
            }
        }
        if (transcript.isNotBlank()) {
            Result.success(transcript)
        } else {
            Result.failure(IllegalStateException(errorMsg ?: "Empty audio transcription"))
        }
    }
}

object RequestBuilder {

    private fun resolveAttachmentBase64(att: MessageAttachment): String? {
        if (!att.base64Data.isNullOrBlank()) return att.base64Data
        val path = att.localFilePath ?: return null
        val file = File(path)
        if (!file.exists() || file.length() == 0L || file.length() > 20L * 1024L * 1024L) return null
        return try {
            android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    fun supportsNativeAudio(
        protocol: ApiProtocol,
        modelId: String,
        modelConfig: ModelConfig? = null
    ): Boolean {
        if (modelConfig?.audio == CapabilityState.UNSUPPORTED) return false
        return when (protocol) {
            ApiProtocol.GOOGLE_GEMINI -> true
            ApiProtocol.OPENAI_CHAT_COMPLETIONS ->
                modelConfig?.audio == CapabilityState.SUPPORTED ||
                    modelId.contains("audio", ignoreCase = true) ||
                    modelId.contains("gemini", ignoreCase = true)
            ApiProtocol.OPENAI_RESPONSES,
            ApiProtocol.ANTHROPIC_MESSAGES -> false
        }
    }

    fun formatMessageWithDocuments(
        msg: ChatMessage,
        includeAudioTranscripts: Boolean = true
    ): String {
        val docs = msg.attachments.filter { it.kind == AttachmentKind.DOCUMENT }
        val audiosWithTranscript = if (includeAudioTranscripts) {
            msg.attachments.filter { it.kind == AttachmentKind.AUDIO && !it.extractedText.isNullOrBlank() }
        } else {
            emptyList()
        }
        if (docs.isEmpty() && audiosWithTranscript.isEmpty()) return msg.content

        val sb = StringBuilder()
        docs.forEach { doc ->
            sb.append("[Attached File: ").append(doc.name)
            doc.pageCount?.let { sb.append(" | ").append(it).append(" pages") }
            sb.append(" | ").append(doc.mimeType).append("]\n")
            when {
                doc.needsOcr -> sb.append("(No text layer extracted: scanned PDF requires OCR)\n")
                !doc.extractionError.isNullOrBlank() -> sb.append("(Extraction error: ${doc.extractionError})\n")
                !doc.extractedText.isNullOrBlank() -> {
                    sb.append(doc.extractedText)
                    if (doc.truncated) sb.append("\n[Note: Document content truncated due to size]")
                    sb.append("\n")
                }
            }
            sb.append("\n")
        }
        audiosWithTranscript.forEach { audio ->
            val durLabel = AudioUtils.formatDuration(audio.durationMs)
            sb.append("[Voice Message (").append(durLabel).append(") Transcript]: ")
                .append(audio.extractedText)
                .append("\n\n")
        }
        if (msg.content.isNotBlank()) {
            sb.append(msg.content)
        }
        return sb.toString().trim()
    }

    fun buildChatPayload(
        protocol: ApiProtocol,
        modelId: String,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        connectionParamsJson: String,
        modelParamsJson: String,
        modelConfig: ModelConfig? = null,
        sanitization: RequestSanitization = RequestSanitization()
    ): JSONObject {
        val mergedCustom = mergeJsonObjects(connectionParamsJson, modelParamsJson)

        val validMessages = messages.filter {
            it.role != MessageRole.SYSTEM &&
                it.status != com.example.core.model.MessageStatus.ERROR &&
                it.status != com.example.core.model.MessageStatus.SENDING
        }

        val nativeAudio = supportsNativeAudio(protocol, modelId, modelConfig)
        return when (protocol) {
            ApiProtocol.OPENAI_CHAT_COMPLETIONS -> buildOpenAiChat(modelId, validMessages, systemPrompt, stream, mergedCustom, nativeAudio, sanitization)
            ApiProtocol.OPENAI_RESPONSES -> buildOpenAiResponses(modelId, validMessages, systemPrompt, stream, mergedCustom, sanitization)
            ApiProtocol.ANTHROPIC_MESSAGES -> buildAnthropicMessages(modelId, validMessages, systemPrompt, stream, mergedCustom, sanitization)
            ApiProtocol.GOOGLE_GEMINI -> buildGeminiPayload(validMessages, systemPrompt, mergedCustom, sanitization)
        }
    }

    private fun buildOpenAiChat(
        modelId: String,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        custom: JSONObject,
        nativeAudio: Boolean,
        sanitization: RequestSanitization
    ): JSONObject {
        val root = JSONObject()
        // Copy custom fields first so core required fields can still be respected or merged cleanly
        copyKeys(custom, root)
        if (sanitization.dropTemperature) root.remove("temperature")
        if (sanitization.dropTopP) root.remove("top_p")
        if (sanitization.useMaxCompletionTokens && root.has("max_tokens")) {
            val mt = root.optInt("max_tokens", 0)
            if (mt > 0 && !root.has("max_completion_tokens")) {
                root.put("max_completion_tokens", mt)
            }
            root.remove("max_tokens")
        }
        root.put("model", modelId)
        root.put("stream", stream && !sanitization.forceNonStreaming)

        val msgArray = JSONArray()
        if (systemPrompt.isNotBlank()) {
            msgArray.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.forEach { msg ->
            val roleStr = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val images = msg.attachments.mapNotNull { att ->
                if (att.kind == AttachmentKind.IMAGE) resolveAttachmentBase64(att)?.let { att to it } else null
            }
            val audios = if (nativeAudio) {
                msg.attachments.mapNotNull { att ->
                    if (att.kind == AttachmentKind.AUDIO) resolveAttachmentBase64(att)?.let { att to it } else null
                }
            } else {
                emptyList()
            }
            val textBody = formatMessageWithDocuments(msg, includeAudioTranscripts = !nativeAudio || audios.isEmpty())
            if (textBody.isBlank() && images.isEmpty() && audios.isEmpty()) return@forEach

            if (images.isEmpty() && audios.isEmpty()) {
                msgArray.put(JSONObject().put("role", roleStr).put("content", textBody))
            } else {
                val parts = JSONArray()
                if (textBody.isNotBlank()) {
                    parts.put(JSONObject().put("type", "text").put("text", textBody))
                }
                images.forEach { (img, b64) ->
                    val dataUrl = "data:${img.mimeType};base64,$b64"
                    parts.put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", dataUrl))
                    )
                }
                audios.forEach { (audio, b64) ->
                    val format = if (audio.mimeType.contains("mpeg") || audio.mimeType.contains("mp3")) "mp3" else "wav"
                    parts.put(
                        JSONObject()
                            .put("type", "input_audio")
                            .put(
                                "input_audio",
                                JSONObject()
                                    .put("data", b64)
                                    .put("format", format)
                            )
                    )
                }
                msgArray.put(JSONObject().put("role", roleStr).put("content", parts))
            }
        }
        root.put("messages", msgArray)
        return root
    }

    private fun buildOpenAiResponses(
        modelId: String,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        custom: JSONObject,
        sanitization: RequestSanitization
    ): JSONObject {
        val root = JSONObject()
        copyKeys(custom, root)
        if (sanitization.dropTemperature) root.remove("temperature")
        if (sanitization.dropTopP) root.remove("top_p")
        if (!root.has("max_output_tokens") && root.has("max_tokens")) {
            val mt = root.optInt("max_tokens", 0)
            if (mt > 0) root.put("max_output_tokens", mt)
        }
        root.remove("max_tokens")
        root.put("model", modelId)
        root.put("stream", stream && !sanitization.forceNonStreaming)
        if (systemPrompt.isNotBlank()) {
            root.put("instructions", systemPrompt)
        }
        val inputArr = JSONArray()
        messages.forEach { msg ->
            val roleStr = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val images = msg.attachments.filter { it.kind == AttachmentKind.IMAGE && !it.base64Data.isNullOrBlank() }
            val textBody = formatMessageWithDocuments(msg, includeAudioTranscripts = true)
            if (textBody.isBlank() && images.isEmpty()) return@forEach

            val contentArr = JSONArray()
            if (textBody.isNotBlank()) {
                val type = if (msg.role == MessageRole.ASSISTANT) "output_text" else "input_text"
                contentArr.put(JSONObject().put("type", type).put("text", textBody))
            }
            images.forEach { img ->
                val dataUrl = "data:${img.mimeType};base64,${img.base64Data}"
                contentArr.put(JSONObject().put("type", "input_image").put("image_url", dataUrl))
            }
            inputArr.put(JSONObject().put("role", roleStr).put("content", contentArr))
        }
        root.put("input", inputArr)
        return root
    }

    private fun buildAnthropicMessages(
        modelId: String,
        messages: List<ChatMessage>,
        systemPrompt: String,
        stream: Boolean,
        custom: JSONObject,
        sanitization: RequestSanitization
    ): JSONObject {
        val root = JSONObject()
        copyKeys(custom, root)
        if (sanitization.dropTemperature) root.remove("temperature")
        if (sanitization.dropTopP) root.remove("top_p")
        // Map OpenAI-style max_output_tokens if user set it
        if (!root.has("max_tokens")) {
            val fromMaxOutput = root.optInt("max_output_tokens", 0)
            root.put("max_tokens", if (fromMaxOutput > 0) fromMaxOutput else 4096)
        }
        root.remove("max_output_tokens")
        root.put("model", modelId)
        root.put("stream", stream && !sanitization.forceNonStreaming)
        if (systemPrompt.isNotBlank()) {
            root.put("system", systemPrompt)
        }

        val msgArr = JSONArray()
        messages.forEach { msg ->
            val roleStr = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val images = msg.attachments.filter { it.kind == AttachmentKind.IMAGE && !it.base64Data.isNullOrBlank() }
            val textBody = formatMessageWithDocuments(msg, includeAudioTranscripts = true)
            if (textBody.isBlank() && images.isEmpty()) return@forEach

            if (images.isEmpty()) {
                msgArr.put(JSONObject().put("role", roleStr).put("content", textBody))
            } else {
                val blocks = JSONArray()
                images.forEach { img ->
                    blocks.put(
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", img.mimeType)
                                    .put("data", img.base64Data)
                            )
                    )
                }
                if (textBody.isNotBlank()) {
                    blocks.put(JSONObject().put("type", "text").put("text", textBody))
                }
                msgArr.put(JSONObject().put("role", roleStr).put("content", blocks))
            }
        }
        root.put("messages", msgArr)
        return root
    }

    private fun buildGeminiPayload(
        messages: List<ChatMessage>,
        systemPrompt: String,
        custom: JSONObject,
        sanitization: RequestSanitization
    ): JSONObject {
        val root = JSONObject()
        val genConfig = if (custom.has("generationConfig") && custom.optJSONObject("generationConfig") != null) {
            JSONObject(custom.getJSONObject("generationConfig").toString())
        } else {
            JSONObject()
        }

        // Preserve unknown custom fields at root while mapping standard generation fields
        val genKeys = mapOf(
            "temperature" to "temperature",
            "top_p" to "topP",
            "topP" to "topP",
            "top_k" to "topK",
            "topK" to "topK",
            "max_tokens" to "maxOutputTokens",
            "max_output_tokens" to "maxOutputTokens",
            "maxOutputTokens" to "maxOutputTokens",
            "stop" to "stopSequences",
            "stop_sequences" to "stopSequences",
            "stopSequences" to "stopSequences"
        )
        val keys = custom.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "generationConfig") continue
            if (sanitization.dropTemperature && k == "temperature") continue
            if (sanitization.dropTopP && (k == "top_p" || k == "topP")) continue
            val mappedGenKey = genKeys[k]
            if (mappedGenKey != null) {
                genConfig.put(mappedGenKey, custom.get(k))
            } else {
                root.put(k, custom.get(k))
            }
        }
        if (sanitization.dropTemperature) genConfig.remove("temperature")
        if (sanitization.dropTopP) genConfig.remove("topP")
        if (genConfig.length() > 0) {
            root.put("generationConfig", genConfig)
        }
        if (systemPrompt.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
        }

        val contents = JSONArray()
        messages.forEach { msg ->
            val roleStr = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
            val parts = JSONArray()
            val mediaParts = msg.attachments.mapNotNull { att ->
                if (att.kind == AttachmentKind.IMAGE || att.kind == AttachmentKind.AUDIO) {
                    resolveAttachmentBase64(att)?.let { att to it }
                } else null
            }
            val hasAudio = mediaParts.any { it.first.kind == AttachmentKind.AUDIO }
            val textBody = formatMessageWithDocuments(msg, includeAudioTranscripts = !hasAudio)
            if (textBody.isNotBlank()) {
                parts.put(JSONObject().put("text", textBody))
            }
            mediaParts.forEach { (media, b64) ->
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", media.mimeType)
                            .put("data", b64)
                    )
                )
            }
            if (parts.length() > 0) {
                contents.put(JSONObject().put("role", roleStr).put("parts", parts))
            }
        }
        root.put("contents", contents)
        return root
    }

    fun mergeJsonObjects(firstJson: String, secondJson: String): JSONObject {
        val result = JSONObject()
        listOf(firstJson, secondJson).forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) {
                try {
                    val obj = JSONObject(trimmed)
                    copyKeys(obj, result)
                } catch (_: Exception) {
                    // Validated at UI layer; ignore malformed fallback safely
                }
            }
        }
        return result
    }

    private fun copyKeys(from: JSONObject, to: JSONObject) {
        val iter = from.keys()
        while (iter.hasNext()) {
            val key = iter.next()
            to.put(key, from.get(key))
        }
    }
}

data class ParsedChunk(
    val textDelta: String = "",
    val reasoningDelta: String = "",
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val error: String? = null
)

object ResponseParser {

    private fun JSONObject.optSafeString(key: String): String =
        if (isNull(key)) "" else optString(key, "")

    fun parseSseTextPayload(protocol: ApiProtocol, rawSse: String): ParsedChunk {
        val accText = StringBuilder()
        val accReasoning = StringBuilder()
        var promptTokens: Int? = null
        var completionTokens: Int? = null
        val dataBuffer = StringBuilder()

        fun processPayload(payload: String): String? {
            val trimmed = payload.trim()
            if (trimmed.isEmpty() || trimmed == "[DONE]") return null
            val parsed = parseStreamChunk(protocol, trimmed)
            if (parsed.error != null) return parsed.error
            if (parsed.textDelta.isNotEmpty()) accText.append(parsed.textDelta)
            if (parsed.reasoningDelta.isNotEmpty()) accReasoning.append(parsed.reasoningDelta)
            if (parsed.promptTokens != null) promptTokens = parsed.promptTokens
            if (parsed.completionTokens != null) completionTokens = parsed.completionTokens
            return null
        }

        rawSse.lineSequence().forEach { line ->
            when {
                line.isEmpty() -> {
                    val err = processPayload(dataBuffer.toString())
                    dataBuffer.clear()
                    if (err != null) return ParsedChunk(error = err)
                }
                line.startsWith("data:") -> {
                    val chunk = line.removePrefix("data:").trimStart()
                    if (chunk == "[DONE]") return@forEach
                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                    dataBuffer.append(chunk)
                }
                line.startsWith("{") -> {
                    val err = processPayload(line)
                    if (err != null) return ParsedChunk(error = err)
                }
            }
        }
        if (dataBuffer.isNotEmpty()) {
            val err = processPayload(dataBuffer.toString())
            if (err != null) return ParsedChunk(error = err)
        }
        return ParsedChunk(
            textDelta = accText.toString(),
            reasoningDelta = accReasoning.toString(),
            promptTokens = promptTokens,
            completionTokens = completionTokens
        )
    }

    fun parseStreamChunk(protocol: ApiProtocol, payload: String): ParsedChunk {
        val obj = try {
            JSONObject(payload)
        } catch (_: Exception) {
            return ParsedChunk()
        }

        if (obj.has("error") && !obj.isNull("error")) {
            return ParsedChunk(error = ErrorParser.extractErrorFromJson(obj))
        }

        return when (protocol) {
            ApiProtocol.OPENAI_CHAT_COMPLETIONS -> parseOpenAiChatChunk(obj)
            ApiProtocol.OPENAI_RESPONSES -> parseOpenAiResponsesChunk(obj)
            ApiProtocol.ANTHROPIC_MESSAGES -> parseAnthropicChunk(obj)
            ApiProtocol.GOOGLE_GEMINI -> parseGeminiChunk(obj)
        }
    }

    fun parseFullResponse(protocol: ApiProtocol, rawJson: String): ParsedChunk {
        val obj = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            return ParsedChunk(error = "Invalid JSON response: ${e.message}")
        }
        if (obj.has("error") && !obj.isNull("error")) {
            return ParsedChunk(error = ErrorParser.extractErrorFromJson(obj))
        }
        return when (protocol) {
            ApiProtocol.OPENAI_CHAT_COMPLETIONS -> parseOpenAiChatFull(obj)
            ApiProtocol.OPENAI_RESPONSES -> parseOpenAiResponsesFull(obj)
            ApiProtocol.ANTHROPIC_MESSAGES -> parseAnthropicFull(obj)
            ApiProtocol.GOOGLE_GEMINI -> parseGeminiChunk(obj)
        }
    }

    private fun parseOpenAiChatChunk(obj: JSONObject): ParsedChunk {
        val choices = obj.optJSONArray("choices")
        var text = ""
        var reasoning = ""
        if (choices != null && choices.length() > 0) {
            val choice = choices.getJSONObject(0)
            val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message")
            if (delta != null) {
                text = delta.optSafeString("content")
                reasoning = delta.optSafeString("reasoning_content").ifEmpty {
                    delta.optSafeString("reasoning")
                }
            }
        }
        val usage = obj.optJSONObject("usage")
        return ParsedChunk(
            textDelta = text,
            reasoningDelta = reasoning,
            promptTokens = usage?.optInt("prompt_tokens")?.takeIf { it > 0 },
            completionTokens = usage?.optInt("completion_tokens")?.takeIf { it > 0 }
        )
    }

    private fun parseOpenAiChatFull(obj: JSONObject): ParsedChunk {
        val choices = obj.optJSONArray("choices")
        val sb = StringBuilder()
        val rSb = StringBuilder()
        if (choices != null && choices.length() > 0) {
            val msg = choices.getJSONObject(0).optJSONObject("message")
            if (msg != null) {
                val contentAny = msg.opt("content")
                when (contentAny) {
                    is String -> sb.append(contentAny)
                    is JSONArray -> {
                        for (i in 0 until contentAny.length()) {
                            val item = contentAny.optJSONObject(i)
                            if (item != null && item.optSafeString("type") == "text") {
                                sb.append(item.optSafeString("text"))
                            }
                        }
                    }
                }
                val reasoning = msg.optSafeString("reasoning_content").ifEmpty {
                    msg.optSafeString("reasoning")
                }
                if (reasoning.isNotEmpty()) rSb.append(reasoning)
            }
        }
        val usage = obj.optJSONObject("usage")
        return ParsedChunk(
            textDelta = sb.toString(),
            reasoningDelta = rSb.toString(),
            promptTokens = usage?.optInt("prompt_tokens")?.takeIf { it > 0 },
            completionTokens = usage?.optInt("completion_tokens")?.takeIf { it > 0 }
        )
    }

    private fun parseOpenAiResponsesChunk(obj: JSONObject): ParsedChunk {
        val type = obj.optSafeString("type")
        return when (type) {
            "response.output_text.delta", "response.refusal.delta" ->
                ParsedChunk(textDelta = obj.optSafeString("delta"))
            "response.reasoning_summary_text.delta", "response.reasoning_text.delta" ->
                ParsedChunk(reasoningDelta = obj.optSafeString("delta"))
            "response.completed" -> {
                val resp = obj.optJSONObject("response")
                val errMsg = resp?.optJSONObject("error")?.optSafeString("message")?.takeIf { it.isNotBlank() }
                if (errMsg != null) {
                    ParsedChunk(error = errMsg)
                } else {
                    val usage = resp?.optJSONObject("usage")
                    ParsedChunk(
                        promptTokens = usage?.optInt("input_tokens")?.takeIf { it > 0 },
                        completionTokens = usage?.optInt("output_tokens")?.takeIf { it > 0 }
                    )
                }
            }
            "response.failed" -> {
                val msg = obj.optJSONObject("response")?.optJSONObject("error")?.optSafeString("message")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Responses API failed"
                ParsedChunk(error = msg)
            }
            "" -> ParsedChunk(textDelta = obj.optSafeString("delta"))
            else -> ParsedChunk()
        }
    }

    private fun parseOpenAiResponsesFull(obj: JSONObject): ParsedChunk {
        val directText = obj.optSafeString("output_text").takeIf { it.isNotEmpty() }
        val sb = StringBuilder()
        val reasonSb = StringBuilder()
        if (directText != null) {
            sb.append(directText)
        }
        val output = obj.optJSONArray("output")
        if (output != null) {
            for (i in 0 until output.length()) {
                val item = output.optJSONObject(i) ?: continue
                if (item.optSafeString("type") == "reasoning") {
                    val summary = item.optJSONArray("summary")
                    if (summary != null) {
                        for (k in 0 until summary.length()) {
                            val sItem = summary.optJSONObject(k) ?: continue
                            val txt = sItem.optSafeString("text")
                            if (txt.isNotEmpty()) reasonSb.append(txt)
                        }
                    }
                    continue
                }
                if (directText == null) {
                    val content = item.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val c = content.optJSONObject(j) ?: continue
                        if (c.optSafeString("type") == "output_text" || c.has("text")) {
                            sb.append(c.optSafeString("text"))
                        }
                    }
                }
            }
        }
        val usage = obj.optJSONObject("usage")
        return ParsedChunk(
            textDelta = sb.toString(),
            reasoningDelta = reasonSb.toString(),
            promptTokens = usage?.optInt("input_tokens")?.takeIf { it > 0 },
            completionTokens = usage?.optInt("output_tokens")?.takeIf { it > 0 }
        )
    }

    private fun parseAnthropicChunk(obj: JSONObject): ParsedChunk {
        return when (obj.optSafeString("type")) {
            "content_block_delta" -> {
                val delta = obj.optJSONObject("delta")
                when (delta?.optSafeString("type")) {
                    "text_delta" -> ParsedChunk(textDelta = delta.optSafeString("text"))
                    "thinking_delta" -> ParsedChunk(reasoningDelta = delta.optSafeString("thinking"))
                    else -> ParsedChunk()
                }
            }
            "message_start" -> {
                val usage = obj.optJSONObject("message")?.optJSONObject("usage")
                ParsedChunk(promptTokens = usage?.optInt("input_tokens")?.takeIf { it > 0 })
            }
            "message_delta" -> {
                val usage = obj.optJSONObject("usage")
                ParsedChunk(completionTokens = usage?.optInt("output_tokens")?.takeIf { it > 0 })
            }
            else -> ParsedChunk()
        }
    }

    private fun parseAnthropicFull(obj: JSONObject): ParsedChunk {
        val content = obj.optJSONArray("content")
        val textSb = StringBuilder()
        val thinkSb = StringBuilder()
        if (content != null) {
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                when (block.optSafeString("type")) {
                    "text" -> textSb.append(block.optSafeString("text"))
                    "thinking" -> thinkSb.append(block.optSafeString("thinking"))
                }
            }
        }
        val usage = obj.optJSONObject("usage")
        return ParsedChunk(
            textDelta = textSb.toString(),
            reasoningDelta = thinkSb.toString(),
            promptTokens = usage?.optInt("input_tokens")?.takeIf { it > 0 },
            completionTokens = usage?.optInt("output_tokens")?.takeIf { it > 0 }
        )
    }

    private fun parseGeminiChunk(obj: JSONObject): ParsedChunk {
        val candidates = obj.optJSONArray("candidates")
        val textSb = StringBuilder()
        val thoughtSb = StringBuilder()
        if (candidates != null && candidates.length() > 0) {
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optSafeString("text")
                    if (text.isNotEmpty()) {
                        if (part.optBoolean("thought", false)) {
                            thoughtSb.append(text)
                        } else {
                            textSb.append(text)
                        }
                    }
                }
            }
        }
        val usage = obj.optJSONObject("usageMetadata")
        return ParsedChunk(
            textDelta = textSb.toString(),
            reasoningDelta = thoughtSb.toString(),
            promptTokens = usage?.optInt("promptTokenCount")?.takeIf { it > 0 },
            completionTokens = usage?.optInt("candidatesTokenCount")?.takeIf { it > 0 }
        )
    }
}

object ErrorParser {
    fun extractApiError(httpCode: Int, rawBody: String): String {
        val extracted = try {
            extractErrorFromJson(JSONObject(rawBody))
        } catch (_: Exception) {
            rawBody.trim().take(300)
        }
        val prefix = when (httpCode) {
            401 -> "Authentication failed (401 Unauthorized)"
            403 -> "Access forbidden (403 Forbidden)"
            404 -> "Endpoint or model not found (404)"
            429 -> "Rate limit exceeded (429)"
            in 500..599 -> "Provider server error (HTTP $httpCode)"
            else -> "HTTP $httpCode"
        }
        return if (extracted.isNotBlank()) "$prefix: $extracted" else prefix
    }

    fun extractErrorFromJson(obj: JSONObject): String {
        val err = obj.opt("error")
        if (err is JSONObject) {
            val msg = err.optString("message").takeIf { it.isNotBlank() && it != "null" }
            if (msg != null) return msg
            val type = err.optString("type").takeIf { it.isNotBlank() && it != "null" }
            if (type != null) return type
        } else if (err is String && err.isNotBlank()) {
            return err
        }
        return obj.optString("message").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("detail").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.toString().take(240)
    }

    fun classifyNetworkException(e: IOException): String = when (e) {
        is UnknownHostException -> "DNS lookup failed — check Base URL and internet connectivity (${e.message})"
        is ConnectException -> "Connection refused — verify host/port and ensure local server is running (${e.message})"
        is SocketTimeoutException -> "Request timed out while waiting for endpoint (${e.message})"
        is SSLException -> "TLS/SSL handshake failed (${e.message})"
        else -> "Network error: ${e.message ?: e::class.java.simpleName}"
    }
}
