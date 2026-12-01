package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "connections")
data class ConnectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerLabel: String,
    val baseUrl: String,
    val encryptedApiKey: String,
    val protocolId: String,
    val authMethodId: String,
    val authHeaderName: String,
    val authQueryParamName: String,
    val defaultModelId: String,
    val defaultModelDisplayName: String,
    val customEndpointPath: String,
    val customModelsEndpointPath: String,
    val apiVersion: String,
    val customHeadersJson: String,
    val customParametersJson: String,
    val description: String,
    val enabled: Boolean,
    val lastTestStatusId: String,
    val lastTestHttpCode: Int?,
    val lastTestLatencyMs: Long?,
    val lastTestMessage: String,
    val lastTestedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "models",
    foreignKeys = [
        ForeignKey(
            entity = ConnectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["connectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("connectionId")]
)
data class ModelEntity(
    @PrimaryKey val id: String,
    val connectionId: String,
    val modelId: String,
    val displayName: String,
    val description: String,
    val contextWindow: Int?,
    val maxOutputTokens: Int?,
    val visionId: String,
    val fileInputId: String,
    val streamingId: String,
    val toolCallingId: String,
    val reasoningId: String,
    val audioId: String,
    val temperatureSupportId: String,
    val additionalParamsJson: String,
    val isFavorite: Boolean,
    val isDefault: Boolean,
    val isManuallyAdded: Boolean,
    val lastUsedAt: Long?
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorTag: String,
    val createdAt: Long
)

@Entity(
    tableName = "conversations",
    indices = [Index("folderId"), Index("updatedAt")]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val folderId: String?,
    val connectionId: String?,
    val modelId: String?,
    val systemPrompt: String,
    val responseStyle: String,
    val pinned: Boolean,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("createdAt")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val parentMessageId: String?,
    val roleId: String,
    val content: String,
    val reasoningContent: String,
    val attachmentsJson: String,
    val agentStepsJson: String = "[]",
    val modelId: String?,
    val connectionName: String?,
    val statusId: String,
    val errorDetail: String?,
    val latencyMs: Long?,
    val promptTokens: Int?,
    val completionTokens: Int?,
    val createdAt: Long
)
