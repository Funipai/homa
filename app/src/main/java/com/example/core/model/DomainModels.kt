package com.example.core.model

import java.util.UUID

enum class ApiProtocol(val id: String, val defaultChatPath: String, val defaultModelsPath: String) {
    OPENAI_CHAT_COMPLETIONS(
        id = "openai_chat_completions",
        defaultChatPath = "/v1/chat/completions",
        defaultModelsPath = "/v1/models"
    ),
    OPENAI_RESPONSES(
        id = "openai_responses",
        defaultChatPath = "/v1/responses",
        defaultModelsPath = "/v1/models"
    ),
    ANTHROPIC_MESSAGES(
        id = "anthropic_messages",
        defaultChatPath = "/v1/messages",
        defaultModelsPath = "/v1/models"
    ),
    GOOGLE_GEMINI(
        id = "google_gemini",
        defaultChatPath = "/v1beta/models/{model}:generateContent",
        defaultModelsPath = "/v1beta/models"
    );

    companion object {
        fun fromId(id: String?): ApiProtocol =
            entries.firstOrNull { it.id == id } ?: OPENAI_CHAT_COMPLETIONS
    }
}

enum class AuthMethod(val id: String) {
    BEARER_TOKEN("bearer"),
    X_API_KEY("x_api_key"),
    CUSTOM_HEADER("custom_header"),
    QUERY_PARAM("query_param"),
    NONE("none");

    companion object {
        fun fromId(id: String?): AuthMethod =
            entries.firstOrNull { it.id == id } ?: BEARER_TOKEN
    }
}

enum class CapabilityState(val id: String) {
    SUPPORTED("supported"),
    UNSUPPORTED("unsupported"),
    UNKNOWN("unknown");

    companion object {
        fun fromId(id: String?): CapabilityState =
            entries.firstOrNull { it.id == id } ?: UNKNOWN
    }
}

enum class ConnectionTestStatus(val id: String) {
    UNTESTED("untested"),
    SUCCESS("success"),
    AUTH_ERROR("auth_error"),
    MODEL_ERROR("model_error"),
    RATE_LIMITED("rate_limited"),
    NETWORK_ERROR("network_error"),
    CONFIG_ERROR("config_error"),
    HTTP_ERROR("http_error");

    companion object {
        fun fromId(id: String?): ConnectionTestStatus =
            entries.firstOrNull { it.id == id } ?: UNTESTED
    }
}

data class CustomHeader(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val value: String,
    val enabled: Boolean = true
)

data class ConnectionConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val providerLabel: String = "",
    val baseUrl: String,
    val encryptedApiKey: String = "",
    val protocol: ApiProtocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
    val authMethod: AuthMethod = AuthMethod.BEARER_TOKEN,
    val authHeaderName: String = "Authorization",
    val authQueryParamName: String = "key",
    val defaultModelId: String = "",
    val defaultModelDisplayName: String = "",
    val customEndpointPath: String = "",
    val customModelsEndpointPath: String = "",
    val apiVersion: String = "",
    val customHeaders: List<CustomHeader> = emptyList(),
    val customParametersJson: String = "{}",
    val description: String = "",
    val enabled: Boolean = true,
    val lastTestStatus: ConnectionTestStatus = ConnectionTestStatus.UNTESTED,
    val lastTestHttpCode: Int? = null,
    val lastTestLatencyMs: Long? = null,
    val lastTestMessage: String = "",
    val lastTestedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ModelConfig(
    val id: String = UUID.randomUUID().toString(),
    val connectionId: String,
    val modelId: String,
    val displayName: String,
    val description: String = "",
    val contextWindow: Int? = null,
    val maxOutputTokens: Int? = null,
    val vision: CapabilityState = CapabilityState.UNKNOWN,
    val fileInput: CapabilityState = CapabilityState.UNKNOWN,
    val streaming: CapabilityState = CapabilityState.UNKNOWN,
    val toolCalling: CapabilityState = CapabilityState.UNKNOWN,
    val reasoning: CapabilityState = CapabilityState.UNKNOWN,
    val audio: CapabilityState = CapabilityState.UNKNOWN,
    val temperatureSupport: CapabilityState = CapabilityState.UNKNOWN,
    val additionalParamsJson: String = "{}",
    val isFavorite: Boolean = false,
    val isDefault: Boolean = false,
    val isManuallyAdded: Boolean = true,
    val lastUsedAt: Long? = null
)

data class Folder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorTag: String = "teal",
    val createdAt: Long = System.currentTimeMillis()
)

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val folderId: String? = null,
    val connectionId: String? = null,
    val modelId: String? = null,
    val systemPrompt: String = "",
    val responseStyle: String = "",
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class AttachmentKind(val id: String) {
    IMAGE("image"),
    AUDIO("audio"),
    DOCUMENT("document");

    companion object {
        fun fromId(id: String?): AttachmentKind =
            entries.firstOrNull { it.id == id } ?: DOCUMENT
    }
}

