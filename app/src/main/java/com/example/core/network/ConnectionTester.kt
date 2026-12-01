package com.example.core.network

import com.example.core.model.ApiProtocol
import com.example.core.model.AuthMethod
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.ConnectionTestStatus
import com.example.core.model.MessageRole
import com.example.core.model.ModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class ConnectionTestResult(
    val status: ConnectionTestStatus,
    val httpCode: Int? = null,
    val latencyMs: Long,
    val resolvedEndpoint: String,
    val configValid: Boolean,
    val endpointReachable: Boolean,
    val authValid: Boolean,
    val modelResponded: Boolean,
    val detailMessage: String,
    val troubleshootingHint: String = "",
    val adaptedConnection: ConnectionConfig? = null
)

class ConnectionTester(
    private val httpClient: OkHttpClient = HttpClientProvider.client
) {
    suspend fun testConnection(
        connection: ConnectionConfig,
        plainApiKey: String
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        // Stage 1: Configuration validation
        val urlError = EndpointResolver.validateBaseUrl(connection.baseUrl)
        if (urlError != null) {
            return@withContext ConnectionTestResult(
                status = ConnectionTestStatus.CONFIG_ERROR,
                latencyMs = 0L,
                resolvedEndpoint = connection.baseUrl,
                configValid = false,
                endpointReachable = false,
                authValid = false,
                modelResponded = false,
                detailMessage = urlError,
                troubleshootingHint = "Enter a valid http:// or https:// Base URL."
            )
        }
        val jsonError = EndpointResolver.validateJsonObject(connection.customParametersJson)
        if (jsonError != null) {
            return@withContext ConnectionTestResult(
                status = ConnectionTestStatus.CONFIG_ERROR,
                latencyMs = 0L,
                resolvedEndpoint = connection.baseUrl,
                configValid = false,
                endpointReachable = false,
                authValid = false,
                modelResponded = false,
                detailMessage = "Invalid custom parameters JSON: $jsonError",
                troubleshootingHint = "Fix JSON syntax in Custom Request Parameters."
            )
        }

        val normalizedConn = GatewayCompatibility.normalizeConnectionInput(connection, plainApiKey)
        val testModel = normalizedConn.defaultModelId.trim()

        // Stage 2: If a model ID is provided, perform a real minimal completion probe; otherwise probe models endpoint
        if (testModel.isNotEmpty()) {
            val probeMsg = ChatMessage(
                conversationId = "test_probe",
                role = MessageRole.USER,
                content = "Reply with OK"
            )

            var effectiveConn = normalizedConn
            var sanitization = RequestSanitization()
            var adapted = effectiveConn != connection
            val visitedKeys = mutableSetOf(GatewayCompatibility.stateKey(effectiveConn, sanitization))
            var lastResolved = EndpointResolver.resolveChatEndpoint(effectiveConn, testModel, streaming = false, plainApiKey = plainApiKey)
            val startNs = System.nanoTime()

            return@withContext try {
                var finalResult: ConnectionTestResult? = null
                for (attempt in 0..5) {
                    lastResolved = EndpointResolver.resolveChatEndpoint(
                        connection = effectiveConn,
                        modelId = testModel,
                        streaming = false,
                        plainApiKey = plainApiKey
                    )
                    val headers = EndpointResolver.buildHeaders(effectiveConn, plainApiKey)
                    val probeParamsJson = when (effectiveConn.protocol) {
                        ApiProtocol.OPENAI_RESPONSES -> """{"max_output_tokens": 16}"""
                        ApiProtocol.GOOGLE_GEMINI -> """{"maxOutputTokens": 16}"""
                        ApiProtocol.OPENAI_CHAT_COMPLETIONS, ApiProtocol.ANTHROPIC_MESSAGES -> """{"max_tokens": 16}"""
                    }
                    val effectiveProbeSystem = GatewayCompatibility.applyEffectiveSystemPrompt(effectiveConn, "")
                    val payload = RequestBuilder.buildChatPayload(
                        protocol = effectiveConn.protocol,
                        modelId = testModel,
                        messages = listOf(probeMsg),
                        systemPrompt = effectiveProbeSystem,
                        stream = false,
                        connectionParamsJson = effectiveConn.customParametersJson,
                        modelParamsJson = probeParamsJson,
                        sanitization = sanitization
                    )
                    val reqBuilder = Request.Builder()
                        .url(lastResolved.url)
                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    headers.forEach { (k, v) -> reqBuilder.header(k, v) }

                    val resp = httpClient.newCall(reqBuilder.build()).execute()
                    val bodyStr = resp.use { r ->
                        val text = r.body?.string().orEmpty()
                        val code = r.code
                        if (!r.isSuccessful && attempt < 5) {
                            val decision = GatewayCompatibility.decideNextAttempt(
                                currentConn = effectiveConn,
                                currentSanitization = sanitization,
                                modelId = testModel,
                                httpCode = code,
                                rawBody = text,
                                stream = false,
                                visitedKeys = visitedKeys
                            )
                            if (decision != null) {
                                effectiveConn = decision.connection
                                sanitization = decision.sanitization
                                if (decision.adapted) adapted = true
                                visitedKeys.add(GatewayCompatibility.stateKey(effectiveConn, sanitization))
                                return@use null
                            }
                        }
                        val latency = (System.nanoTime() - startNs) / 1_000_000
                        val adaptedOut = if (adapted) effectiveConn else null
                        finalResult = when {
                            r.isSuccessful -> {
                                val parsed = ResponseParser.parseFullResponse(effectiveConn.protocol, text)
                                if (parsed.error != null) {
                                    ConnectionTestResult(
                                        status = ConnectionTestStatus.HTTP_ERROR,
                                        httpCode = code,
                                        latencyMs = latency,
                                        resolvedEndpoint = lastResolved.redactedUrl,
                                        configValid = true,
                                        endpointReachable = true,
                                        authValid = true,
                                        modelResponded = false,
                                        detailMessage = parsed.error,
                                        adaptedConnection = adaptedOut
                                    )
                                } else {
                                    val preview = parsed.textDelta.trim().take(80).ifEmpty { "(empty text)" }
                                    ConnectionTestResult(
                                        status = ConnectionTestStatus.SUCCESS,
                                        httpCode = code,
                                        latencyMs = latency,
                                        resolvedEndpoint = lastResolved.redactedUrl,
                                        configValid = true,
                                        endpointReachable = true,
                                        authValid = true,
                                        modelResponded = true,
                                        detailMessage = "Model \"$testModel\" responded: $preview",
                                        adaptedConnection = adaptedOut
                                    )
                                }
                            }
                            code == 401 || code == 403 -> ConnectionTestResult(
                                status = ConnectionTestStatus.AUTH_ERROR,
                                httpCode = code,
                                latencyMs = latency,
                                resolvedEndpoint = lastResolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = false,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(code, text),
                                troubleshootingHint = "Verify your API key and Authentication Method (Bearer, x-api-key, custom header, or query param)."
                            )
                            code == 404 -> ConnectionTestResult(
                                status = ConnectionTestStatus.MODEL_ERROR,
                                httpCode = code,
                                latencyMs = latency,
                                resolvedEndpoint = lastResolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = true,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(code, text),
                                troubleshootingHint = "Check Base URL, Custom Endpoint Path, and Model ID \"$testModel\"."
                            )
                            code == 429 -> ConnectionTestResult(
                                status = ConnectionTestStatus.RATE_LIMITED,
                                httpCode = code,
                                latencyMs = latency,
                                resolvedEndpoint = lastResolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = true,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(code, text),
                                troubleshootingHint = "Quota or rate limit reached on provider account."
                            )
                            else -> ConnectionTestResult(
                                status = ConnectionTestStatus.HTTP_ERROR,
                                httpCode = code,
                                latencyMs = latency,
                                resolvedEndpoint = lastResolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = code != 401 && code != 403,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(code, text),
                                troubleshootingHint = "Inspect protocol compatibility and custom request parameters."
                            )
                        }
                        text
                    }
                    if (bodyStr != null) break
                }
                finalResult ?: ConnectionTestResult(
                    status = ConnectionTestStatus.HTTP_ERROR,
                    latencyMs = (System.nanoTime() - startNs) / 1_000_000,
                    resolvedEndpoint = lastResolved.redactedUrl,
                    configValid = true,
                    endpointReachable = true,
                    authValid = false,
                    modelResponded = false,
                    detailMessage = "Unexpected probe termination"
                )
            } catch (e: IOException) {
                val latency = (System.nanoTime() - startNs) / 1_000_000
                ConnectionTestResult(
                    status = ConnectionTestStatus.NETWORK_ERROR,
                    latencyMs = latency,
                    resolvedEndpoint = lastResolved.redactedUrl,
                    configValid = true,
                    endpointReachable = false,
                    authValid = false,
                    modelResponded = false,
                    detailMessage = ErrorParser.classifyNetworkException(e),
                    troubleshootingHint = "Check internet access, DNS, TLS certificate, or local server address."
                )
            }
        } else {
            // Probe models endpoint when no model ID is filled yet
            var effectiveConn = normalizedConn
            var adapted = effectiveConn != connection
            val visitedKeys = mutableSetOf(GatewayCompatibility.stateKey(effectiveConn))
            var resolved = EndpointResolver.resolveModelsEndpoint(effectiveConn, plainApiKey)
            val startNs = System.nanoTime()
            return@withContext try {
                var finalResult: ConnectionTestResult? = null
                for (attempt in 0..3) {
                    resolved = EndpointResolver.resolveModelsEndpoint(effectiveConn, plainApiKey)
                    val headers = EndpointResolver.buildHeaders(effectiveConn, plainApiKey)
                    val reqBuilder = Request.Builder().url(resolved.url).get()
                    headers.forEach { (k, v) -> reqBuilder.header(k, v) }

                    val retryNeeded = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val latency = (System.nanoTime() - startNs) / 1_000_000
                        val bodyStr = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful && attempt < 3) {
                            val nextConn = nextModelsProbeConnection(effectiveConn, plainApiKey, resp.code, bodyStr, visitedKeys)
                            if (nextConn != null) {
                                effectiveConn = nextConn
                                adapted = true
                                visitedKeys.add(GatewayCompatibility.stateKey(effectiveConn))
                                return@use true
                            }
                        }
                        val adaptedOut = if (adapted) effectiveConn else null
                        finalResult = when {
                            resp.isSuccessful -> ConnectionTestResult(
                                status = ConnectionTestStatus.SUCCESS,
                                httpCode = resp.code,
                                latencyMs = latency,
                                resolvedEndpoint = resolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = true,
                                modelResponded = false,
                                detailMessage = "Models endpoint reachable and authenticated (enter a Default Model ID to test generation).",
                                adaptedConnection = adaptedOut
                            )
                            resp.code == 401 || resp.code == 403 -> ConnectionTestResult(
                                status = ConnectionTestStatus.AUTH_ERROR,
                                httpCode = resp.code,
                                latencyMs = latency,
                                resolvedEndpoint = resolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = false,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(resp.code, bodyStr)
                            )
                            else -> ConnectionTestResult(
                                status = ConnectionTestStatus.HTTP_ERROR,
                                httpCode = resp.code,
                                latencyMs = latency,
                                resolvedEndpoint = resolved.redactedUrl,
                                configValid = true,
                                endpointReachable = true,
                                authValid = false,
                                modelResponded = false,
                                detailMessage = ErrorParser.extractApiError(resp.code, bodyStr)
                            )
                        }
                        false
                    }
                    if (!retryNeeded) break
                }
                finalResult ?: ConnectionTestResult(
                    status = ConnectionTestStatus.HTTP_ERROR,
                    latencyMs = (System.nanoTime() - startNs) / 1_000_000,
                    resolvedEndpoint = resolved.redactedUrl,
                    configValid = true,
                    endpointReachable = true,
                    authValid = false,
                    modelResponded = false,
                    detailMessage = "Unexpected probe termination"
                )
            } catch (e: IOException) {
                val latency = (System.nanoTime() - startNs) / 1_000_000
                ConnectionTestResult(
                    status = ConnectionTestStatus.NETWORK_ERROR,
                    latencyMs = latency,
                    resolvedEndpoint = resolved.redactedUrl,
                    configValid = true,
                    endpointReachable = false,
                    authValid = false,
                    modelResponded = false,
                    detailMessage = ErrorParser.classifyNetworkException(e)
                )
            }
        }
    }
}

