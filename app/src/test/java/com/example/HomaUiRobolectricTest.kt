package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomaUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetAppState() {
        runBlocking {
            ApplicationProvider.getApplicationContext<HomaApplication>()
                .repository
                .clearAllAppData()
        }
    }

    @Test
    fun `startup shows Persian HOMA branding, allows creating connection, and switching to English`() {
        composeTestRule.waitForIdle()

        // Default language is Persian with HOMA branding
        composeTestRule.onNodeWithTag("empty_state_brand_title").performScrollTo().assertIsDisplayed().assertTextEquals("HOMA — هما")
        composeTestRule.onNodeWithTag("empty_state_slogan").performScrollTo().assertIsDisplayed().assertTextEquals("تمام هوش‌ها، یکجا.")

        // Navigate to Connections tab and create a custom connection
        composeTestRule.onNodeWithTag("nav_connections").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("My Custom Gateway")
        composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("https://api.example.com")
        composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().performTextInput("custom-llm-70b")
        composeTestRule.onNodeWithTag("save_connection_button").performClick()

        // Wait for Room IO insert + Flow emission
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("My Custom Gateway").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("add_connection_fab").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Custom Gateway").assertIsDisplayed()

        // Switch to Settings and toggle language to English LTR at runtime
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("lang_english_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Appearance").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Appearance").performScrollTo().assertIsDisplayed()

        // Navigate back to Chat and verify English slogan
        composeTestRule.onNodeWithTag("nav_chat").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("empty_state_slogan").performScrollTo().assertIsDisplayed().assertTextEquals("All AI models. One workspace.")
    }

    @Test
    fun `entering base url and api key automatically fetches and displays available models`() {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        var capturedAuthHeader = ""

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Authorization:", ignoreCase = true)) {
                                capturedAuthHeader = line.substringAfter(":").trim()
                            }
                        }
                        val body = """{"object":"list","data":[{"id":"gpt-6.1-sol","display_name":"GPT-6.1 Sol"},{"id":"claude-sonnet-4","display_name":"Claude Sonnet 4"}]}"""
                        val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                        socket.getOutputStream().write(resp.toByteArray())
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_connections").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("Auto Fetch Gateway")
            composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("http://127.0.0.1:$port")
            composeTestRule.onNodeWithTag("conn_api_key_input").performScrollTo().performTextInput("sk-local-test-token")

            // Debounced auto-fetch runs automatically and displays available models
            composeTestRule.waitUntil(timeoutMillis = 6_000) {
                composeTestRule.onAllNodes(hasTestTag("discovered_model_gpt-6.1-sol"))
                    .fetchSemanticsNodes().isNotEmpty()
            }

            composeTestRule.onNodeWithTag("discovered_model_gpt-6.1-sol").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("discovered_model_claude-sonnet-4").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().assertTextContains("gpt-6.1-sol")

            // Select second discovered model and save
            composeTestRule.onNodeWithTag("discovered_model_claude-sonnet-4").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().assertTextContains("claude-sonnet-4")
            composeTestRule.onNodeWithTag("save_connection_button").performClick()

            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("Auto Fetch Gateway").fetchSemanticsNodes().isNotEmpty()
            }

            // Discovered models should also be persisted into Models screen
            composeTestRule.onNodeWithTag("nav_models").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("models_list")).fetchSemanticsNodes().isNotEmpty() &&
                    composeTestRule.onAllNodes(hasTestTag("models_empty_card")).fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onNodeWithTag("models_list").performScrollToNode(hasTestTag("model_card_gpt-6.1-sol"))
            composeTestRule.onNodeWithText("GPT-6.1 Sol").assertIsDisplayed()
            assert(capturedAuthHeader == "Bearer sk-local-test-token")
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `chat messages remain visible after completion and previous conversations reopen from sidebar`() {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        var contentLength = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        val reqBody = if (contentLength > 0) {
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
                            path.endsWith("/models") -> Triple(
                                "HTTP/1.1 200 OK",
                                "application/json",
                                """{"data":[{"id":"gpt-6.1-sol","display_name":"GPT-6.1 Sol"}]}"""
                            )
                            path.endsWith("/chat/completions") -> Triple(
                                "HTTP/1.1 400 Bad Request",
                                "application/json",
                                """{"error":{"code":"chat_completions_disabled","message":"Use /v1/responses instead"}}"""
                            )
                            path.endsWith("/responses") && reqBody.contains("First question") -> Triple(
                                "HTTP/1.1 200 OK",
                                "text/event-stream",
                                "event: response.output_text.delta\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"First answer OK\"}\n\n" +
                                    "event: response.completed\ndata: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":5,\"output_tokens\":3}}}\n\n"
                            )
                            else -> Triple(
                                "HTTP/1.1 200 OK",
                                "text/event-stream",
                                "event: response.output_text.delta\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"Second answer OK\"}\n\n" +
                                    "event: response.completed\ndata: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":5,\"output_tokens\":3}}}\n\n"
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
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_connections").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("Persist Gateway")
            composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("http://127.0.0.1:$port")
            composeTestRule.onNodeWithTag("conn_api_key_input").performScrollTo().performTextInput("sk-local-test-token")

            composeTestRule.waitUntil(timeoutMillis = 6_000) {
                composeTestRule.onAllNodes(hasTestTag("discovered_model_gpt-6.1-sol"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("save_connection_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("Persist Gateway").fetchSemanticsNodes().isNotEmpty()
            }

            // Go to Chat and send first message
            composeTestRule.onNodeWithTag("nav_chat").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("chat_composer_input").performTextInput("First question")
            composeTestRule.onNodeWithTag("chat_send_button").performClick()

            // Wait until assistant finishes AND verify both user and assistant messages stay visible (no reset to empty state!)
            composeTestRule.waitUntil(timeoutMillis = 8_000) {
                composeTestRule.onAllNodesWithText("First answer OK").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("chat_stop_button")).fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(0)
            composeTestRule.onNode(
                androidx.compose.ui.test.hasText("First question") and
                    androidx.compose.ui.test.hasAnyAncestor(hasTestTag("chat_messages_list"))
            ).assertIsDisplayed()
            composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(1)
            composeTestRule.onNodeWithText("First answer OK").assertIsDisplayed()
            assert(composeTestRule.onAllNodes(hasTestTag("empty_state_brand_title")).fetchSemanticsNodes().isEmpty())

            // Verify discovered model survived ConnectionAdapted upsert on ConnectionEntity
            val repo = ApplicationProvider.getApplicationContext<HomaApplication>().repository
            val savedModels = runBlocking { repo.getAllModels() }
            assert(savedModels.any { it.modelId == "gpt-6.1-sol" })

            // Start a second conversation
            composeTestRule.onNodeWithTag("new_chat_top_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("chat_composer_input").performTextInput("Second question")
            composeTestRule.onNodeWithTag("chat_send_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 8_000) {
                composeTestRule.onAllNodesWithText("Second answer OK").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("chat_stop_button")).fetchSemanticsNodes().isEmpty()
            }

            // Open sidebar drawer and tap the first conversation
            val firstConv = runBlocking {
                repo.getAllConversations().first { it.title.contains("First question") }
            }
            composeTestRule.onNodeWithTag("open_sidebar_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("sidebar_conv_${firstConv.id}"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("sidebar_conv_${firstConv.id}").performClick()

            // Verify first conversation's messages reopen cleanly!
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("First answer OK").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(0)
            composeTestRule.onNode(
                androidx.compose.ui.test.hasText("First question") and
                    androidx.compose.ui.test.hasAnyAncestor(hasTestTag("chat_messages_list"))
            ).assertIsDisplayed()
            composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(1)
            composeTestRule.onNodeWithText("First answer OK").assertIsDisplayed()
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `testing draft connection and cancelling editor does not persist phantom connection`() {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        var len = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                len = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (len > 0) reader.read(CharArray(len), 0, len)
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val body = if (path.endsWith("/models")) {
                            """{"data":[{"id":"draft-model"}]}"""
                        } else {
                            """{"choices":[{"message":{"content":"OK"}}]}"""
                        }
                        val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                        socket.getOutputStream().write(resp.toByteArray())
                        socket.getOutputStream().flush()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_connections").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("Draft Only")
            composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("http://127.0.0.1:$port")
            composeTestRule.onNodeWithTag("conn_api_key_input").performScrollTo().performTextInput("sk-draft")
            composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().performTextInput("draft-model")

            composeTestRule.onNodeWithTag("editor_test_connection_button").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("SUCCESS", substring = true).fetchSemanticsNodes().isNotEmpty()
            }

            // Close without saving
            composeTestRule.activityRule.scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
            }
            composeTestRule.waitForIdle()

            // Verify zero connections persisted in repository
            val repo = ApplicationProvider.getApplicationContext<HomaApplication>().repository
            val conns = runBlocking { repo.getAllConnections() }
            assert(conns.isEmpty())
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `starting new chat while active chat streams isolates stop button per conversation`() {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        val allowFinish = AtomicBoolean(false)

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        var len = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                len = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (len > 0) reader.read(CharArray(len), 0, len)
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        if (path.endsWith("/models")) {
                            val body = """{"data":[{"id":"stream-model"}]}"""
                            val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                            socket.getOutputStream().write(resp.toByteArray())
                            socket.getOutputStream().flush()
                        } else {
                            val header = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n"
                            socket.getOutputStream().write(header.toByteArray())
                            socket.getOutputStream().write("data: {\"choices\":[{\"delta\":{\"content\":\"Streaming... \"}}]}\n\n".toByteArray())
                            socket.getOutputStream().flush()
                            val deadline = System.currentTimeMillis() + 6_000
                            while (!allowFinish.get() && running.get() && System.currentTimeMillis() < deadline) {
                                Thread.sleep(50)
                            }
                            socket.getOutputStream().write("data: {\"choices\":[{\"delta\":{\"content\":\"Done!\"}}]}\n\n".toByteArray())
                            socket.getOutputStream().write("data: [DONE]\n\n".toByteArray())
                            socket.getOutputStream().flush()
                        }
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_connections").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
            composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("StreamGW")
            composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("http://127.0.0.1:$port")
            composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().performTextInput("stream-model")
            composeTestRule.onNodeWithTag("save_connection_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("StreamGW").fetchSemanticsNodes().isNotEmpty()
            }

            composeTestRule.onNodeWithTag("nav_chat").performClick()
            composeTestRule.onNodeWithTag("chat_composer_input").performTextInput("Slow prompt")
            composeTestRule.onNodeWithTag("chat_send_button").performClick()

            // Stop button is visible on the actively streaming conversation
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("chat_stop_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Switch to New Chat: stop button must NOT block the new chat composer
            composeTestRule.onNodeWithTag("new_chat_top_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("chat_stop_button")).fetchSemanticsNodes().isEmpty() &&
                    composeTestRule.onAllNodes(hasTestTag("chat_send_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Let first stream finish and clean up
            allowFinish.set(true)
            val repo = ApplicationProvider.getApplicationContext<HomaApplication>().repository
            val deadlineMs = System.currentTimeMillis() + 6_000
            var finished = false
            while (System.currentTimeMillis() < deadlineMs) {
                composeTestRule.waitForIdle()
                val msgs = runBlocking {
                    val conv = repo.getAllConversations().firstOrNull()
                    if (conv != null) repo.getMessages(conv.id) else emptyList()
                }
                if (msgs.any { it.content.contains("Done!") }) {
                    finished = true
                    break
                }
                Thread.sleep(50)
            }
            if (!finished) {
                val dump = runBlocking {
                    val convs = repo.getAllConversations()
                    convs.map { c -> "${c.id}: " + repo.getMessages(c.id).map { "${it.role}:${it.status}:${it.content}:${it.errorDetail}" } }
                }
                throw AssertionError("Expected Done! message, got: $dump")
            }
        } finally {
            allowFinish.set(true)
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `math blocks, inline equations, voice player cards, and voice composer render cleanly`() {
        val app = ApplicationProvider.getApplicationContext<HomaApplication>()
        val repo = app.repository
        val convId = "math-voice-conv"
        val audioAttId = "voice-att-1"
        val assistantMsgId = "assistant-math-1"

        runBlocking {
            repo.upsertConversation(
                com.example.core.model.Conversation(
                    id = convId,
                    title = "ریاضی و ویس",
                    modelId = "gpt-5",
                    createdAt = 1000L,
                    updatedAt = 2000L
                )
            )
            repo.upsertMessage(
                com.example.core.model.ChatMessage(
                    id = "user-voice-1",
                    conversationId = convId,
                    role = com.example.core.model.MessageRole.USER,
                    content = "",
                    attachments = listOf(
                        com.example.core.model.MessageAttachment(
                            id = audioAttId,
                            name = "Voice 0:05",
                            mimeType = "audio/wav",
                            sizeBytes = 16044L,
                            kind = com.example.core.model.AttachmentKind.AUDIO,
                            extractedText = "معادله درجه دو را حل کن",
                            durationMs = 5000L
                        )
                    ),
                    createdAt = 1001L
                )
            )
            repo.upsertMessage(
                com.example.core.model.ChatMessage(
                    id = assistantMsgId,
                    conversationId = convId,
                    role = com.example.core.model.MessageRole.ASSISTANT,
                    content = """
                        ریشه‌های معادله با فرض \( \alpha + \beta \leq \gamma \) و قیمت $50 to $100 برابر است با:
                        \[
                        x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}
                        \]
                    """.trimIndent(),
                    modelId = "gpt-5",
                    createdAt = 1002L
                )
            )
        }

        // Open the seeded conversation via sidebar
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_sidebar_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("sidebar_conv_$convId")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("sidebar_conv_$convId").performClick()

        // Verify voice attachment player card, transcript, voice mic button, and TTS read-aloud button
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("chat_messages_list")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(0)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasTestTag("audio_attachment_$audioAttId")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("audio_attachment_$audioAttId").assertIsDisplayed()
        composeTestRule.onNodeWithText("معادله درجه دو را حل کن", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_record_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(1)
        composeTestRule.onNodeWithText("α + β ≤ γ", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("$50 to $100", substring = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("math_block_view").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tts_button_$assistantMsgId").performScrollTo().assertIsDisplayed()
        assert(composeTestRule.onAllNodesWithText("\\frac", substring = true).fetchSemanticsNodes().isEmpty())
        assert(composeTestRule.onAllNodesWithText("\\[", substring = true).fetchSemanticsNodes().isEmpty())
        assert(composeTestRule.onAllNodesWithText("\\(", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `agentic mode switcher, config dialog, and multi-step autonomous timeline work cleanly`() {
        val server = ServerSocket(0)
        val port = server.localPort
        val running = AtomicBoolean(true)
        var chatTurn = 0

        val serverThread = thread {
            while (running.get()) {
                try {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val requestLine = readHttpHeaderLineRobo(input) ?: return@use
                        var len = 0
                        while (true) {
                            val line = readHttpHeaderLineRobo(input) ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                len = line.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (len > 0) readExactBytesRobo(input, len)
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        if (path.endsWith("/models")) {
                            val body = """{"data":[{"id":"agent-pro"}]}"""
                            val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                            socket.getOutputStream().write(resp.toByteArray())
                            socket.getOutputStream().flush()
                        } else {
                            chatTurn++
                            val text = if (chatTurn == 1) {
                                "<thought>Need to verify 12*12.</thought><tool_call>{\"tool\":\"calculate\",\"args\":{\"expression\":\"12 * 12\"}}</tool_call>"
                            } else {
                                "پاسخ نهایی ایجنت: ۱۴۴"
                            }
                            val payload = org.json.JSONObject()
                                .put("choices", org.json.JSONArray().put(org.json.JSONObject().put("delta", org.json.JSONObject().put("content", text))))
                                .toString()
                            val sse = "data: $payload\n\ndata: [DONE]\n\n".toByteArray(Charsets.UTF_8)
                            val header = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${sse.size}\r\nConnection: close\r\n\r\n"
                            socket.getOutputStream().write(header.toByteArray())
                            socket.getOutputStream().write(sse)
                            socket.getOutputStream().flush()
                        }
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }

        try {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_connections").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("empty_add_connection_button")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("empty_add_connection_button").performClick()
            composeTestRule.onNodeWithTag("conn_name_input").performScrollTo().performTextInput("AgentGW")
            composeTestRule.onNodeWithTag("conn_base_url_input").performScrollTo().performTextInput("http://127.0.0.1:$port")
            composeTestRule.onNodeWithTag("conn_model_id_input").performScrollTo().performTextInput("agent-pro")
            composeTestRule.onNodeWithTag("save_connection_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodesWithText("AgentGW").fetchSemanticsNodes().isNotEmpty()
            }

            // Switch back to Chat and enable Agentic Mode
            composeTestRule.onNodeWithTag("nav_chat").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("mode_agentic_pill").performClick()

            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("agentic_workspace_hero")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("tool_chip_calculate").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("tool_chip_device_automation").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("hero_automation_status_strip").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("enable_automation_button").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("accessibility_disclosure_dialog")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("accessibility_disclosure_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("automation_disclosure_confirm").assertIsDisplayed()
            composeTestRule.onNodeWithTag("automation_disclosure_cancel").performClick()

            composeTestRule.onNodeWithTag("agentic_config_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("agentic_config_sheet")).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("بستن").performClick()

            // Send an Agentic query and verify tool timeline + final answer render
            composeTestRule.onNodeWithTag("chat_composer_input").performTextInput("۱۲ ضربدر ۱۲ چند می‌شود؟")
            composeTestRule.onNodeWithTag("chat_send_button").performClick()

            composeTestRule.waitUntil(timeoutMillis = 8_000) {
                composeTestRule.onAllNodesWithText("پاسخ نهایی ایجنت: ۱۴۴").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                composeTestRule.onAllNodes(hasTestTag("chat_stop_button")).fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onNodeWithTag("chat_messages_list").performScrollToIndex(1)
            composeTestRule.onNodeWithTag("agentic_timeline_card").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithText("پاسخ نهایی ایجنت: ۱۴۴").performScrollTo().assertIsDisplayed()
        } finally {
            running.set(false)
            server.close()
            serverThread.join(2000)
        }
    }

    private fun readHttpHeaderLineRobo(input: java.io.InputStream): String? {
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

    private fun readExactBytesRobo(input: java.io.InputStream, len: Int): ByteArray {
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
