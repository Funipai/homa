package com.example.core.export

import com.example.core.model.AgentStep
import com.example.core.model.ApiProtocol
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.AttachmentKind
import com.example.core.model.AuthMethod
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.Conversation
import com.example.core.model.CustomHeader
import com.example.core.model.Folder
import com.example.core.model.MessageAttachment
import com.example.core.model.MessageRole
import com.example.core.model.MessageStatus
import com.example.core.model.ModelConfig
import com.example.core.model.ThemeMode
import com.example.core.model.AccentPreset
import com.example.core.model.FontScalePreset
import com.example.core.model.UiDensity
import com.example.data.db.DbMappers
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object DataBackupManager {

    fun exportConversationMarkdown(conversation: Conversation, messages: List<ChatMessage>): String {
        val sb = StringBuilder()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        sb.append("# ").append(conversation.title).append("\n\n")
        if (conversation.systemPrompt.isNotBlank()) {
            sb.append("> System Prompt: ").append(conversation.systemPrompt).append("\n\n")
        }
        messages.forEach { msg ->
            val roleLabel = when (msg.role) {
                MessageRole.USER -> "User"
                MessageRole.ASSISTANT -> "Assistant (${msg.modelId ?: "AI"})"
                MessageRole.SYSTEM -> "System"
            }
            sb.append("## ").append(roleLabel)
                .append(" — ").append(sdf.format(Date(msg.createdAt))).append("\n\n")
            if (msg.attachments.isNotEmpty()) {
                sb.append("Attachments: ")
                sb.append(msg.attachments.joinToString(", ") { it.name }).append("\n\n")
            }
            if (msg.agentSteps.isNotEmpty()) {
                sb.append("<details><summary>Agentic Steps (${msg.agentSteps.size})</summary>\n\n")
                msg.agentSteps.forEach { step ->
                    sb.append("- **${step.title}**")
                    if (!step.toolInput.isNullOrBlank()) sb.append(" `${step.toolInput}`")
                    if (step.output.isNotBlank()) sb.append(": ${step.output.take(240)}")
                    sb.append("\n")
                }
                sb.append("\n</details>\n\n")
            }
            if (msg.reasoningContent.isNotBlank()) {
                sb.append("<details><summary>Reasoning</summary>\n\n")
                sb.append(msg.reasoningContent).append("\n\n</details>\n\n")
            }
            sb.append(msg.content).append("\n\n---\n\n")
        }
        return sb.toString().trim()
    }

    // Strictly excludes API keys!
    fun exportConversationsJson(
        folders: List<Folder>,
        conversations: List<Conversation>,
        messages: List<ChatMessage>
    ): String {
        val root = JSONObject()
        root.put("format", "homa_conversations_v1")
        root.put("exportedAt", System.currentTimeMillis())

        val foldersArr = JSONArray()
        folders.forEach { f ->
            foldersArr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("colorTag", f.colorTag)
                    .put("createdAt", f.createdAt)
            )
        }
        root.put("folders", foldersArr)

        val msgsByConv = messages.groupBy { it.conversationId }
        val convsArr = JSONArray()
        conversations.forEach { c ->
            val cObj = JSONObject()
                .put("id", c.id)
                .put("title", c.title)
                .put("folderId", c.folderId)
                .put("modelId", c.modelId)
                .put("systemPrompt", c.systemPrompt)
                .put("responseStyle", c.responseStyle)
                .put("pinned", c.pinned)
                .put("archived", c.archived)
                .put("createdAt", c.createdAt)
                .put("updatedAt", c.updatedAt)

            val mArr = JSONArray()
            msgsByConv[c.id].orEmpty().forEach { m ->
                val aArr = JSONArray()
                m.attachments.forEach { a ->
                    aArr.put(
                        JSONObject()
                            .put("id", a.id)
                            .put("name", a.name)
                            .put("mimeType", a.mimeType)
                            .put("sizeBytes", a.sizeBytes)
                            .put("kind", a.kind.id)
                            .put("extractedText", a.extractedText)
                            .put("pageCount", a.pageCount)
                    )
                }
                mArr.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("role", m.role.id)
                        .put("content", m.content)
                        .put("reasoningContent", m.reasoningContent)
                        .put("modelId", m.modelId)
                        .put("connectionName", m.connectionName)
                        .put("status", m.status.id)
                        .put("createdAt", m.createdAt)
                        .put("attachments", aArr)
                        .put("agentStepsJson", DbMappers.agentStepsToJson(m.agentSteps))
                )
            }
            cObj.put("messages", mArr)
            convsArr.put(cObj)
        }
        root.put("conversations", convsArr)
        return root.toString(2)
    }

    data class ImportedConversations(
        val folders: List<Folder>,
        val conversations: List<Conversation>,
        val messages: List<ChatMessage>
    )

    fun importConversationsJson(rawJson: String): ImportedConversations {
        val root = JSONObject(rawJson)
        val folders = mutableListOf<Folder>()
        val fArr = root.optJSONArray("folders")
        if (fArr != null) {
            for (i in 0 until fArr.length()) {
                val obj = fArr.optJSONObject(i) ?: continue
                folders.add(
                    Folder(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        name = obj.optString("name", "Imported"),
                        colorTag = obj.optString("colorTag", "teal"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val conversations = mutableListOf<Conversation>()
        val messages = mutableListOf<ChatMessage>()
        val cArr = root.optJSONArray("conversations") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val cObj = cArr.optJSONObject(i) ?: continue
            val convId = cObj.optString("id").ifBlank { UUID.randomUUID().toString() }
            conversations.add(
                Conversation(
                    id = convId,
                    title = cObj.optString("title", "Imported Chat"),
                    folderId = cObj.optString("folderId").takeIf { it.isNotEmpty() && it != "null" },
                    modelId = cObj.optString("modelId").takeIf { it.isNotEmpty() && it != "null" },
                    systemPrompt = cObj.optString("systemPrompt"),
                    responseStyle = cObj.optString("responseStyle"),
                    pinned = cObj.optBoolean("pinned", false),
                    archived = cObj.optBoolean("archived", false),
                    createdAt = cObj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = cObj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
            val mArr = cObj.optJSONArray("messages") ?: JSONArray()
            for (j in 0 until mArr.length()) {
                val mObj = mArr.optJSONObject(j) ?: continue
                val attList = mutableListOf<MessageAttachment>()
                val aArr = mObj.optJSONArray("attachments")
                if (aArr != null) {
                    for (k in 0 until aArr.length()) {
                        val aObj = aArr.optJSONObject(k) ?: continue
                        attList.add(
                            MessageAttachment(
                                id = aObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                name = aObj.optString("name", "file"),
                                mimeType = aObj.optString("mimeType", "text/plain"),
                                sizeBytes = aObj.optLong("sizeBytes", 0L),
                                kind = AttachmentKind.fromId(aObj.optString("kind")),
                                extractedText = aObj.optString("extractedText").takeIf { it.isNotEmpty() && it != "null" },
                                pageCount = if (aObj.has("pageCount") && !aObj.isNull("pageCount")) aObj.optInt("pageCount") else null
                            )
                        )
                    }
                }
                messages.add(
                    ChatMessage(
                        id = mObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        conversationId = convId,
                        role = MessageRole.fromId(mObj.optString("role")),
                        content = mObj.optString("content"),
                        reasoningContent = mObj.optString("reasoningContent"),
                        attachments = attList,
                        agentSteps = DbMappers.agentStepsFromJson(mObj.optString("agentStepsJson")),
                        modelId = mObj.optString("modelId").takeIf { it.isNotEmpty() && it != "null" },
                        connectionName = mObj.optString("connectionName").takeIf { it.isNotEmpty() && it != "null" },
                        status = MessageStatus.fromId(mObj.optString("status")),
                        createdAt = mObj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }
        return ImportedConversations(folders, conversations, messages)
    }

    // Strictly excludes API keys!
    fun exportSettingsAndConnectionsJson(
        settings: AppSettings,
        connections: List<ConnectionConfig>,
        models: List<ModelConfig>
    ): String {
        val root = JSONObject()
        root.put("format", "homa_settings_v1")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("apiKeysIncluded", false)

        root.put(
            "settings",
            JSONObject()
                .put("language", settings.language.code)
                .put("themeMode", settings.themeMode.id)
                .put("accentPreset", settings.accentPreset.id)
                .put("fontScale", settings.fontScale.id)
                .put("density", settings.density.id)
                .put("globalSystemPrompt", settings.globalSystemPrompt)
                .put("preferredResponseLanguage", settings.preferredResponseLanguage)
                .put("responseStyle", settings.responseStyle)
                .put("openLastConversationOnStartup", settings.openLastConversationOnStartup)
                .put("autoGenerateTitles", settings.autoGenerateTitles)
                .put("streamResponses", settings.streamResponses)
        )

        val cArr = JSONArray()
        connections.forEach { c ->
            val hArr = JSONArray()
            c.customHeaders.forEach { h ->
                // Redact any Authorization header value on export
                val isSensitiveHeader = h.name.equals("Authorization", ignoreCase = true) ||
                    h.name.contains("key", ignoreCase = true) ||
                    h.name.contains("token", ignoreCase = true)
                hArr.put(
                    JSONObject()
                        .put("name", h.name)
                        .put("value", if (isSensitiveHeader) "" else h.value)
                        .put("enabled", h.enabled)
                )
            }
            cArr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("providerLabel", c.providerLabel)
                    .put("baseUrl", c.baseUrl)
                    .put("protocol", c.protocol.id)
                    .put("authMethod", c.authMethod.id)
                    .put("authHeaderName", c.authHeaderName)
                    .put("authQueryParamName", c.authQueryParamName)
                    .put("defaultModelId", c.defaultModelId)
                    .put("defaultModelDisplayName", c.defaultModelDisplayName)
                    .put("customEndpointPath", c.customEndpointPath)
                    .put("customModelsEndpointPath", c.customModelsEndpointPath)
                    .put("apiVersion", c.apiVersion)
                    .put("customHeaders", hArr)
                    .put("customParametersJson", c.customParametersJson)
                    .put("description", c.description)
                    .put("enabled", c.enabled)
            )
        }
        root.put("connections", cArr)

        val mArr = JSONArray()
        models.forEach { m ->
            mArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("connectionId", m.connectionId)
                    .put("modelId", m.modelId)
                    .put("displayName", m.displayName)
                    .put("description", m.description)
                    .put("contextWindow", m.contextWindow)
                    .put("maxOutputTokens", m.maxOutputTokens)
                    .put("vision", m.vision.id)
                    .put("fileInput", m.fileInput.id)
                    .put("streaming", m.streaming.id)
                    .put("toolCalling", m.toolCalling.id)
                    .put("reasoning", m.reasoning.id)
                    .put("audio", m.audio.id)
                    .put("temperatureSupport", m.temperatureSupport.id)
                    .put("additionalParamsJson", m.additionalParamsJson)
                    .put("isFavorite", m.isFavorite)
                    .put("isDefault", m.isDefault)
                    .put("isManuallyAdded", m.isManuallyAdded)
            )
        }
        root.put("models", mArr)
        return root.toString(2)
    }

    data class ImportedSettingsBundle(
        val settings: AppSettings?,
        val connections: List<ConnectionConfig>,
        val models: List<ModelConfig>
    )

    fun importSettingsAndConnectionsJson(rawJson: String): ImportedSettingsBundle {
        val root = JSONObject(rawJson)
        val sObj = root.optJSONObject("settings")
        val settings = sObj?.let {
            AppSettings(
                language = AppLanguage.fromCode(it.optString("language")),
                themeMode = ThemeMode.fromId(it.optString("themeMode")),
                accentPreset = AccentPreset.fromId(it.optString("accentPreset")),
                fontScale = FontScalePreset.fromId(it.optString("fontScale")),
                density = UiDensity.fromId(it.optString("density")),
                globalSystemPrompt = it.optString("globalSystemPrompt"),
                preferredResponseLanguage = it.optString("preferredResponseLanguage"),
                responseStyle = it.optString("responseStyle", "balanced"),
                openLastConversationOnStartup = it.optBoolean("openLastConversationOnStartup", true),
                autoGenerateTitles = it.optBoolean("autoGenerateTitles", true),
                streamResponses = it.optBoolean("streamResponses", true)
            )
        }

        val connections = mutableListOf<ConnectionConfig>()
        val cArr = root.optJSONArray("connections") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val obj = cArr.optJSONObject(i) ?: continue
            val headers = mutableListOf<CustomHeader>()
            val hArr = obj.optJSONArray("customHeaders")
            if (hArr != null) {
                for (j in 0 until hArr.length()) {
                    val hObj = hArr.optJSONObject(j) ?: continue
                    headers.add(
                        CustomHeader(
                            name = hObj.optString("name"),
                            value = hObj.optString("value"),
                            enabled = hObj.optBoolean("enabled", true)
                        )
                    )
                }
            }
            connections.add(
                ConnectionConfig(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = obj.optString("name", "Imported Connection"),
                    providerLabel = obj.optString("providerLabel"),
                    baseUrl = obj.optString("baseUrl"),
                    encryptedApiKey = "",
                    protocol = ApiProtocol.fromId(obj.optString("protocol")),
                    authMethod = AuthMethod.fromId(obj.optString("authMethod")),
                    authHeaderName = obj.optString("authHeaderName", "Authorization"),
                    authQueryParamName = obj.optString("authQueryParamName", "key"),
                    defaultModelId = obj.optString("defaultModelId"),
                    defaultModelDisplayName = obj.optString("defaultModelDisplayName"),
                    customEndpointPath = obj.optString("customEndpointPath"),
                    customModelsEndpointPath = obj.optString("customModelsEndpointPath"),
                    apiVersion = obj.optString("apiVersion"),
                    customHeaders = headers,
                    customParametersJson = obj.optString("customParametersJson", "{}"),
                    description = obj.optString("description"),
                    enabled = obj.optBoolean("enabled", true)
                )
            )
        }

        val models = mutableListOf<ModelConfig>()
        val mArr = root.optJSONArray("models") ?: JSONArray()
        for (i in 0 until mArr.length()) {
            val obj = mArr.optJSONObject(i) ?: continue
            models.add(
                ModelConfig(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    connectionId = obj.optString("connectionId"),
                    modelId = obj.optString("modelId"),
                    displayName = obj.optString("displayName"),
                    description = obj.optString("description"),
                    contextWindow = if (obj.has("contextWindow") && !obj.isNull("contextWindow")) obj.optInt("contextWindow") else null,
                    maxOutputTokens = if (obj.has("maxOutputTokens") && !obj.isNull("maxOutputTokens")) obj.optInt("maxOutputTokens") else null,
                    vision = com.example.core.model.CapabilityState.fromId(obj.optString("vision")),
                    fileInput = com.example.core.model.CapabilityState.fromId(obj.optString("fileInput")),
                    streaming = com.example.core.model.CapabilityState.fromId(obj.optString("streaming")),
                    toolCalling = com.example.core.model.CapabilityState.fromId(obj.optString("toolCalling")),
                    reasoning = com.example.core.model.CapabilityState.fromId(obj.optString("reasoning")),
                    audio = com.example.core.model.CapabilityState.fromId(obj.optString("audio")),
                    temperatureSupport = com.example.core.model.CapabilityState.fromId(obj.optString("temperatureSupport")),
                    additionalParamsJson = obj.optString("additionalParamsJson", "{}"),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    isDefault = obj.optBoolean("isDefault", false),
                    isManuallyAdded = obj.optBoolean("isManuallyAdded", true)
                )
            )
        }

        return ImportedSettingsBundle(settings, connections, models)
    }
}