data class MessageAttachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind,
    val localFilePath: String? = null,
    val base64Data: String? = null,
    val extractedText: String? = null,
    val pageCount: Int? = null,
    val durationMs: Long? = null,
    val needsOcr: Boolean = false,
    val extractionError: String? = null,
    val truncated: Boolean = false
)

enum class MessageRole(val id: String) {
    USER("user"),
    ASSISTANT("assistant"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): MessageRole =
            entries.firstOrNull { it.id == id } ?: USER
    }
}

enum class MessageStatus(val id: String) {
    SENDING("sending"),
    STREAMING("streaming"),
    DONE("done"),
    INTERRUPTED("interrupted"),
    ERROR("error");

    companion object {
        fun fromId(id: String?): MessageStatus =
            entries.firstOrNull { it.id == id } ?: DONE
    }
}

enum class AgentStepKind(val id: String) {
    PLAN("plan"),
    TOOL_CALL("tool_call"),
    OBSERVATION("observation"),
    FINAL("final");

    companion object {
        fun fromId(id: String?): AgentStepKind =
            entries.firstOrNull { it.id == id } ?: PLAN
    }
}

enum class AgentStepStatus(val id: String) {
    RUNNING("running"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun fromId(id: String?): AgentStepStatus =
            entries.firstOrNull { it.id == id } ?: DONE
    }
}

data class AgentStep(
    val id: String = UUID.randomUUID().toString(),
    val stepNumber: Int,
    val kind: AgentStepKind,
    val title: String,
    val toolName: String? = null,
    val toolInput: String? = null,
    val output: String = "",
    val status: AgentStepStatus = AgentStepStatus.DONE,
    val durationMs: Long? = null
)

enum class AgentToolType(val id: String) {
    WEB_SEARCH("web_search"),
    FETCH_WEBPAGE("fetch_webpage"),
    CALCULATOR("calculate"),
    DATETIME("current_datetime"),
    CHAT_MEMORY("search_chat_memory"),
    DEVICE_AUTOMATION("device_automation");

    companion object {
        fun fromId(id: String?): AgentToolType? =
            entries.firstOrNull { it.id == id }
    }
}

data class AgentConfig(
    val enabled: Boolean = false,
    val maxSteps: Int = 8,
    val enabledTools: Set<AgentToolType> = AgentToolType.entries.toSet()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val parentMessageId: String? = null,
    val role: MessageRole,
    val content: String,
    val reasoningContent: String = "",
    val attachments: List<MessageAttachment> = emptyList(),
    val agentSteps: List<AgentStep> = emptyList(),
    val modelId: String? = null,
    val connectionName: String? = null,
    val status: MessageStatus = MessageStatus.DONE,
    val errorDetail: String? = null,
    val latencyMs: Long? = null,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)

enum class AppLanguage(val code: String) {
    PERSIAN("fa"),
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: PERSIAN
    }
}

enum class ThemeMode(val id: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class AccentPreset(val id: String, val primaryHex: Long, val secondaryHex: Long) {
    TEAL("teal", 0xFF2DD4BF, 0xFFF59E0B),
    AMBER("amber", 0xFFF59E0B, 0xFF2DD4BF),
    COBALT("cobalt", 0xFF3B82F6, 0xFF38BDF8),
    EMERALD("emerald", 0xFF10B981, 0xFF34D399),
    VIOLET("violet", 0xFF8B5CF6, 0xFFA78BFA),
    ROSE("rose", 0xFFF43F5E, 0xFFFB7185);

    companion object {
        fun fromId(id: String?): AccentPreset =
            entries.firstOrNull { it.id == id } ?: TEAL
    }
}

enum class FontScalePreset(val id: String, val multiplier: Float) {
    SMALL("small", 0.90f),
    MEDIUM("medium", 1.0f),
    LARGE("large", 1.15f);

    companion object {
        fun fromId(id: String?): FontScalePreset =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class UiDensity(val id: String) {
    COMFORTABLE("comfortable"),
    COMPACT("compact");

    companion object {
        fun fromId(id: String?): UiDensity =
            entries.firstOrNull { it.id == id } ?: COMFORTABLE
    }
}

data class PersonaPreset(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val prompt: String
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.PERSIAN,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.TEAL,
    val fontScale: FontScalePreset = FontScalePreset.MEDIUM,
    val density: UiDensity = UiDensity.COMFORTABLE,
    val globalSystemPrompt: String = "",
    val preferredResponseLanguage: String = "",
    val responseStyle: String = "balanced",
    val defaultConnectionId: String? = null,
    val defaultModelId: String? = null,
    val openLastConversationOnStartup: Boolean = true,
    val autoGenerateTitles: Boolean = true,
    val streamResponses: Boolean = true,
    val vaultPassphraseEnabled: Boolean = false
)