internal fun nextModelsProbeConnection(
    currentConn: ConnectionConfig,
    plainApiKey: String,
    httpCode: Int,
    rawBody: String,
    visitedKeys: Set<String>
): ConnectionConfig? {
    fun unseen(candidate: ConnectionConfig): ConnectionConfig? =
        candidate.takeIf { GatewayCompatibility.stateKey(it) !in visitedKeys }

    GatewayCompatibility.detectExplicitAuthSchemeMismatch(currentConn, httpCode, rawBody)?.let {
        unseen(it)?.let { valid -> return valid }
    }
    if (GatewayCompatibility.shouldRetryWithClaudeCodeCompat(currentConn, httpCode, rawBody)) {
        unseen(GatewayCompatibility.applyClaudeCodeCompat(currentConn))?.let { return it }
    }
    if (GatewayCompatibility.shouldRetryWithCompatibleUserAgent(currentConn, httpCode, rawBody)) {
        unseen(GatewayCompatibility.applyCompatibleUserAgent(currentConn))?.let { return it }
        unseen(GatewayCompatibility.applyClaudeCodeCompat(currentConn))?.let { return it }
    }
    if (httpCode in listOf(404, 405, 501) && currentConn.customModelsEndpointPath.isBlank()) {
        if (plainApiKey.trim().startsWith("AIza") && currentConn.protocol != ApiProtocol.GOOGLE_GEMINI) {
            unseen(currentConn.copy(protocol = ApiProtocol.GOOGLE_GEMINI, authMethod = AuthMethod.QUERY_PARAM))
                ?.let { return it }
        }
        if (currentConn.protocol == ApiProtocol.GOOGLE_GEMINI && !currentConn.baseUrl.contains("googleapis", ignoreCase = true)) {
            val nextAuth = if (currentConn.authMethod == AuthMethod.QUERY_PARAM) AuthMethod.BEARER_TOKEN else currentConn.authMethod
            unseen(currentConn.copy(protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS, authMethod = nextAuth))
                ?.let { return it }
        }
        unseen(currentConn.copy(customModelsEndpointPath = "/api/tags"))?.let { return it }
    }
    return null
}

