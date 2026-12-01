package com.example

import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.core.agent.AgentToolExecutor
import com.example.core.agent.AgenticParser
import com.example.core.agent.AgenticRunner
import com.example.core.agent.JalaliCalendarHelper
import com.example.core.agent.MathExpressionEvaluator
import com.example.core.agent.ParsedToolCall
import com.example.core.automation.AppAliasResolver
import com.example.core.automation.DeviceAutomationBridge
import com.example.core.automation.InstalledAppInfo
import com.example.core.model.AgentConfig
import com.example.core.model.AgentStepKind
import com.example.core.model.AgentStepStatus
import com.example.core.model.AgentToolType
import com.example.core.model.ApiProtocol
import com.example.core.model.AppLanguage
import com.example.core.model.AuthMethod
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.Conversation
import com.example.core.model.MessageRole
import com.example.core.network.UniversalAiClient
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgenticEngineTest {

    private lateinit var app: HomaApplication

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        runBlocking {
            app.repository.clearAllAppData()
        }
    }

    @Test
    fun `math evaluator handles precedence, powers, functions, and constants`() {
        assertEquals("492", MathExpressionEvaluator.formatNumber(MathExpressionEvaluator.evaluate("(120 * 4) + sqrt(144)")))
        assertEquals("2048", MathExpressionEvaluator.formatNumber(MathExpressionEvaluator.evaluate("2^11")))
        assertEquals(2.0, MathExpressionEvaluator.evaluate("log(2, 4)"), 1e-9)
        assertEquals(1.0, MathExpressionEvaluator.evaluate("sin(pi / 2)"), 1e-9)
        assertEquals("5", MathExpressionEvaluator.formatNumber(MathExpressionEvaluator.evaluate("max(2, 5, -9)")))
    }

    @Test
    fun `jalali calendar helper converts known Gregorian dates accurately`() {
        // 2025-03-21 is 1404-01-01 (Nowruz)
        assertEquals(Triple(1404, 1, 1), JalaliCalendarHelper.gregorianToJalali(2025, 3, 21))
        // 2024-03-20 is 1403-01-01 (leap year equinox)
        assertEquals(Triple(1403, 1, 1), JalaliCalendarHelper.gregorianToJalali(2024, 3, 20))
    }

    @Test
    fun `agentic parser extracts thoughts, tool calls, and strips internal XML tags`() {
        val raw = """
            <thought>First compute 15*12 before answering.</thought>
            <tool_call>{"tool": "calculate", "args": {"expression": "15 * 12"}}</tool_call>
            Here is an intermediate note.
        """.trimIndent()
        val parsed = AgenticParser.parseTurn(raw)
        assertEquals(1, parsed.thoughts.size)
        assertEquals("First compute 15*12 before answering.", parsed.thoughts.first())
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("calculate", parsed.toolCalls.first().tool)
        assertEquals("15 * 12", parsed.toolCalls.first().args.getString("expression"))
        assertEquals("Here is an intermediate note.", parsed.visibleText)
    }

    @Test
    fun `tool executor runs calculator, datetime, webpage fetch, and Room chat memory`() = runBlocking {
        // Seed another conversation for memory search
        app.repository.upsertConversation(
            Conversation(id = "mem-conv", title = "Roadmap Alpha", modelId = "gpt-5")
        )
        app.repository.upsertMessage(
            ChatMessage(
                conversationId = "mem-conv",
                role = MessageRole.USER,
                content = "Our release codename is Phoenix-X9 and target Q4."
            )
        )

        val executor = AgentToolExecutor(app.repository)

        val calc = executor.execute(
            ParsedToolCall("calculate", JSONObject("""{"expression":"(25^2) - 25"}""")),
            AgentToolType.entries.toSet()
        )
        assertTrue(calc.isSuccess)
        assertTrue(calc.getOrThrow().contains("600"))

        val dt = executor.execute(
            ParsedToolCall("current_datetime", JSONObject("""{"timezone":"Asia/Tehran"}""")),
            AgentToolType.entries.toSet()
        )
        assertTrue(dt.isSuccess)
        assertTrue(dt.getOrThrow().contains("Jalali (Persian):"))

        val mem = executor.execute(
            ParsedToolCall("search_chat_memory", JSONObject("""{"query":"Phoenix-X9"}""")),
            AgentToolType.entries.toSet(),
            excludeConversationId = "current-conv"
        )
        assertTrue(mem.isSuccess)
        assertTrue(mem.getOrThrow().contains("Roadmap Alpha"))

        // Verify disabled tool is rejected cleanly
        val disabled = executor.execute(
            ParsedToolCall("calculate", JSONObject("""{"expression":"1+1"}""")),
            enabledTools = setOf(AgentToolType.DATETIME)
        )
        assertTrue(disabled.isFailure)

        // Verify real webpage fetch against local HTTP server
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        val t = thread {
            while (running.get()) {
                try {
                    server.accept().use { s ->
                        val br = BufferedReader(InputStreamReader(s.getInputStream()))
                        while (true) {
                            val line = br.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val html = "<html><head><title>Homa Test Page</title></head><body><script>ignore()</script><h1>Agent Fact</h1><p>Status: Operational</p></body></html>"
                        val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${html.length}\r\nConnection: close\r\n\r\n$html"
                        s.getOutputStream().write(resp.toByteArray())
                        s.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }
        try {
            val web = executor.execute(
                ParsedToolCall("fetch_webpage", JSONObject("""{"url":"http://127.0.0.1:$port/docs"}""")),
                AgentToolType.entries.toSet()
            )
            assertTrue(web.isSuccess)
            val body = web.getOrThrow()
            assertTrue(body.contains("Homa Test Page"))
            assertTrue(body.contains("Status: Operational"))
            assertTrue(!body.contains("ignore()"))
        } finally {
            running.set(false)
            server.close()
            t.join(2000)
        }
    }

    @Test
    fun `agentic runner executes multi-step ReAct loop and synthesizes verified result`() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        val turnCounter = AtomicInteger(0)
        var secondTurnBody = ""

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        var contentLen = 0
                        while (true) {
                            val line = readHttpHeaderLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLen = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        val reqBody = if (contentLen > 0) {
                            String(readExactBytes(input, contentLen), Charsets.UTF_8)
                        } else ""

                        val turn = turnCounter.incrementAndGet()
                        val replyText = if (turn == 1) {
                            "<thought>Compute 120 * 4 + sqrt(144) accurately.</thought><tool_call>{\"tool\":\"calculate\",\"args\":{\"expression\":\"(120 * 4) + sqrt(144)\"}}</tool_call>"
                        } else {
                            secondTurnBody = reqBody
                            "نتیجه دقیق محاسبه برابر با ۴۹۲ است."
                        }
                        val sse = "data: ${JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("delta", JSONObject().put("content", replyText))))}\n\ndata: [DONE]\n\n"
                        val sseBytes = sse.toByteArray(Charsets.UTF_8)
                        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${sseBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(sseBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val runner = AgenticRunner(UniversalAiClient(), AgentToolExecutor(app.repository))
            val conn = ConnectionConfig(
                name = "MockAgentGW",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                authMethod = AuthMethod.NONE,
                defaultModelId = "agent-model"
            )
            val result = runner.run(
                connection = conn,
                plainApiKey = "",
                modelId = "agent-model",
                modelConfig = null,
                history = listOf(ChatMessage(conversationId = "c1", role = MessageRole.USER, content = "Calculate (120*4)+sqrt(144)")),
                baseSystemPrompt = "",
                agentConfig = AgentConfig(enabled = true, maxSteps = 4),
                language = AppLanguage.PERSIAN,
                conversationId = "c1",
                onConnectionAdapted = {},
                onProgress = { _, _, _ -> }
            )
            assertTrue("Expected success but got: ${result.exceptionOrNull()}", result.isSuccess)
            val agentResult = result.getOrThrow()
            assertEquals("نتیجه دقیق محاسبه برابر با ۴۹۲ است.", agentResult.finalText)
            val messagesArr = org.json.JSONObject(secondTurnBody).getJSONArray("messages")
            val combinedContents = (0 until messagesArr.length()).joinToString("\n") {
                messagesArr.getJSONObject(it).optString("content")
            }
            assertTrue(
                "Expected tool_result tag in: $combinedContents",
                combinedContents.contains("<tool_result tool=\"calculate\">")
            )
            assertTrue(combinedContents.contains("492"))
            assertTrue(agentResult.steps.any { it.kind == AgentStepKind.TOOL_CALL && it.toolName == "calculate" && it.status == AgentStepStatus.DONE })
            assertTrue(agentResult.steps.any { it.kind == AgentStepKind.FINAL && it.status == AgentStepStatus.DONE })
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `app alias resolver matches Persian and English app names and settings actions`() {
        val installed = listOf(
            InstalledAppInfo("Telegram", "org.telegram.messenger"),
            InstalledAppInfo("WhatsApp", "com.whatsapp"),
            InstalledAppInfo("Chrome", "com.android.chrome"),
            InstalledAppInfo("Settings", "com.android.settings")
        )
        assertEquals("org.telegram.messenger", AppAliasResolver.findBestAppMatch("تلگرام", installed)?.packageName)
        assertEquals("com.whatsapp", AppAliasResolver.findBestAppMatch("واتس‌اپ", installed)?.packageName)
        assertEquals("com.android.chrome", AppAliasResolver.findBestAppMatch("کروم", installed)?.packageName)
        assertEquals(Settings.ACTION_WIFI_SETTINGS, AppAliasResolver.resolveSettingsAction("تنظیمات وای‌فای"))
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, AppAliasResolver.resolveSettingsAction("بلوتوث"))
    }

    @Test
    fun `tool executor executes phone automation tools and respects toggle`() = runBlocking {
        val fakeBridge = FakeDeviceAutomationBridge()
        val executor = AgentToolExecutor(app.repository, automationBridge = fakeBridge)
        val allTools = AgentToolType.entries.toSet()

        val appsRes = executor.execute(ParsedToolCall("phone_list_apps", JSONObject("""{"query":"تلگرام"}""")), allTools)
        assertTrue(appsRes.isSuccess)
        assertTrue(appsRes.getOrThrow().contains("org.telegram.messenger"))

        val openRes = executor.execute(ParsedToolCall("phone_open_app", JSONObject("""{"app":"تلگرام"}""")), allTools)
        assertTrue(openRes.isSuccess)
        assertTrue(openRes.getOrThrow().contains("[Screen State]"))

        val tapRes = executor.execute(ParsedToolCall("phone_tap", JSONObject("""{"node_index":0}""")), allTools)
        assertTrue(tapRes.isSuccess)

        val typeRes = executor.execute(ParsedToolCall("phone_type_text", JSONObject("""{"text":"سلام","node_index":1}""")), allTools)
        assertTrue(typeRes.isSuccess)

        val scrollRes = executor.execute(ParsedToolCall("phone_scroll", JSONObject("""{"direction":"down"}""")), allTools)
        assertTrue(scrollRes.isSuccess)

        val globalRes = executor.execute(ParsedToolCall("phone_global_action", JSONObject("""{"action":"back"}""")), allTools)
        assertTrue(globalRes.isSuccess)

        val disabledRes = executor.execute(
            ParsedToolCall("phone_open_app", JSONObject("""{"app":"Telegram"}""")),
            enabledTools = setOf(AgentToolType.WEB_SEARCH)
        )
        assertTrue(disabledRes.isFailure)
    }

    @Test
    fun `agentic runner executes multi-step Telegram messaging automation workflow`() = runBlocking {
        val fakeBridge = FakeDeviceAutomationBridge()
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        val turnCounter = AtomicInteger(0)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        var contentLen = 0
                        while (true) {
                            val line = readHttpHeaderLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLen = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLen > 0) readExactBytes(input, contentLen)

                        val turn = turnCounter.incrementAndGet()
                        val replyText = when (turn) {
                            1 -> "<thought>Open Telegram first.</thought><tool_call>{\"tool\":\"phone_open_app\",\"args\":{\"app\":\"تلگرام\"}}</tool_call>"
                            2 -> "<thought>Tap Search button.</thought><tool_call>{\"tool\":\"phone_tap\",\"args\":{\"node_index\":0}}</tool_call>"
                            3 -> "<thought>Search for Ali.</thought><tool_call>{\"tool\":\"phone_type_text\",\"args\":{\"text\":\"Ali\",\"node_index\":1,\"submit\":true}}</tool_call>"
                            4 -> "<thought>Open Ali chat.</thought><tool_call>{\"tool\":\"phone_tap\",\"args\":{\"node_index\":2}}</tool_call>"
                            5 -> "<thought>Type hello and tap Send.</thought><tool_call>{\"tool\":\"phone_type_text\",\"args\":{\"text\":\"سلام علی\",\"node_index\":3}}</tool_call><tool_call>{\"tool\":\"phone_tap\",\"args\":{\"node_index\":4}}</tool_call>"
                            else -> "پیام «سلام علی» در تلگرام برای علی ارسال شد."
                        }
                        val sse = "data: ${JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("delta", JSONObject().put("content", replyText))))}\n\ndata: [DONE]\n\n"
                        val sseBytes = sse.toByteArray(Charsets.UTF_8)
                        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${sseBytes.size}\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(header.toByteArray())
                        socket.getOutputStream().write(sseBytes)
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            val executor = AgentToolExecutor(app.repository, automationBridge = fakeBridge)
            val runner = AgenticRunner(UniversalAiClient(), executor)
            val conn = ConnectionConfig(
                name = "MockAutoGW",
                baseUrl = "http://127.0.0.1:$port",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                authMethod = AuthMethod.NONE,
                defaultModelId = "agent-auto"
            )
            val result = runner.run(
                connection = conn,
                plainApiKey = "",
                modelId = "agent-auto",
                modelConfig = null,
                history = listOf(ChatMessage(conversationId = "c2", role = MessageRole.USER, content = "برو تلگرام به علی سلام بده")),
                baseSystemPrompt = "",
                agentConfig = AgentConfig(enabled = true, maxSteps = 10),
                language = AppLanguage.PERSIAN,
                conversationId = "c2",
                onConnectionAdapted = {},
                onProgress = { _, _, _ -> }
            )
            assertTrue("Expected success but got: ${result.exceptionOrNull()}", result.isSuccess)
            val agentResult = result.getOrThrow()
            assertEquals("پیام «سلام علی» در تلگرام برای علی ارسال شد.", agentResult.finalText)
            assertTrue(fakeBridge.recordedOps.contains("open:تلگرام"))
            assertTrue(fakeBridge.recordedOps.contains("type:Ali@1"))
            assertTrue(fakeBridge.recordedOps.contains("type:سلام علی@3"))
            assertTrue(fakeBridge.recordedOps.contains("tap:4"))
            assertEquals(6, turnCounter.get())
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    private class FakeDeviceAutomationBridge : DeviceAutomationBridge {
        private val _enabled = kotlinx.coroutines.flow.MutableStateFlow(true)
        override val isServiceEnabled = _enabled
        val recordedOps = mutableListOf<String>()

        private val sampleApps = listOf(
            InstalledAppInfo("Telegram", "org.telegram.messenger"),
            InstalledAppInfo("Settings", "com.android.settings")
        )

        override fun refreshServiceStatus() {}

        override fun listInstalledApps(query: String?): List<InstalledAppInfo> {
            return if (query.isNullOrBlank()) sampleApps
            else listOfNotNull(AppAliasResolver.findBestAppMatch(query, sampleApps))
        }

        override suspend fun openApp(appNameOrPackage: String?, uri: String?): Result<String> {
            recordedOps.add("open:${appNameOrPackage ?: uri}")
            return Result.success("Launched Telegram.\n\n[Screen State]\n[0] ImageButton | desc=\"Search\" | clickable\n[1] EditText | hint=\"Search\" | editable")
        }

        override suspend fun getScreenState(): Result<String> {
            recordedOps.add("screen")
            return Result.success("[Screen State]\n[0] ImageButton | desc=\"Search\" | clickable")
        }

        override suspend fun tapElement(nodeIndex: Int?, text: String?, viewId: String?, x: Int?, y: Int?): Result<String> {
            recordedOps.add("tap:${nodeIndex ?: text ?: viewId ?: "$x,$y"}")
            return Result.success("Tapped element.\n\n[Screen State]\n[3] EditText | hint=\"Message\" | editable\n[4] ImageView | desc=\"Send\" | clickable")
        }

        override suspend fun typeText(text: String, nodeIndex: Int?, targetHint: String?, submit: Boolean): Result<String> {
            recordedOps.add("type:$text@${nodeIndex ?: targetHint}")
            return Result.success("Entered text.\n\n[Screen State]\n[2] ViewGroup | text=\"Ali\" | clickable\n[3] EditText | text=\"$text\" | editable\n[4] ImageView | desc=\"Send\" | clickable")
        }

        override suspend fun scrollScreen(direction: String): Result<String> {
            recordedOps.add("scroll:$direction")
            return Result.success("Scrolled $direction.")
        }

        override suspend fun performGlobalAction(action: String): Result<String> {
            recordedOps.add("global:$action")
            return Result.success("Performed $action.")
        }

        override suspend fun waitMs(durationMs: Long): Result<String> {
            recordedOps.add("wait:$durationMs")
            return Result.success("Waited ${durationMs}ms.")
        }
    }

    private fun readHttpHeaderLine(input: java.io.InputStream): String? {
        val baos = java.io.ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(Charsets.UTF_8)
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString(Charsets.UTF_8)
    }

    private fun readExactBytes(input: java.io.InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val r = input.read(buf, read, len - read)
            if (r < 0) break
            read += r
        }
        return if (read == len) buf else buf.copyOf(read)
    }
}
