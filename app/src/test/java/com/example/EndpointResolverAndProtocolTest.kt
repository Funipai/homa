package com.example

import com.example.core.files.AudioUtils
import com.example.core.model.ApiProtocol
import com.example.core.model.AttachmentKind
import com.example.core.model.AuthMethod
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.ConnectionTestStatus
import com.example.core.model.CustomHeader
import com.example.core.model.MessageAttachment
import com.example.core.model.MessageRole
import com.example.core.model.ModelConfig
import com.example.core.network.ConnectionTester
import com.example.core.network.EndpointResolver
import com.example.core.network.ModelDiscoveryResult
import com.example.core.network.ModelDiscoveryService
import com.example.core.network.RequestBuilder
import com.example.core.network.ResponseParser
import com.example.core.network.StreamEvent
import com.example.core.network.UniversalAiClient
import com.example.ui.components.LatexParser
import com.example.ui.components.MathNode
import com.example.ui.components.findInlineMathEnd
import com.example.ui.components.formatMathPlainText
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EndpointResolverAndProtocolTest {

    @Test
    fun `endpoint resolver avoids duplicate v1 path segments`() {
        val conn = ConnectionConfig(
            name = "Custom Gateway",
            baseUrl = "https://openrouter.ai/api/v1/",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
        )
        val resolved = EndpointResolver.resolveChatEndpoint(conn, "deepseek/deepseek-r1", streaming = false)
        assertEquals("https://openrouter.ai/api/v1/chat/completions", resolved.url)

        val modelsResolved = EndpointResolver.resolveModelsEndpoint(conn)
        assertEquals("https://openrouter.ai/api/v1/models", modelsResolved.url)
    }

    @Test
    fun `endpoint resolver handles gemini model substitution and query key redaction`() {
        val conn = ConnectionConfig(
            name = "Gemini Custom",
            baseUrl = "https://generativelanguage.googleapis.com",
            protocol = ApiProtocol.GOOGLE_GEMINI,
            authMethod = AuthMethod.QUERY_PARAM,
            authQueryParamName = "key"
        )
        val resolved = EndpointResolver.resolveChatEndpoint(
            conn,
            modelId = "gemini-2.5-flash",
            streaming = true,
            plainApiKey = "secret-key-123"
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse&key=secret-key-123",
            resolved.url
        )
        assertTrue(resolved.redactedUrl.contains("key=***"))
        assertFalse(resolved.redactedUrl.contains("secret-key-123"))
    }

    @Test
    fun `request builder preserves arbitrary unknown custom parameters and document context`() {
        val msg = ChatMessage(
            conversationId = "c1",
            role = MessageRole.USER,
            content = "Summarize this",
            attachments = listOf(
                MessageAttachment(
                    name = "spec.txt",
                    mimeType = "text/plain",
                    sizeBytes = 20,
                    kind = AttachmentKind.DOCUMENT,
                    extractedText = "HOMA universal specification"
                )
            )
        )
        val payload = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            modelId = "custom-model-v2",
            messages = listOf(msg),
            systemPrompt = "Be precise",
            stream = true,
            connectionParamsJson = """{"temperature":0.4,"custom_vendor_flag":true,"top_k":40}""",
            modelParamsJson = """{"max_tokens":512}"""
        )
        assertEquals("custom-model-v2", payload.getString("model"))
        assertEquals(true, payload.getBoolean("stream"))
        assertEquals(0.4, payload.getDouble("temperature"), 0.001)
        assertEquals(true, payload.getBoolean("custom_vendor_flag"))
        assertEquals(40, payload.getInt("top_k"))
        assertEquals(512, payload.getInt("max_tokens"))

        val messagesArr = payload.getJSONArray("messages")
        assertEquals(2, messagesArr.length())
        assertTrue(messagesArr.getJSONObject(1).getString("content").contains("HOMA universal specification"))
    }

    @Test
    fun `request and response adapters handle Anthropic, Responses API, and Gemini payloads`() {
        val msg = ChatMessage(
            conversationId = "c1",
            role = MessageRole.USER,
            content = "Describe image",
            attachments = listOf(
                MessageAttachment(
                    name = "photo.png",
                    mimeType = "image/png",
                    sizeBytes = 100,
                    kind = AttachmentKind.IMAGE,
                    base64Data = "iVBORw0KGgo="
                )
            )
        )

        val anthropicReq = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.ANTHROPIC_MESSAGES,
            modelId = "claude-3-7-sonnet",
            messages = listOf(msg),
            systemPrompt = "System A",
            stream = true,
            connectionParamsJson = "{}",
            modelParamsJson = "{}"
        )
        assertEquals("System A", anthropicReq.getString("system"))
        assertEquals(4096, anthropicReq.getInt("max_tokens"))
        assertEquals("image", anthropicReq.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("type"))

        val anthropicParsed = ResponseParser.parseStreamChunk(
            ApiProtocol.ANTHROPIC_MESSAGES,
            """{"type":"content_block_delta","delta":{"type":"text_delta","text":"Salaam"}}"""
        )
        assertEquals("Salaam", anthropicParsed.textDelta)

        val responsesParsed = ResponseParser.parseStreamChunk(
            ApiProtocol.OPENAI_RESPONSES,
            """{"type":"response.output_text.delta","delta":"World"}"""
        )
        assertEquals("World", responsesParsed.textDelta)

        val geminiReq = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.GOOGLE_GEMINI,
            modelId = "gemini-2.5-flash",
            messages = listOf(msg),
            systemPrompt = "Sys G",
            stream = true,
            connectionParamsJson = """{"temperature":0.3}""",
            modelParamsJson = "{}"
        )
        assertEquals(0.3, geminiReq.getJSONObject("generationConfig").getDouble("temperature"), 0.001)
        val geminiParsed = ResponseParser.parseStreamChunk(
            ApiProtocol.GOOGLE_GEMINI,
            """{"candidates":[{"content":{"parts":[{"text":"Gemini OK"}]}}]}"""
        )
        assertEquals("Gemini OK", geminiParsed.textDelta)
    }

    @Test
    fun `universal client streams real SSE chunks and captures custom headers over HTTP`() = runBlocking {
        var capturedAuth = ""
        var capturedCustomHeader = ""
        val server = ServerSocket(0)
        val port = server.localPort

        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Authorization:", ignoreCase = true)) {
                        capturedAuth = line.substringAfter(":").trim()
                    }
                    if (line.startsWith("X-Homa-Custom:", ignoreCase = true)) {
                        capturedCustomHeader = line.substringAfter(":").trim()
                    }
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                if (contentLength > 0) {
                    val buf = CharArray(contentLength)
                    reader.read(buf, 0, contentLength)
                }

                val sseBody = buildString {
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"}}]}\n\n")
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"HOMA!\"}}],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2}}\n\n")
                    append("data: [DONE]\n\n")
                }
                val resp = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/event-stream\r\n")
                    append("Content-Length: ${sseBody.toByteArray().size}\r\n")
                    append("Connection: close\r\n\r\n")
                    append(sseBody)
                }
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }

        val conn = ConnectionConfig(
            name = "Loopback OpenAI",
            baseUrl = "http://127.0.0.1:$port",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            authMethod = AuthMethod.BEARER_TOKEN,
            customHeaders = listOf(CustomHeader(name = "X-Homa-Custom", value = "active", enabled = true))
        )
        val client = UniversalAiClient()
        val events = client.sendChat(
            connection = conn,
            plainApiKey = "test-key-xyz",
            modelId = "gpt-custom",
            modelConfig = null,
            messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
            systemPrompt = "",
            stream = true
        ).toList()

        serverThread.join(3000)

        assertEquals("Bearer test-key-xyz", capturedAuth)
        assertEquals("active", capturedCustomHeader)
        val completed = events.filterIsInstance<StreamEvent.Completed>().single()
        assertEquals("Hello HOMA!", completed.fullText)
        assertEquals(10, completed.promptTokens)
        assertEquals(2, completed.completionTokens)
    }

    @Test
    fun `connection tester classifies HTTP 401 authentication errors accurately`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var len = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        len = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                if (len > 0) reader.read(CharArray(len), 0, len)
                val errBody = """{"error":{"message":"Invalid API key provided"}}"""
                val resp = "HTTP/1.1 401 Unauthorized\r\nContent-Type: application/json\r\nContent-Length: ${errBody.length}\r\nConnection: close\r\n\r\n$errBody"
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }

        val conn = ConnectionConfig(
            name = "Test Auth Fail",
            baseUrl = "http://127.0.0.1:$port",
            defaultModelId = "model-a"
        )
        val res = ConnectionTester().testConnection(conn, "bad-key")
        serverThread.join(3000)

        assertEquals(ConnectionTestStatus.AUTH_ERROR, res.status)
        assertEquals(401, res.httpCode)
        assertTrue(res.endpointReachable)
        assertFalse(res.authValid)
        assertTrue(res.detailMessage.contains("Invalid API key"))
    }

    @Test
    fun `model discovery parses models list from endpoint`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val body = """{"data":[{"id":"qwen-2.5-72b","context_length":32768},{"id":"deepseek-r1"}]}"""
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }

        val conn = ConnectionConfig(name = "Test Discovery", baseUrl = "http://127.0.0.1:$port")
        val result = ModelDiscoveryService().discoverModels(conn, "k")
        serverThread.join(3000)

        assertTrue(result is ModelDiscoveryResult.Success)
        val models = (result as ModelDiscoveryResult.Success).models
        assertEquals(2, models.size)
        assertEquals("qwen-2.5-72b", models[0].modelId)
        assertEquals(32768, models[0].contextWindow)
    }

    @Test
    fun `model discovery parses top-level JSON array and display_name field`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val body = """[{"id":"gpt-6.1-sol","display_name":"GPT-6.1 Sol"}]"""
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }

        val conn = ConnectionConfig(name = "Array Discovery", baseUrl = "http://127.0.0.1:$port")
        val result = ModelDiscoveryService().discoverModels(conn, "k")
        serverThread.join(3000)

        assertTrue(result is ModelDiscoveryResult.Success)
        val models = (result as ModelDiscoveryResult.Success).models
        assertEquals(1, models.size)
        assertEquals("gpt-6.1-sol", models[0].modelId)
        assertEquals("GPT-6.1 Sol", models[0].displayName)
    }

    @Test
    fun `client and connection tester adapt automatically to responses api and client user-agent restrictions`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        var userAgent = ""
                        var contentLength = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("User-Agent:", ignoreCase = true)) {
                                userAgent = line.substringAfter(":").trim()
                            }
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        val bodyBuf = if (contentLength > 0) {
                            val buf = CharArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = reader.read(buf, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            String(buf, 0, read)
                        } else ""

                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val (statusLine, contentType, respBody) = when {
                            path.endsWith("/chat/completions") -> Triple(
                                "HTTP/1.1 400 Bad Request",
                                "application/json",
                                """{"error":{"code":"chat_completions_disabled","message":"Use /v1/responses instead"}}"""
                            )
                            path.endsWith("/responses") && !userAgent.contains("opencode", ignoreCase = true) -> Triple(
                                "HTTP/1.1 403 Forbidden",
                                "application/json",
                                """{"error":{"code":"client_not_allowed","message":"Only Codex, Claude Code, OpenCode clients allowed"}}"""
                            )
                            path.endsWith("/responses") && bodyBuf.contains("\"stream\":true") -> Triple(
                                "HTTP/1.1 200 OK",
                                "text/event-stream",
                                "event: response.output_text.delta\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"Working \"}\n\n" +
                                    "event: response.output_text.delta\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"OK!\"}\n\n" +
                                    "event: response.completed\ndata: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":10,\"output_tokens\":4}}}\n\n"
                            )
                            else -> Triple(
                                "HTTP/1.1 200 OK",
                                "application/json",
                                """{"object":"response","output":[{"type":"message","role":"assistant","content":[{"type":"output_text","text":"OK"}]}]}"""
                            )
                        }
                        val respBytes = respBody.toByteArray()
                        val header = "$statusLine\r\nContent-Type: $contentType\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(respBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val initialConn = ConnectionConfig(
                name = "Relay Gateway",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                defaultModelId = "gpt-6.1-sol"
            )

            // Verify ConnectionTester adapts automatically and returns SUCCESS + adaptedConnection
            val testRes = ConnectionTester().testConnection(initialConn, "sample-key")
            assertEquals(ConnectionTestStatus.SUCCESS, testRes.status)
            assertTrue(testRes.modelResponded)
            assertEquals(ApiProtocol.OPENAI_RESPONSES, testRes.adaptedConnection?.protocol)
            assertTrue(
                testRes.adaptedConnection?.customHeaders?.any {
                    it.name.equals("User-Agent", ignoreCase = true) && it.value.contains("opencode")
                } == true
            )

            // Verify UniversalAiClient also adapts automatically on streaming chat
            val events = UniversalAiClient().sendChat(
                connection = initialConn,
                plainApiKey = "sample-key",
                modelId = "gpt-6.1-sol",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
                systemPrompt = "",
                stream = true
            ).toList()

            val adaptedEvt = events.filterIsInstance<StreamEvent.ConnectionAdapted>().single()
            assertEquals(ApiProtocol.OPENAI_RESPONSES, adaptedEvt.updatedConnection.protocol)
            val completed = events.filterIsInstance<StreamEvent.Completed>().single()
            assertEquals("Working OK!", completed.fullText)
            assertEquals(10, completed.promptTokens)
            assertEquals(4, completed.completionTokens)
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `client and connection tester adapt automatically to Claude Code only client restrictions`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpLine(input) ?: return@use
                        var userAgent = ""
                        var contentLength = 0
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("User-Agent:", ignoreCase = true)) {
                                userAgent = line.substringAfter(":").trim()
                            }
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        val bodyBuf = if (contentLength > 0) {
                            val bytes = ByteArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = input.read(bytes, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            String(bytes, 0, read, Charsets.UTF_8)
                        } else ""

                        val hasClaudeUa = userAgent.startsWith("claude-cli/", ignoreCase = true)
                        val hasClaudeSys = bodyBuf.contains("You are Claude Code", ignoreCase = true)
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()

                        val (statusLine, contentType, respBody) = when {
                            !hasClaudeUa || !hasClaudeSys -> Triple(
                                "HTTP/1.1 403 Forbidden",
                                "application/json",
                                """{"error":{"code":"client_not_allowed","message":"本站 Claude 模型仅支持 Claude Code 客户端使用","type":"permission_error"}}"""
                            )
                            path.endsWith("/chat/completions") && bodyBuf.contains("\"stream\":true") -> Triple(
                                "HTTP/1.1 200 OK",
                                "text/event-stream",
                                "data: {\"choices\":[{\"delta\":{\"content\":\"Claude OK\"}}]}\n\ndata: [DONE]\n\n"
                            )
                            else -> Triple(
                                "HTTP/1.1 200 OK",
                                "application/json",
                                """{"choices":[{"message":{"role":"assistant","content":"OK"}}]}"""
                            )
                        }
                        val respBytes = respBody.toByteArray(Charsets.UTF_8)
                        val header = "$statusLine\r\nContent-Type: $contentType\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(respBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val initialConn = ConnectionConfig(
                name = "Claude Relay",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                defaultModelId = "claude-opus-5"
            )

            val testRes = ConnectionTester().testConnection(initialConn, "sample-key")
            assertEquals(ConnectionTestStatus.SUCCESS, testRes.status)
            assertTrue(testRes.modelResponded)
            assertTrue(
                testRes.adaptedConnection?.customHeaders?.any {
                    it.name.equals("User-Agent", ignoreCase = true) && it.value.startsWith("claude-cli/")
                } == true
            )

            val events = UniversalAiClient().sendChat(
                connection = initialConn,
                plainApiKey = "sample-key",
                modelId = "claude-opus-5",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
                systemPrompt = "",
                stream = true
            ).toList()

            val adaptedEvt = events.filterIsInstance<StreamEvent.ConnectionAdapted>().single()
            assertTrue(
                adaptedEvt.updatedConnection.customHeaders.any {
                    it.name.equals("User-Agent", ignoreCase = true) && it.value.startsWith("claude-cli/")
                }
            )
            val completed = events.filterIsInstance<StreamEvent.Completed>().single()
            assertEquals("Claude OK", completed.fullText)
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    private fun readHttpLine(input: java.io.InputStream): String? {
        val baos = java.io.ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString(Charsets.UTF_8)
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString(Charsets.UTF_8)
    }

    @Test
    fun `request builder excludes error and sending messages and response parser ignores json null`() {
        val messages = listOf(
            ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hello"),
            ChatMessage(
                conversationId = "c1",
                role = MessageRole.ASSISTANT,
                content = "",
                status = com.example.core.model.MessageStatus.ERROR,
                errorDetail = "500"
            ),
            ChatMessage(
                conversationId = "c1",
                role = MessageRole.ASSISTANT,
                content = "",
                status = com.example.core.model.MessageStatus.SENDING
            )
        )
        val payload = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            modelId = "gpt-4o",
            messages = messages,
            systemPrompt = "",
            stream = true,
            connectionParamsJson = "{}",
            modelParamsJson = "{}"
        )
        val arr = payload.getJSONArray("messages")
        assertEquals(1, arr.length())
        assertEquals("Hello", arr.getJSONObject(0).getString("content"))

        val chunkWithNull = ResponseParser.parseStreamChunk(
            ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            """{"choices":[{"delta":{"content":null,"reasoning_content":null}}]}"""
        )
        assertEquals("", chunkWithNull.textDelta)
        assertEquals("", chunkWithNull.reasoningDelta)
    }

    @Test
    fun `universal client parses SSE text lines returned under application json content type`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var len = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        len = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                if (len > 0) reader.read(CharArray(len), 0, len)
                val sseBody = "event: response.output_text.delta\n" +
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Fallback \"}\n\n" +
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"SSE\"}\n\n" +
                    "data: [DONE]\n\n"
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${sseBody.length}\r\nConnection: close\r\n\r\n$sseBody"
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }

        val conn = ConnectionConfig(
            name = "Mislabelled SSE",
            baseUrl = "http://127.0.0.1:$port",
            protocol = ApiProtocol.OPENAI_RESPONSES
        )
        val events = UniversalAiClient().sendChat(
            connection = conn,
            plainApiKey = "k",
            modelId = "m1",
            modelConfig = null,
            messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
            systemPrompt = "",
            stream = true
        ).toList()
        serverThread.join(3000)

        val completed = events.filterIsInstance<StreamEvent.Completed>().single()
        assertEquals("Fallback SSE", completed.fullText)
    }

    @Test
    fun `endpoint resolver redacts query parameters and persian locale rounding avoids crash`() {
        val conn = ConnectionConfig(
            name = "Query Secret",
            baseUrl = "https://example.com/v1?api_key=supersecret123",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
        )
        val chatEp = EndpointResolver.resolveChatEndpoint(conn, "gpt-4o", streaming = false)
        val modelsEp = EndpointResolver.resolveModelsEndpoint(conn)
        assertFalse(chatEp.redactedUrl.contains("supersecret123"))
        assertFalse(modelsEp.redactedUrl.contains("supersecret123"))

        val prevLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("fa"))
            val sliderVal = 0.734f
            val rounded = (sliderVal * 100.0).let { kotlin.math.round(it) / 100.0 }
            assertEquals(0.73, rounded, 0.0001)
            assertEquals("0.73", String.format(java.util.Locale.US, "%.2f", sliderVal))
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun `latex parser handles nested fractions, roots, matrices, and inline currency guard`() {
        val quadAst = LatexParser.parse("""x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}""")
        assertTrue(quadAst is MathNode.Row)
        val quadPlain = formatMathPlainText("""x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}""")
        assertFalse(quadPlain.contains("\\frac"))
        assertFalse(quadPlain.contains("\\sqrt"))
        assertTrue(quadPlain.contains("±"))
        assertTrue(quadPlain.contains("√"))
        assertTrue(quadPlain.contains("b²"))

        val matrixAst = LatexParser.parse("""\begin{pmatrix} 1 & 2 \\ 3 & 4 \end{pmatrix}""")
        assertTrue(matrixAst is MathNode.Matrix)
        assertEquals(2, (matrixAst as MathNode.Matrix).rows.size)

        // Spaced inline math is accepted; plain currency "$50 to $100" is ignored
        val spacedMath = "Result is $ x + 1 $ here"
        val startMath = spacedMath.indexOf('$')
        assertEquals(spacedMath.lastIndexOf('$'), findInlineMathEnd(spacedMath, startMath))

        val currencyText = "The price is $50 to $100 today"
        val startCurr = currencyText.indexOf('$')
        assertEquals(-1, findInlineMathEnd(currencyText, startCurr))
    }

    @Test
    fun `audio wav builder and protocol payloads support native audio and transcript fallback`() = runBlocking {
        val pcm = ByteArray(3200) { (it % 100).toByte() }
        val wav = AudioUtils.buildWavBytes(pcm)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals(44 + pcm.size, wav.size)

        val audioAtt = MessageAttachment(
            name = "Voice 0:04",
            mimeType = "audio/wav",
            sizeBytes = wav.size.toLong(),
            kind = AttachmentKind.AUDIO,
            base64Data = "UklGRg==",
            extractedText = "دو بعلاوه دو چند می‌شود؟",
            durationMs = 4000L
        )
        val voiceMsg = ChatMessage(
            conversationId = "c1",
            role = MessageRole.USER,
            content = "",
            attachments = listOf(audioAtt)
        )

        // Gemini receives native inlineData audio
        val geminiPayload = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.GOOGLE_GEMINI,
            modelId = "gemini-2.5-flash",
            messages = listOf(voiceMsg),
            systemPrompt = "",
            stream = false,
            connectionParamsJson = "{}",
            modelParamsJson = "{}"
        )
        val geminiParts = geminiPayload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("audio/wav", geminiParts.getJSONObject(0).getJSONObject("inlineData").getString("mimeType"))

        // OpenAI audio-capable model receives input_audio
        val audioModelCfg = ModelConfig(
            connectionId = "conn1",
            modelId = "gpt-4o-audio-preview",
            displayName = "GPT-4o Audio",
            audio = CapabilityState.SUPPORTED
        )
        val openAiAudioPayload = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            modelId = "gpt-4o-audio-preview",
            messages = listOf(voiceMsg),
            systemPrompt = "",
            stream = false,
            connectionParamsJson = "{}",
            modelParamsJson = "{}",
            modelConfig = audioModelCfg
        )
        val openAiParts = openAiAudioPayload.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("input_audio", openAiParts.getJSONObject(0).getString("type"))
        assertEquals("wav", openAiParts.getJSONObject(0).getJSONObject("input_audio").getString("format"))

        // Responses / text-only models receive the transcript clearly
        val responsesPayload = RequestBuilder.buildChatPayload(
            protocol = ApiProtocol.OPENAI_RESPONSES,
            modelId = "gpt-5",
            messages = listOf(voiceMsg),
            systemPrompt = "",
            stream = false,
            connectionParamsJson = "{}",
            modelParamsJson = "{}"
        )
        val respText = responsesPayload.getJSONArray("input").getJSONObject(0)
            .getJSONArray("content").getJSONObject(0).getString("text")
        assertTrue(respText.contains("دو بعلاوه دو چند می‌شود؟"))

        // Multipart /v1/audio/transcriptions endpoint test
        val tmpWav = java.io.File.createTempFile("homa_test_voice", ".wav")
        tmpWav.writeBytes(wav)
        val server = ServerSocket(0)
        val port = server.localPort
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                if (contentLength > 0) {
                    val buf = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val r = reader.read(buf, read, contentLength - read)
                        if (r < 0) break
                        read += r
                    }
                }
                val body = """{"text":"What is two plus two?"}"""
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                socket.getOutputStream().write(resp.toByteArray())
                socket.getOutputStream().flush()
            }
            server.close()
        }
        try {
            val conn = ConnectionConfig(name = "STT", baseUrl = "http://127.0.0.1:$port")
            val result = UniversalAiClient().transcribeAudio(conn, "k", tmpWav)
            serverThread.join(3000)
            assertTrue(result.isSuccess)
            assertEquals("What is two plus two?", result.getOrNull())
        } finally {
            tmpWav.delete()
        }
    }

    @Test
    fun `same connection switches seamlessly between Codex opencode and Claude Code models in both directions`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpLine(input) ?: return@use
                        var userAgent = ""
                        var xApp = ""
                        var contentLength = 0
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("User-Agent:", ignoreCase = true)) userAgent = line.substringAfter(":").trim()
                            if (line.startsWith("x-app:", ignoreCase = true)) xApp = line.substringAfter(":").trim()
                            if (line.startsWith("Content-Length:", ignoreCase = true)) contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                        val bodyStr = if (contentLength > 0) {
                            val bytes = ByteArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = input.read(bytes, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            String(bytes, 0, read, Charsets.UTF_8)
                        } else ""

                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val (status, body) = when {
                            bodyStr.contains("\"model\":\"claude-opus-5\"") -> when {
                                path.endsWith("/responses") ->
                                    "HTTP/1.1 404 Not Found" to """{"error":{"message":"Use /v1/chat/completions for Claude"}}"""
                                !userAgent.startsWith("claude-cli/") || !bodyStr.contains("You are Claude Code") ->
                                    "HTTP/1.1 403 Forbidden" to """{"error":{"code":"client_not_allowed","message":"Only Claude Code clients allowed for Claude models"}}"""
                                else ->
                                    "HTTP/1.1 200 OK" to """{"choices":[{"message":{"role":"assistant","content":"Switched to Claude OK"}}]}"""
                            }
                            bodyStr.contains("\"model\":\"gpt-5-codex\"") -> when {
                                path.endsWith("/chat/completions") ->
                                    "HTTP/1.1 400 Bad Request" to """{"error":{"code":"chat_completions_disabled","message":"Use /v1/responses instead"}}"""
                                !userAgent.contains("opencode", ignoreCase = true) || xApp.isNotEmpty() ->
                                    "HTTP/1.1 403 Forbidden" to """{"error":{"code":"client_not_allowed","message":"Only Codex, Claude Code, OpenCode clients allowed"}}"""
                                else ->
                                    "HTTP/1.1 200 OK" to """{"object":"response","output":[{"type":"message","role":"assistant","content":[{"type":"output_text","text":"Switched to Codex OK"}]}]}"""
                            }
                            else -> "HTTP/1.1 400 Bad Request" to """{"error":{"message":"Unknown model"}}"""
                        }
                        val respBytes = body.toByteArray(Charsets.UTF_8)
                        val header = "$status\r\nContent-Type: application/json\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(respBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val client = UniversalAiClient()

            // Start from an already Codex-adapted connection -> switch to Claude model on same gateway
            val codexAdaptedConn = ConnectionConfig(
                name = "Unified Relay",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_RESPONSES,
                customHeaders = listOf(CustomHeader(name = "User-Agent", value = "opencode/1.0.0", enabled = true))
            )
            val claudeEvents = client.sendChat(
                connection = codexAdaptedConn,
                plainApiKey = "k",
                modelId = "claude-opus-5",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
                systemPrompt = "",
                stream = false
            ).toList()

            val claudeAdapted = claudeEvents.filterIsInstance<StreamEvent.ConnectionAdapted>().single().updatedConnection
            assertEquals(ApiProtocol.OPENAI_CHAT_COMPLETIONS, claudeAdapted.protocol)
            assertEquals("Switched to Claude OK", claudeEvents.filterIsInstance<StreamEvent.Completed>().single().fullText)

            // Now switch from that Claude-adapted connection back to gpt-5-codex on the same gateway
            val codexEvents = client.sendChat(
                connection = claudeAdapted,
                plainApiKey = "k",
                modelId = "gpt-5-codex",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
                systemPrompt = "",
                stream = false
            ).toList()

            val reAdaptedCodex = codexEvents.filterIsInstance<StreamEvent.ConnectionAdapted>().single().updatedConnection
            assertEquals(ApiProtocol.OPENAI_RESPONSES, reAdaptedCodex.protocol)
            assertFalse(reAdaptedCodex.customHeaders.any { it.name.equals("x-app", ignoreCase = true) })
            assertEquals("Switched to Codex OK", codexEvents.filterIsInstance<StreamEvent.Completed>().single().fullText)
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `base url normalization, endpoint suffix stripping, and provider inference work automatically`() {
        assertEquals("https://api.openai.com", EndpointResolver.normalizeBaseUrl("api.openai.com/"))
        assertEquals("http://localhost:11434", EndpointResolver.normalizeBaseUrl("localhost:11434/"))
        assertEquals("http://192.168.1.50:8080", EndpointResolver.normalizeBaseUrl("192.168.1.50:8080"))

        val pastedChatConn = ConnectionConfig(
            name = "Pasted Chat Path",
            baseUrl = "api.deepseek.com/v1/chat/completions",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
        )
        assertEquals("https://api.deepseek.com/v1/chat/completions", EndpointResolver.resolveChatEndpoint(pastedChatConn, "deepseek-chat", streaming = false).url)
        assertEquals("https://api.deepseek.com/v1/models", EndpointResolver.resolveModelsEndpoint(pastedChatConn).url)

        val anthropicDefault = EndpointResolver.inferProviderDefaults("https://example-proxy.com", "sk-ant-api03-xyz")
        assertEquals(ApiProtocol.ANTHROPIC_MESSAGES to AuthMethod.X_API_KEY, anthropicDefault)

        val geminiDefault = EndpointResolver.inferProviderDefaults("https://example-proxy.com", "AIzaSyDemoKey123")
        assertEquals(ApiProtocol.GOOGLE_GEMINI to AuthMethod.QUERY_PARAM, geminiDefault)
    }

    @Test
    fun `client sanitizes unsupported reasoning parameters and handles anthropic key defaults automatically`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        var lastRequestPath = ""
        var lastHeaderXApiKey = ""

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpLine(input) ?: return@use
                        var xApiKey = ""
                        var contentLength = 0
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("x-api-key:", ignoreCase = true)) xApiKey = line.substringAfter(":").trim()
                            if (line.startsWith("Content-Length:", ignoreCase = true)) contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                        val bodyStr = if (contentLength > 0) {
                            val bytes = ByteArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = input.read(bytes, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            String(bytes, 0, read, Charsets.UTF_8)
                        } else ""

                        lastRequestPath = requestLine.split(" ").getOrNull(1).orEmpty()
                        lastHeaderXApiKey = xApiKey

                        val (status, respBody) = when {
                            lastRequestPath.endsWith("/messages") && xApiKey == "sk-ant-test-key" ->
                                "HTTP/1.1 200 OK" to """{"content":[{"type":"text","text":"Anthropic Auto OK"}]}"""
                            bodyStr.contains("\"max_tokens\"") ->
                                "HTTP/1.1 400 Bad Request" to """{"error":{"message":"Unsupported parameter: 'max_tokens' is not supported with this model. Use 'max_completion_tokens' instead."}}"""
                            bodyStr.contains("\"temperature\"") ->
                                "HTTP/1.1 400 Bad Request" to """{"error":{"message":"Unsupported value: 'temperature' does not support 0.7 with this model. Only the default (1) value is supported."}}"""
                            bodyStr.contains("\"max_completion_tokens\"") && !bodyStr.contains("\"temperature\"") ->
                                "HTTP/1.1 200 OK" to """{"choices":[{"message":{"role":"assistant","content":"Reasoning Params OK"}}]}"""
                            else ->
                                "HTTP/1.1 400 Bad Request" to """{"error":{"message":"Unexpected payload: $bodyStr"}}"""
                        }
                        val respBytes = respBody.toByteArray(Charsets.UTF_8)
                        val header = "$status\r\nContent-Type: application/json\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(respBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val client = UniversalAiClient()
            // 1. Parameter sanitization retry for reasoning models (drops temperature, swaps max_tokens -> max_completion_tokens)
            val reasoningConn = ConnectionConfig(
                name = "Reasoning Model",
                baseUrl = "http://127.0.0.1:$port",
                customParametersJson = """{"temperature":0.7,"max_tokens":512}"""
            )
            val reasoningEvents = client.sendChat(
                connection = reasoningConn,
                plainApiKey = "sk-openai-test",
                modelId = "o3-mini",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "2+2?")),
                systemPrompt = "",
                stream = false
            ).toList()
            assertEquals("Reasoning Params OK", reasoningEvents.filterIsInstance<StreamEvent.Completed>().single().fullText)

            // 2. Auto-infer Anthropic Messages + x-api-key from sk-ant-* key even with default OpenAI/Bearer form values
            val defaultFormConn = ConnectionConfig(
                name = "Anthropic Key Only",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                authMethod = AuthMethod.BEARER_TOKEN
            )
            val anthropicEvents = client.sendChat(
                connection = defaultFormConn,
                plainApiKey = "sk-ant-test-key",
                modelId = "claude-3-7-sonnet",
                modelConfig = null,
                messages = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Hi")),
                systemPrompt = "",
                stream = false
            ).toList()
            assertEquals("Anthropic Auto OK", anthropicEvents.filterIsInstance<StreamEvent.Completed>().single().fullText)
            assertEquals("sk-ant-test-key", lastHeaderXApiKey)
            assertTrue(lastRequestPath.endsWith("/v1/messages"))
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `model discovery falls back to ollama api tags endpoint when v1 models returns 404`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpLine(input) ?: return@use
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                        }
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val (status, body) = if (path == "/api/tags") {
                            "HTTP/1.1 200 OK" to """{"models":[{"name":"llama3.2:latest","model":"llama3.2:latest"}]}"""
                        } else {
                            "HTTP/1.1 404 Not Found" to """{"error":{"message":"Not found"}}"""
                        }
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        val header = "$status\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(bytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val conn = ConnectionConfig(
                name = "Local Ollama",
                baseUrl = "127.0.0.1:$port",
                authMethod = AuthMethod.NONE
            )
            val result = ModelDiscoveryService().discoverModels(conn, "")
            assertTrue(result is ModelDiscoveryResult.Success)
            val success = result as ModelDiscoveryResult.Success
            assertEquals(1, success.models.size)
            assertEquals("llama3.2:latest", success.models[0].modelId)
            assertEquals("/api/tags", success.adaptedConnection?.customModelsEndpointPath)
            assertEquals("http://127.0.0.1:$port", success.adaptedConnection?.baseUrl)
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `audio transcription strips claude auto headers, retries candidate STT models, and falls back to audio chat models`() = runBlocking {
        val wav = AudioUtils.buildWavBytes(ByteArray(3200) { (it % 80).toByte() })
        val tmpWav = java.io.File.createTempFile("homa_claude_voice", ".wav")
        tmpWav.writeBytes(wav)

        val server = ServerSocket(0)
        val port = server.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        var sttAttemptCount = 0

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpLine(input) ?: return@use
                        var userAgent = ""
                        var contentLength = 0
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("User-Agent:", ignoreCase = true)) userAgent = line.substringAfter(":").trim()
                            if (line.startsWith("Content-Length:", ignoreCase = true)) contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                        val bodyStr = if (contentLength > 0) {
                            val bytes = ByteArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = input.read(bytes, read, contentLength - read)
                                if (r < 0) break
                                read += r
                            }
                            String(bytes, 0, read, Charsets.UTF_8)
                        } else ""

                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val (status, body) = when {
                            path.endsWith("/audio/transcriptions") -> {
                                sttAttemptCount++
                                when {
                                    userAgent.startsWith("claude-cli/") ->
                                        "HTTP/1.1 403 Forbidden" to """{"error":{"message":"claude-cli header not accepted on STT"}}"""
                                    bodyStr.contains("whisper-1") ->
                                        "HTTP/1.1 403 Forbidden" to """{"error":{"message":"whisper-1 not enabled for this token"}}"""
                                    else ->
                                        "HTTP/1.1 200 OK" to """{"text":"Transcribed without Claude header block"}"""
                                }
                            }
                            path.endsWith("/chat/completions") ->
                                "HTTP/1.1 200 OK" to """{"choices":[{"message":{"role":"assistant","content":"Gemini Relay Transcript"}}]}"""
                            else -> "HTTP/1.1 404 Not Found" to """{"error":{"message":"Not found"}}"""
                        }
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        val header = "$status\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(bytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val client = UniversalAiClient()
            val claudeAdaptedConn = ConnectionConfig(
                name = "Claude Gateway",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                customHeaders = listOf(
                    CustomHeader(name = "User-Agent", value = "claude-cli/2.1.2 (external, cli)", enabled = true),
                    CustomHeader(name = "x-app", value = "cli", enabled = true)
                )
            )
            // 1. Auto-clears claude-cli header and falls back from whisper-1 (403) -> gpt-4o-mini-transcribe (200)
            val sttRes = client.transcribeAudio(claudeAdaptedConn, "k", tmpWav)
            assertTrue(sttRes.isSuccess)
            assertEquals("Transcribed without Claude header block", sttRes.getOrNull())
            assertTrue(sttAttemptCount >= 2)

            // 2. Chat-model fallback (e.g. Gemini on same gateway) works cleanly even from Anthropic connection config
            val viaModelRes = client.transcribeAudioViaChatModel(
                connection = claudeAdaptedConn.copy(protocol = ApiProtocol.ANTHROPIC_MESSAGES),
                plainApiKey = "k",
                modelId = "gemini-2.5-flash",
                modelConfig = null,
                audioFile = tmpWav
            )
            assertTrue(viaModelRes.isSuccess)
            assertEquals("Gemini Relay Transcript", viaModelRes.getOrNull())
        } finally {
            tmpWav.delete()
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }
}