sealed interface ModelDiscoveryResult {
    data class Success(
        val models: List<ModelConfig>,
        val adaptedConnection: ConnectionConfig? = null
    ) : ModelDiscoveryResult
    data class Failure(val message: String, val httpCode: Int? = null) : ModelDiscoveryResult
}

class ModelDiscoveryService(
    private val httpClient: OkHttpClient = HttpClientProvider.client
) {
    suspend fun discoverModels(
        connection: ConnectionConfig,
        plainApiKey: String
    ): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        val urlErr = EndpointResolver.validateBaseUrl(connection.baseUrl)
        if (urlErr != null) return@withContext ModelDiscoveryResult.Failure(urlErr)

        var effectiveConn = GatewayCompatibility.normalizeConnectionInput(connection, plainApiKey)
        val visitedKeys = mutableSetOf(GatewayCompatibility.stateKey(effectiveConn))
        return@withContext try {
            var outcome: ModelDiscoveryResult? = null
            for (attempt in 0..4) {
                val resolved = EndpointResolver.resolveModelsEndpoint(effectiveConn, plainApiKey)
                val headers = EndpointResolver.buildHeaders(effectiveConn, plainApiKey)
                val reqBuilder = Request.Builder().url(resolved.url).get()
                headers.forEach { (k, v) -> reqBuilder.header(k, v) }

                val retryNeeded = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful && attempt < 4) {
                        val nextConn = nextModelsProbeConnection(effectiveConn, plainApiKey, resp.code, raw, visitedKeys)
                        if (nextConn != null) {
                            effectiveConn = nextConn
                            visitedKeys.add(GatewayCompatibility.stateKey(effectiveConn))
                            return@use true
                        }
                    }
                    if (!resp.isSuccessful) {
                        outcome = ModelDiscoveryResult.Failure(
                            message = ErrorParser.extractApiError(resp.code, raw),
                            httpCode = resp.code
                        )
                        false
                    } else {
                        val parsed = parseModelsResponse(effectiveConn, raw)
                        val adaptedOut = if (effectiveConn != connection) effectiveConn else null
                        outcome = ModelDiscoveryResult.Success(parsed, adaptedOut)
                        false
                    }
                }
                if (!retryNeeded) break
            }
            outcome ?: ModelDiscoveryResult.Failure("Failed to discover models")
        } catch (e: IOException) {
            ModelDiscoveryResult.Failure(ErrorParser.classifyNetworkException(e))
        } catch (e: Exception) {
            ModelDiscoveryResult.Failure(e.message ?: "Failed to parse models response")
        }
    }

    internal fun parseModelsResponse(connection: ConnectionConfig, rawJson: String): List<ModelConfig> {
        val trimmed = rawJson.trim()
        val root = if (trimmed.startsWith("[")) {
            JSONObject().put("data", JSONArray(trimmed))
        } else {
            JSONObject(trimmed)
        }
        val result = mutableListOf<ModelConfig>()

        when (connection.protocol) {
            ApiProtocol.GOOGLE_GEMINI -> {
                val arr = root.optJSONArray("models") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fullName = obj.optString("name")
                    val modelId = fullName.removePrefix("models/").trim()
                    if (modelId.isEmpty()) continue
                    val displayName = obj.optString("displayName").ifBlank { modelId }
                    val desc = obj.optString("description")
                    val inputLimit = obj.optInt("inputTokenLimit", 0).takeIf { it > 0 }
                    val outputLimit = obj.optInt("outputTokenLimit", 0).takeIf { it > 0 }
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    val supportsGenerate = if (methods != null) {
                        (0 until methods.length()).any { methods.optString(it).contains("generateContent") }
                    } else true
                    if (!supportsGenerate) continue

                    result.add(
                        ModelConfig(
                            id = "${connection.id}::$modelId",
                            connectionId = connection.id,
                            modelId = modelId,
                            displayName = displayName,
                            description = desc,
                            contextWindow = inputLimit,
                            maxOutputTokens = outputLimit,
                            streaming = CapabilityState.SUPPORTED,
                            isManuallyAdded = false
                        )
                    )
                }
            }
            else -> {
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                        .ifBlank { obj.optString("model") }
                        .ifBlank { obj.optString("name") }
                        .trim()
                    if (id.isEmpty()) continue
                    val display = obj.optString("display_name").ifBlank {
                        obj.optString("name").ifBlank { id }
                    }
                    val desc = obj.optString("description")
                    val ctx = obj.optInt("context_length", 0)
                        .takeIf { it > 0 }
                        ?: obj.optInt("context_window", 0).takeIf { it > 0 }
                    val maxOut = obj.optInt("max_output_tokens", 0).takeIf { it > 0 }

                    // Only mark capabilities if explicitly advertised by endpoint metadata (e.g. OpenRouter architecture)
                    val arch = obj.optJSONObject("architecture")
                    val inputModalities = arch?.optJSONArray("input_modalities")
                    val visionCap = if (inputModalities != null) {
                        val hasImg = (0 until inputModalities.length()).any { inputModalities.optString(it) == "image" }
                        if (hasImg) CapabilityState.SUPPORTED else CapabilityState.UNSUPPORTED
                    } else CapabilityState.UNKNOWN

                    result.add(
                        ModelConfig(
                            id = "${connection.id}::$id",
                            connectionId = connection.id,
                            modelId = id,
                            displayName = display,
                            description = desc,
                            contextWindow = ctx,
                            maxOutputTokens = maxOut,
                            vision = visionCap,
                            isManuallyAdded = false
                        )
                    )
                }
            }
        }
        return result.distinctBy { it.modelId }
    }
}
