package com.example.data.db

import com.example.core.model.AgentStep
import com.example.core.model.AgentStepKind
import com.example.core.model.AgentStepStatus
import com.example.core.model.ApiProtocol
import com.example.core.model.AttachmentKind
import com.example.core.model.AuthMethod
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.ConnectionTestStatus
import com.example.core.model.Conversation
import com.example.core.model.CustomHeader
import com.example.core.model.Folder
import com.example.core.model.MessageAttachment
import com.example.core.model.MessageRole
import com.example.core.model.MessageStatus
import com.example.core.model.ModelConfig
import org.json.JSONArray
import org.json.JSONObject

object DbMappers {

    fun headersToJson(headers: List<CustomHeader>): String {
        val arr = JSONArray()
        headers.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("name", h.name)
                    put("value", h.value)
                    put("enabled", h.enabled)
                }
            )
        }
        return arr.toString()
    }

    fun headersFromJson(json: String): List<CustomHeader> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        CustomHeader(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            name = obj.optString("name"),
                            value = obj.optString("value"),
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun attachmentsToJson(attachments: List<MessageAttachment>): String {
        val arr = JSONArray()
        attachments.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("mimeType", a.mimeType)
                    put("sizeBytes", a.sizeBytes)
                    put("kind", a.kind.id)
                    if (a.localFilePath != null) put("localFilePath", a.localFilePath)
                    if (a.base64Data != null) put("base64Data", a.base64Data)
                    if (a.extractedText != null) put("extractedText", a.extractedText)
                    if (a.pageCount != null) put("pageCount", a.pageCount)
                    if (a.durationMs != null) put("durationMs", a.durationMs)
                    put("needsOcr", a.needsOcr)
                    if (a.extractionError != null) put("extractionError", a.extractionError)
                    put("truncated", a.truncated)
                }
            )
        }
        return arr.toString()
    }

    fun attachmentsFromJson(json: String): List<MessageAttachment> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        MessageAttachment(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            name = obj.optString("name", "attachment"),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            kind = AttachmentKind.fromId(obj.optString("kind")),
                            localFilePath = obj.optString("localFilePath").takeIf { it.isNotEmpty() },
                            base64Data = obj.optString("base64Data").takeIf { it.isNotEmpty() },
                            extractedText = obj.optString("extractedText").takeIf { it.isNotEmpty() },
                            pageCount = if (obj.has("pageCount") && !obj.isNull("pageCount")) obj.optInt("pageCount") else null,
                            durationMs = if (obj.has("durationMs") && !obj.isNull("durationMs")) obj.optLong("durationMs") else null,
                            needsOcr = obj.optBoolean("needsOcr", false),
                            extractionError = obj.optString("extractionError").takeIf { it.isNotEmpty() },
                            truncated = obj.optBoolean("truncated", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun agentStepsToJson(steps: List<AgentStep>): String {
        if (steps.isEmpty()) return "[]"
        val arr = JSONArray()
        steps.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("stepNumber", s.stepNumber)
                    put("kind", s.kind.id)
                    put("title", s.title)
                    if (s.toolName != null) put("toolName", s.toolName)
                    if (s.toolInput != null) put("toolInput", s.toolInput)
                    put("output", s.output)
                    put("status", s.status.id)
                    if (s.durationMs != null) put("durationMs", s.durationMs)
                }
            )
        }
        return arr.toString()
    }

    fun agentStepsFromJson(json: String): List<AgentStep> {
        if (json.isBlank() || json == "[]") return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        AgentStep(
                            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            stepNumber = obj.optInt("stepNumber", i + 1),
                            kind = AgentStepKind.fromId(obj.optString("kind")),
                            title = obj.optString("title"),
                            toolName = obj.optString("toolName").takeIf { it.isNotEmpty() },
                            toolInput = obj.optString("toolInput").takeIf { it.isNotEmpty() },
                            output = obj.optString("output"),
                            status = AgentStepStatus.fromId(obj.optString("status")),
                            durationMs = if (obj.has("durationMs") && !obj.isNull("durationMs")) obj.optLong("durationMs") else null
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun ConnectionEntity.toDomain(): ConnectionConfig = ConnectionConfig(
        id = id,
        name = name,
        providerLabel = providerLabel,
        baseUrl = baseUrl,
        encryptedApiKey = encryptedApiKey,
        protocol = ApiProtocol.fromId(protocolId),
        authMethod = AuthMethod.fromId(authMethodId),
        authHeaderName = authHeaderName,
        authQueryParamName = authQueryParamName,
        defaultModelId = defaultModelId,
        defaultModelDisplayName = defaultModelDisplayName,
        customEndpointPath = customEndpointPath,
        customModelsEndpointPath = customModelsEndpointPath,
        apiVersion = apiVersion,
        customHeaders = headersFromJson(customHeadersJson),
        customParametersJson = customParametersJson,
        description = description,
        enabled = enabled,
        lastTestStatus = ConnectionTestStatus.fromId(lastTestStatusId),
        lastTestHttpCode = lastTestHttpCode,
        lastTestLatencyMs = lastTestLatencyMs,
        lastTestMessage = lastTestMessage,
        lastTestedAt = lastTestedAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun ConnectionConfig.toEntity(): ConnectionEntity = ConnectionEntity(
        id = id,
        name = name,
        providerLabel = providerLabel,
        baseUrl = baseUrl,
        encryptedApiKey = encryptedApiKey,
        protocolId = protocol.id,
        authMethodId = authMethod.id,
        authHeaderName = authHeaderName,
        authQueryParamName = authQueryParamName,
        defaultModelId = defaultModelId,
        defaultModelDisplayName = defaultModelDisplayName,
        customEndpointPath = customEndpointPath,
        customModelsEndpointPath = customModelsEndpointPath,
        apiVersion = apiVersion,
        customHeadersJson = headersToJson(customHeaders),
        customParametersJson = customParametersJson,
        description = description,
        enabled = enabled,
        lastTestStatusId = lastTestStatus.id,
        lastTestHttpCode = lastTestHttpCode,
        lastTestLatencyMs = lastTestLatencyMs,
        lastTestMessage = lastTestMessage,
        lastTestedAt = lastTestedAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun ModelEntity.toDomain(): ModelConfig = ModelConfig(
        id = id,
        connectionId = connectionId,
        modelId = modelId,
        displayName = displayName,
        description = description,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        vision = CapabilityState.fromId(visionId),
        fileInput = CapabilityState.fromId(fileInputId),
        streaming = CapabilityState.fromId(streamingId),
        toolCalling = CapabilityState.fromId(toolCallingId),
        reasoning = CapabilityState.fromId(reasoningId),
        audio = CapabilityState.fromId(audioId),
        temperatureSupport = CapabilityState.fromId(temperatureSupportId),
        additionalParamsJson = additionalParamsJson,
        isFavorite = isFavorite,
        isDefault = isDefault,
        isManuallyAdded = isManuallyAdded,
        lastUsedAt = lastUsedAt
    )

    fun ModelConfig.toEntity(): ModelEntity = ModelEntity(
        id = id,
        connectionId = connectionId,
        modelId = modelId,
        displayName = displayName,
        description = description,
        contextWindow = contextWindow,
        maxOutputTokens = maxOutputTokens,
        visionId = vision.id,
        fileInputId = fileInput.id,
        streamingId = streaming.id,
        toolCallingId = toolCalling.id,
        reasoningId = reasoning.id,
        audioId = audio.id,
        temperatureSupportId = temperatureSupport.id,
        additionalParamsJson = additionalParamsJson,
        isFavorite = isFavorite,
        isDefault = isDefault,
        isManuallyAdded = isManuallyAdded,
        lastUsedAt = lastUsedAt
    )

    fun FolderEntity.toDomain(): Folder = Folder(
        id = id,
        name = name,
        colorTag = colorTag,
        createdAt = createdAt
    )

    fun Folder.toEntity(): FolderEntity = FolderEntity(
        id = id,
        name = name,
        colorTag = colorTag,
        createdAt = createdAt
    )

    fun ConversationEntity.toDomain(): Conversation = Conversation(
        id = id,
        title = title,
        folderId = folderId,
        connectionId = connectionId,
        modelId = modelId,
        systemPrompt = systemPrompt,
        responseStyle = responseStyle,
        pinned = pinned,
        archived = archived,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun Conversation.toEntity(): ConversationEntity = ConversationEntity(
        id = id,
        title = title,
        folderId = folderId,
        connectionId = connectionId,
        modelId = modelId,
        systemPrompt = systemPrompt,
        responseStyle = responseStyle,
        pinned = pinned,
        archived = archived,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        parentMessageId = parentMessageId,
        role = MessageRole.fromId(roleId),
        content = content,
        reasoningContent = reasoningContent,
        attachments = attachmentsFromJson(attachmentsJson),
        agentSteps = agentStepsFromJson(agentStepsJson),
        modelId = modelId,
        connectionName = connectionName,
        status = MessageStatus.fromId(statusId),
        errorDetail = errorDetail,
        latencyMs = latencyMs,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        createdAt = createdAt
    )

    fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
        id = id,
        conversationId = conversationId,
        parentMessageId = parentMessageId,
        roleId = role.id,
        content = content,
        reasoningContent = reasoningContent,
        attachmentsJson = attachmentsToJson(attachments),
        agentStepsJson = agentStepsToJson(agentSteps),
        modelId = modelId,
        connectionName = connectionName,
        statusId = status.id,
        errorDetail = errorDetail,
        latencyMs = latencyMs,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        createdAt = createdAt
    )
}
