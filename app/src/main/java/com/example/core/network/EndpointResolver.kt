package com.example.core.network

import com.example.core.model.ApiProtocol
import com.example.core.model.AuthMethod
import com.example.core.model.ConnectionConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

data class ResolvedEndpoint(
    val url: String,
    val redactedUrl: String
)

object EndpointResolver {

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if ("://" !in trimmed &&
            (trimmed.contains('.') || trimmed.startsWith("localhost", ignoreCase = true) || trimmed.contains(':'))
        ) {
            val lower = trimmed.lowercase()
            val isLocal = lower.startsWith("localhost") ||
                lower.startsWith("127.") ||
                lower.startsWith("10.") ||
                lower.startsWith("192.168.") ||
                lower.startsWith("100.") ||
                Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(lower)
            if (isLocal) "http://$trimmed" else "https://$trimmed"
        } else {
            trimmed
        }
        return withScheme.trimEnd('/')
    }

    fun stripKnownEndpointSuffix(baseUrl: String): String {
        val clean = normalizeBaseUrl(baseUrl)
        val suffixes = listOf(
            "/chat/completions",
            "/responses",
            "/messages",
            "/models",
            "/api/tags"
        )
        for (suffix in suffixes) {
            if (clean.endsWith(suffix, ignoreCase = true)) {
                return clean.dropLast(suffix.length).trimEnd('/')
            }
        }
        return clean
    }

    fun inferProviderDefaults(baseUrl: String, apiKey: String): Pair<ApiProtocol, AuthMethod>? {
        val normalized = normalizeBaseUrl(baseUrl)
        val host = normalized.toHttpUrlOrNull()?.host.orEmpty().lowercase()
        val key = apiKey.trim()
        return when {
            host.contains("api.anthropic.com") || key.startsWith("sk-ant-") ->
                ApiProtocol.ANTHROPIC_MESSAGES to AuthMethod.X_API_KEY
            host.contains("generativelanguage.googleapis.com") || key.startsWith("AIza") ->
                ApiProtocol.GOOGLE_GEMINI to AuthMethod.QUERY_PARAM
            else -> null
        }
    }

    fun validateBaseUrl(baseUrl: String): String? {
        val normalized = normalizeBaseUrl(baseUrl)
        if (normalized.isEmpty()) return "Base URL is empty"
        val parsed = normalized.toHttpUrlOrNull() ?: return "Invalid URL format (must start with http:// or https://)"
        if (parsed.scheme != "http" && parsed.scheme != "https") {
            return "Unsupported URL scheme: ${parsed.scheme}"
        }
        return null
    }

    fun validateJsonObject(json: String): String? {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return null
        return try {
            JSONObject(trimmed)
            null
        } catch (e: Exception) {
            e.message ?: "Invalid JSON object"
        }
    }

    fun resolveChatEndpoint(
        connection: ConnectionConfig,
        modelId: String,
        streaming: Boolean,
        plainApiKey: String = ""
    ): ResolvedEndpoint {
        val rawPath = connection.customEndpointPath.trim().ifEmpty {
            when (connection.protocol) {
                ApiProtocol.GOOGLE_GEMINI -> {
                    val action = if (streaming) ":streamGenerateContent" else ":generateContent"
                    "/v1beta/models/{model}$action"
                }
                else -> connection.protocol.defaultChatPath
            }
        }
        val replacedPath = rawPath.replace("{model}", modelId.trim())
        val baseForResolution = if (connection.customEndpointPath.isBlank()) {
            stripKnownEndpointSuffix(connection.baseUrl)
        } else {
            normalizeBaseUrl(connection.baseUrl)
        }
        var resolved = joinBaseAndPath(baseForResolution, replacedPath)

        if (connection.protocol == ApiProtocol.GOOGLE_GEMINI && streaming && !resolved.contains("alt=sse")) {
            val sep = if ("?" in resolved) "&" else "?"
            resolved = "$resolved${sep}alt=sse"
        }

        val redacted = resolved.toHttpUrlOrNull()?.let { redactUrl(it) } ?: resolved
        if (connection.authMethod == AuthMethod.QUERY_PARAM && plainApiKey.isNotEmpty()) {
            val paramName = connection.authQueryParamName.trim().ifEmpty { "key" }
            val parsed = resolved.toHttpUrlOrNull()
            if (parsed != null) {
                resolved = parsed.newBuilder()
                    .setQueryParameter(paramName, plainApiKey)
                    .build()
                    .toString()
                val redactedUrl = redactUrl(
                    parsed.newBuilder()
                        .setQueryParameter(paramName, "***")
                        .build()
                )
                return ResolvedEndpoint(url = resolved, redactedUrl = redactedUrl)
            }
        }
        return ResolvedEndpoint(url = resolved, redactedUrl = redacted)
    }

    fun resolveModelsEndpoint(
        connection: ConnectionConfig,
        plainApiKey: String = ""
    ): ResolvedEndpoint {
        val rawPath = connection.customModelsEndpointPath.trim().ifEmpty {
            connection.protocol.defaultModelsPath
        }
        return resolvePathWithAuth(connection, rawPath, plainApiKey)
    }

    fun resolveAudioTranscriptionEndpoint(
        connection: ConnectionConfig,
        plainApiKey: String = ""
    ): ResolvedEndpoint = resolvePathWithAuth(connection, "/v1/audio/transcriptions", plainApiKey)

    private fun resolvePathWithAuth(
        connection: ConnectionConfig,
        rawPath: String,
        plainApiKey: String
    ): ResolvedEndpoint {
        val cleanBase = stripKnownEndpointSuffix(connection.baseUrl)
        var resolved = joinBaseAndPath(cleanBase, rawPath)
        val redacted = resolved.toHttpUrlOrNull()?.let { redactUrl(it) } ?: resolved
        if (connection.authMethod == AuthMethod.QUERY_PARAM && plainApiKey.isNotEmpty()) {
            val paramName = connection.authQueryParamName.trim().ifEmpty { "key" }
            val parsed = resolved.toHttpUrlOrNull()
            if (parsed != null) {
                resolved = parsed.newBuilder()
                    .setQueryParameter(paramName, plainApiKey)
                    .build()
                    .toString()
                val redactedUrl = redactUrl(
                    parsed.newBuilder()
                        .setQueryParameter(paramName, "***")
                        .build()
                )
                return ResolvedEndpoint(url = resolved, redactedUrl = redactedUrl)
            }
        }
        return ResolvedEndpoint(url = resolved, redactedUrl = redacted)
    }

    fun joinBaseAndPath(baseUrl: String, endpointPath: String): String {
        val cleanPath = endpointPath.trim()
        if (cleanPath.startsWith("http://") || cleanPath.startsWith("https://")) {
            return cleanPath
        }

        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanPath.isEmpty()) return cleanBase

        val normalizedPath = if (cleanPath.startsWith("/")) cleanPath else "/$cleanPath"

        // Avoid duplicating version prefix such as /v1 + /v1/chat/completions or /v1beta + /v1beta/models
        val baseParsed = cleanBase.toHttpUrlOrNull()
        if (baseParsed != null) {
            val baseSegments = baseParsed.pathSegments.filter { it.isNotEmpty() }
            val pathWithoutQuery = normalizedPath.substringBefore("?")
            val querySuffix = if ("?" in normalizedPath) "?" + normalizedPath.substringAfter("?") else ""
            val pathSegments = pathWithoutQuery.trimStart('/').split('/').filter { it.isNotEmpty() }

            if (baseSegments.isNotEmpty() && pathSegments.isNotEmpty()) {
                // Check longest suffix of baseSegments matching prefix of pathSegments
                val maxOverlap = minOf(baseSegments.size, pathSegments.size)
                for (overlap in maxOverlap downTo 1) {
                    val baseTail = baseSegments.takeLast(overlap)
                    val pathHead = pathSegments.take(overlap)
                    if (baseTail == pathHead) {
                        val remaining = pathSegments.drop(overlap).joinToString("/")
                        val joined = if (remaining.isEmpty()) cleanBase else "$cleanBase/$remaining"
                        return joined + querySuffix
                    }
                }
            }
        }
        return "$cleanBase$normalizedPath"
    }

    fun buildHeaders(connection: ConnectionConfig, plainApiKey: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["Accept"] = "application/json, text/event-stream"
        headers["User-Agent"] = "HOMA/1.0"

        if (connection.protocol == ApiProtocol.ANTHROPIC_MESSAGES) {
            val version = connection.apiVersion.trim().ifEmpty { "2023-06-01" }
            headers["anthropic-version"] = version
        }

        if (plainApiKey.isNotEmpty()) {
            when (connection.authMethod) {
                AuthMethod.BEARER_TOKEN -> {
                    headers["Authorization"] = "Bearer $plainApiKey"
                }
                AuthMethod.X_API_KEY -> {
                    headers["x-api-key"] = plainApiKey
                }
                AuthMethod.CUSTOM_HEADER -> {
                    val headerName = connection.authHeaderName.trim().ifEmpty { "Authorization" }
                    headers[headerName] = plainApiKey
                }
                AuthMethod.QUERY_PARAM, AuthMethod.NONE -> Unit
            }
        }

        // Apply user-defined headers (can override anything without a whitelist, case-insensitively replacing User-Agent/Accept)
        connection.customHeaders.filter { it.enabled && it.name.isNotBlank() }.forEach { h ->
            val trimmedName = h.name.trim()
            val existingKey = headers.keys.firstOrNull { it.equals(trimmedName, ignoreCase = true) }
            if (existingKey != null && existingKey != trimmedName) {
                headers.remove(existingKey)
            }
            headers[trimmedName] = h.value
        }

        return headers
    }

    fun redactUrl(url: HttpUrl): String {
        val sensitiveNames = setOf("key", "api_key", "apikey", "token", "access_token", "secret")
        val builder = url.newBuilder()
        url.queryParameterNames.forEach { name ->
            if (name.lowercase() in sensitiveNames) {
                builder.setQueryParameter(name, "***")
            }
        }
        return builder.build().toString()
    }
}
