package com.example.ui

import android.app.Application
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HomaApplication
import com.example.core.agent.AgentToolExecutor
import com.example.core.agent.AgenticRunner
import com.example.core.export.DataBackupManager
import com.example.core.files.DocumentProcessor
import com.example.core.files.ImageProcessor
import com.example.core.model.AgentConfig
import com.example.core.model.AgentToolType
import com.example.core.model.ApiProtocol
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.AttachmentKind
import com.example.core.model.CapabilityState
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.ConnectionTestStatus
import com.example.core.model.Conversation
import com.example.core.model.Folder
import com.example.core.model.MessageAttachment
import com.example.core.model.MessageRole
import com.example.core.model.MessageStatus
import com.example.core.model.ModelConfig
import com.example.core.model.PersonaPreset
import com.example.core.network.ConnectionTestResult
import com.example.core.network.EndpointResolver
import com.example.core.network.ModelDiscoveryResult
import com.example.core.network.RequestBuilder
import com.example.core.network.StreamEvent
import com.example.core.security.VaultState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ActiveThreadState(
    val conversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false
)

enum class MainSection {
    CHAT,
    CONNECTIONS,
    MODELS,
    SETTINGS
}

val StarterPersonas = listOf(
    PersonaPreset(
        id = "analyst",
        nameFa = "تحلیلگر دقیق",
        nameEn = "Precision Analyst",
        prompt = "Respond with structured, evidence-based analysis. Distinguish facts from assumptions and present key takeaways clearly."
    ),
    PersonaPreset(
        id = "engineer",
        nameFa = "مهندس نرم‌افزار ارشد",
        nameEn = "Senior Software Engineer",
        prompt = "Act as a senior software architect. Provide production-grade, clean, idiomatic code with edge-case awareness and concise rationale."
    ),
    PersonaPreset(
        id = "translator",
        nameFa = "مترجم حرفه‌ای فارسی/انگلیسی",
        nameEn = "Bilingual Translator (FA/EN)",
        prompt = "Translate naturally while preserving technical accuracy, tone, and cultural nuance between Persian and English."
    ),
    PersonaPreset(
        id = "concise",
        nameFa = "دستیار سریع و موجز",
        nameEn = "Concise Assistant",
        prompt = "Be direct and concise. Skip filler introductions and answer with high information density."
    )
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as HomaApplication
    private val repo = app.repository
    private val aiClient = app.aiClient
    private val tester = app.connectionTester
    private val discovery = app.modelDiscoveryService
    private val automationController = app.automationController
    private val agentToolExecutor = AgentToolExecutor(repo, automationBridge = automationController)
    private val agentRunner = AgenticRunner(aiClient, agentToolExecutor)

    val isAutomationServiceEnabled: StateFlow<Boolean> = automationController.isServiceEnabled

    fun refreshAutomationStatus() {
        automationController.refreshServiceStatus()
    }

    val settings: StateFlow<AppSettings> = repo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val vaultState: StateFlow<VaultState> = repo.vaultState

    val connections: StateFlow<List<ConnectionConfig>> = repo.connectionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val models: StateFlow<List<ModelConfig>> = repo.modelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folders: StateFlow<List<Folder>> = repo.foldersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allConversations: StateFlow<List<Conversation>> = repo.conversationsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val conversations: StateFlow<List<Conversation>> = _searchQuery
        .flatMapLatest { q ->
            if (q.isBlank()) repo.conversationsFlow else repo.searchConversations(q.trim())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentSection = MutableStateFlow(MainSection.CHAT)
    val currentSection: StateFlow<MainSection> = _currentSection.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeConversation: StateFlow<Conversation?> = combine(
        _activeConversationId,
        allConversations
    ) { activeId, all ->
        if (activeId == null) null else all.firstOrNull { it.id == activeId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeThreadState: StateFlow<ActiveThreadState> = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) {
                flow { emit(ActiveThreadState(conversationId = null, messages = emptyList(), isLoading = false)) }
            } else {
                flow {
                    emit(ActiveThreadState(conversationId = id, messages = emptyList(), isLoading = true))
                    repo.observeMessages(id).collect { msgs ->
                        emit(ActiveThreadState(conversationId = id, messages = msgs, isLoading = false))
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ActiveThreadState())

    val activeMessages: StateFlow<List<ChatMessage>> = activeThreadState
        .map { it.messages }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selectedConnectionId = MutableStateFlow<String?>(null)
    val selectedConnectionId: StateFlow<String?> = _selectedConnectionId.asStateFlow()

    private val _selectedModelId = MutableStateFlow<String?>(null)
    val selectedModelId: StateFlow<String?> = _selectedModelId.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<MessageAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<MessageAttachment>> = _pendingAttachments.asStateFlow()

    private val _isProcessingAttachment = MutableStateFlow(false)
    val isProcessingAttachment: StateFlow<Boolean> = _isProcessingAttachment.asStateFlow()

    private val _agentConfig = MutableStateFlow(AgentConfig())
    val agentConfig: StateFlow<AgentConfig> = _agentConfig.asStateFlow()

    fun setAgenticEnabled(enabled: Boolean) {
        _agentConfig.value = _agentConfig.value.copy(enabled = enabled)
    }

    fun toggleAgentTool(tool: AgentToolType) {
        val current = _agentConfig.value.enabledTools
        val updated = if (tool in current) current - tool else current + tool
        _agentConfig.value = _agentConfig.value.copy(enabledTools = updated)
    }

    fun setAgentMaxSteps(steps: Int) {
        _agentConfig.value = _agentConfig.value.copy(maxSteps = steps.coerceIn(1, 20))
    }

    private val _generatingConversationIds = MutableStateFlow<Set<String>>(emptySet())
    val generatingConversationIds: StateFlow<Set<String>> = _generatingConversationIds.asStateFlow()

    val isGenerating: StateFlow<Boolean> = _generatingConversationIds
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _testingConnectionId = MutableStateFlow<String?>(null)
    val testingConnectionId: StateFlow<String?> = _testingConnectionId.asStateFlow()

    private val _lastConnectionTestResult = MutableStateFlow<Pair<String, ConnectionTestResult>?>(null)
    val lastConnectionTestResult: StateFlow<Pair<String, ConnectionTestResult>?> = _lastConnectionTestResult.asStateFlow()

    private val _discoveringConnectionId = MutableStateFlow<String?>(null)
    val discoveringConnectionId: StateFlow<String?> = _discoveringConnectionId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private data class GenerationHandle(
        val job: Job,
        val assistantMessageId: String
    )

    private val activeGenerations = mutableMapOf<String, GenerationHandle>()

    init {
        viewModelScope.launch {
            val s = repo.settingsFlow.first()
            repo.syncVaultOnStartup(s.vaultPassphraseEnabled)

            val allConns = repo.getAllConnections()
            val allModels = repo.getAllModels()
            val defaultConn = s.defaultConnectionId?.let { id -> allConns.firstOrNull { it.id == id && it.enabled } }
                ?: allConns.firstOrNull { it.enabled }
            _selectedConnectionId.value = defaultConn?.id
            val defaultModel = s.defaultModelId?.takeIf { it.isNotBlank() }
                ?: allModels.firstOrNull { it.isDefault && it.connectionId == defaultConn?.id }?.modelId
                ?: allModels.firstOrNull { it.isDefault }?.modelId
                ?: defaultConn?.defaultModelId?.takeIf { it.isNotBlank() }
            _selectedModelId.value = defaultModel

            if (s.openLastConversationOnStartup) {
                val convs = repo.getAllConversations().filter { !it.archived }
                val latest = convs.maxByOrNull { it.updatedAt }
                if (latest != null) {
                    selectConversation(latest)
                }
            }
        }

        // Keep selected connection/model valid if connections or models change
        viewModelScope.launch {
            combine(connections, models) { conns, mods -> conns to mods }.collect { (conns, mods) ->
                val curConnId = _selectedConnectionId.value
                val curConn = curConnId?.let { id -> conns.firstOrNull { it.id == id } }
                if (curConn == null || !curConn.enabled) {
                    val fallback = conns.firstOrNull { it.enabled } ?: conns.firstOrNull()
                    _selectedConnectionId.value = fallback?.id
                    val fallbackModels = mods.filter { it.connectionId == fallback?.id }
                    val curModelId = _selectedModelId.value
                    val stillValidOnFallback = fallback != null && !curModelId.isNullOrBlank() &&
                        (fallback.defaultModelId == curModelId || fallbackModels.any { it.modelId == curModelId })
                    if (!stillValidOnFallback) {
                        _selectedModelId.value = fallbackModels.firstOrNull { it.isDefault }?.modelId
                            ?: fallback?.defaultModelId?.takeIf { it.isNotBlank() }
                            ?: fallbackModels.firstOrNull()?.modelId
                    }
                } else if (_selectedModelId.value.isNullOrBlank()) {
                    val connModels = mods.filter { it.connectionId == curConn.id }
                    _selectedModelId.value = connModels.firstOrNull { it.isDefault }?.modelId
                        ?: curConn.defaultModelId.takeIf { it.isNotBlank() }
                        ?: connModels.firstOrNull()?.modelId
                }
            }
        }
    }

    fun navigateTo(section: MainSection) {
        _currentSection.value = section
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectConnectionAndModel(connectionId: String, modelId: String) {
        _selectedConnectionId.value = connectionId
        _selectedModelId.value = modelId
        viewModelScope.launch {
            val convId = _activeConversationId.value
            if (convId != null) {
                val existing = allConversations.value.firstOrNull { it.id == convId }
                    ?: repo.getConversationById(convId)
                if (existing != null) {
                    repo.upsertConversation(
                        existing.copy(
                            connectionId = connectionId,
                            modelId = modelId,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun startNewChat() {
        _activeConversationId.value = null
        _pendingAttachments.value = emptyList()
        _currentSection.value = MainSection.CHAT
    }

    fun selectConversation(conversation: Conversation) {
        _activeConversationId.value = conversation.id
        val conns = connections.value
        val targetConnId = conversation.connectionId
        val resolvedConn = targetConnId?.let { id ->
            conns.firstOrNull { it.id == id && it.enabled }
        } ?: conns.firstOrNull { it.enabled }
            ?: targetConnId?.let { id -> conns.firstOrNull { it.id == id } }
        if (resolvedConn != null) {
            _selectedConnectionId.value = resolvedConn.id
            if (resolvedConn.id == targetConnId && !conversation.modelId.isNullOrBlank()) {
                _selectedModelId.value = conversation.modelId
            } else if (_selectedModelId.value.isNullOrBlank()) {
                _selectedModelId.value = resolvedConn.defaultModelId.takeIf { it.isNotBlank() }
            }
        } else if (!conversation.modelId.isNullOrBlank()) {
            _selectedModelId.value = conversation.modelId
        }
        _currentSection.value = MainSection.CHAT
    }

    fun renameConversation(conversation: Conversation, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repo.upsertConversation(conversation.copy(title = trimmed, updatedAt = System.currentTimeMillis()))
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        viewModelScope.launch {
            repo.upsertConversation(conversation.copy(pinned = !conversation.pinned))
        }
    }

    fun toggleArchiveConversation(conversation: Conversation) {
        viewModelScope.launch {
            val nextArchived = !conversation.archived
            repo.upsertConversation(conversation.copy(archived = nextArchived))
            if (nextArchived && _activeConversationId.value == conversation.id) {
                _activeConversationId.value = null
            }
        }
    }

    fun moveConversationToFolder(conversation: Conversation, folderId: String?) {
        viewModelScope.launch {
            repo.upsertConversation(conversation.copy(folderId = folderId, updatedAt = System.currentTimeMillis()))
        }
    }

    fun updateConversationSystemPrompt(conversationId: String, prompt: String) {
        viewModelScope.launch {
            val conv = allConversations.value.firstOrNull { it.id == conversationId }
                ?: repo.getConversationById(conversationId)
                ?: return@launch
            repo.upsertConversation(conv.copy(systemPrompt = prompt, updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            cancelGenerationAndJoin(conversationId, markInterrupted = false)
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
            repo.deleteConversation(conversationId)
            cleanupOrphanAttachmentFiles()
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repo.deleteMessage(messageId)
            cleanupOrphanAttachmentFiles()
        }
    }

    fun branchConversationAt(message: ChatMessage) {
        viewModelScope.launch {
            val sourceConv = allConversations.value.firstOrNull { it.id == message.conversationId }
                ?: repo.getConversationById(message.conversationId)
                ?: return@launch
            val allMsgs = repo.getMessages(sourceConv.id)
            val cutMsgs = allMsgs.filter { it.createdAt <= message.createdAt }
            val newConvId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val branched = sourceConv.copy(
                id = newConvId,
                title = "${sourceConv.title} ⎇",
                pinned = false,
                archived = false,
                createdAt = now,
                updatedAt = now
            )
            repo.upsertConversation(branched)
            cutMsgs.forEachIndexed { index, m ->
                repo.upsertMessage(
                    m.copy(
                        id = UUID.randomUUID().toString(),
                        conversationId = newConvId,
                        createdAt = now + index
                    )
                )
            }
            selectConversation(branched)
        }
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repo.upsertFolder(Folder(name = trimmed))
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            repo.deleteFolder(folderId)
        }
    }

    // Attachments
    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isProcessingAttachment.value = true
            try {
                val processed = uris.map { uri -> ImageProcessor.processImageUri(app, uri) }
                _pendingAttachments.value = _pendingAttachments.value + processed
            } finally {
                _isProcessingAttachment.value = false
            }
        }
    }

    fun addDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isProcessingAttachment.value = true
            try {
                val processed = uris.map { uri ->
                    val mime = app.contentResolver.getType(uri).orEmpty()
                    if (mime.startsWith("image/")) {
                        ImageProcessor.processImageUri(app, uri)
                    } else {
                        DocumentProcessor.processUri(app, uri)
                    }
                }
                _pendingAttachments.value = _pendingAttachments.value + processed
            } finally {
                _isProcessingAttachment.value = false
            }
        }
    }

    fun pasteFromClipboard(onTextPasted: (String) -> Unit, emptyMessage: String) {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            _snackbarEvents.tryEmit(emptyMessage)
            return
        }
        val item = clip.getItemAt(0)
        val uri = item.uri
        if (uri != null) {
            val mime = app.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("image/") || clip.description.hasMimeType("image/*")) {
                addImages(listOf(uri))
                return
            }
        }
        val text = item.coerceToText(app)?.toString()
        if (!text.isNullOrBlank()) {
            onTextPasted(text)
        } else {
            _snackbarEvents.tryEmit(emptyMessage)
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == attachmentId }
        viewModelScope.launch { cleanupOrphanAttachmentFiles() }
    }

    fun addVoiceAttachment(
        attachment: MessageAttachment,
        sendImmediately: Boolean = false,
        composerText: String = ""
    ) {
        _pendingAttachments.value = _pendingAttachments.value + attachment
        if (sendImmediately) {
            sendUserMessage(composerText)
        }
    }

    // Chat messaging
    fun sendUserMessage(rawText: String) {
        val trimmed = rawText.trim()
        val attachments = _pendingAttachments.value
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        val currentConvId = _activeConversationId.value
        if (currentConvId != null && currentConvId in activeGenerations) return

        viewModelScope.launch {
            val conn = getActiveConnection()
            if (conn == null) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "ابتدا یک اتصال API فعال در بخش اتصال‌ها بسازید."
                    } else {
                        "Create and enable an API connection first."
                    }
                )
                return@launch
            }
            if (vaultState.value == VaultState.Locked) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "گاوصندوق کلیدها قفل است؛ ابتدا رمز آن را باز کنید."
                    } else {
                        "Credential vault is locked. Unlock it to send requests."
                    }
                )
                return@launch
            }

            val modelId = _selectedModelId.value?.takeIf { it.isNotBlank() }
                ?: conn.defaultModelId.takeIf { it.isNotBlank() }
            if (modelId == null) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "لطفاً یک شناسه مدل (Model ID) انتخاب یا وارد کنید."
                    } else {
                        "Select or configure a Model ID first."
                    }
                )
                return@launch
            }

            _pendingAttachments.value = emptyList()
            val now = System.currentTimeMillis()
            val convId = _activeConversationId.value ?: UUID.randomUUID().toString()
            val existingConv = allConversations.value.firstOrNull { it.id == convId }
                ?: repo.getConversationById(convId)

            val convTitle = if (existingConv != null) {
                existingConv.title
            } else if (settings.value.autoGenerateTitles) {
                generateLocalTitle(trimmed, attachments)
            } else {
                if (settings.value.language == AppLanguage.PERSIAN) "گفتگوی جدید" else "New Chat"
            }

            val conv = (existingConv ?: Conversation(
                id = convId,
                title = convTitle,
                connectionId = conn.id,
                modelId = modelId,
                createdAt = now,
                updatedAt = now
            )).copy(
                connectionId = conn.id,
                modelId = modelId,
                updatedAt = now
            )
            repo.upsertConversation(conv)
            _activeConversationId.value = convId

            val priorMessages = repo.getMessages(convId)
            val userCreatedAt = maxOf(now, (priorMessages.maxOfOrNull { it.createdAt } ?: 0L) + 1L)
            val userMsg = ChatMessage(
                conversationId = convId,
                role = MessageRole.USER,
                content = trimmed,
                attachments = attachments,
                modelId = modelId,
                connectionName = conn.name,
                status = MessageStatus.DONE,
                createdAt = userCreatedAt
            )
            repo.upsertMessage(userMsg)
            repo.markModelUsed(conn.id, modelId)

            val history = repo.getMessages(convId)
            launchAssistantGeneration(conv, conn, modelId, history)
        }
    }

    fun editUserMessageAndResend(message: ChatMessage, newContent: String) {
        val trimmed = newContent.trim()
        if (trimmed.isEmpty() && message.attachments.isEmpty()) return

        viewModelScope.launch {
            if (vaultState.value == VaultState.Locked) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "گاوصندوق کلیدها قفل است؛ ابتدا رمز آن را باز کنید."
                    } else {
                        "Credential vault is locked. Unlock it to send requests."
                    }
                )
                return@launch
            }
            val conv = allConversations.value.firstOrNull { it.id == message.conversationId }
                ?: repo.getConversationById(message.conversationId)
                ?: return@launch
            val conn = getActiveConnection()
            if (conn == null) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "ابتدا یک اتصال API فعال در بخش اتصال‌ها بسازید."
                    } else {
                        "Create and enable an API connection first."
                    }
                )
                return@launch
            }
            val modelId = _selectedModelId.value?.takeIf { it.isNotBlank() } ?: conn.defaultModelId
            if (modelId.isBlank()) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "لطفاً یک شناسه مدل (Model ID) انتخاب یا وارد کنید."
                    } else {
                        "Select or configure a Model ID first."
                    }
                )
                return@launch
            }

            cancelGenerationAndJoin(conv.id, markInterrupted = false)

            // Delete messages strictly after this edited user message
            val allMsgs = repo.getMessages(conv.id)
            val after = allMsgs.filter { it.createdAt > message.createdAt }
            after.forEach { repo.deleteMessage(it.id) }

            repo.upsertMessage(message.copy(content = trimmed))
            cleanupOrphanAttachmentFiles()
            val history = repo.getMessages(conv.id)
            launchAssistantGeneration(conv, conn, modelId, history)
        }
    }

    fun regenerateFromAssistantMessage(assistantMsg: ChatMessage) {
        viewModelScope.launch {
            if (vaultState.value == VaultState.Locked) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "گاوصندوق کلیدها قفل است؛ ابتدا رمز آن را باز کنید."
                    } else {
                        "Credential vault is locked. Unlock it to send requests."
                    }
                )
                return@launch
            }
            val conv = allConversations.value.firstOrNull { it.id == assistantMsg.conversationId }
                ?: repo.getConversationById(assistantMsg.conversationId)
                ?: return@launch
            val conn = getActiveConnection()
            if (conn == null) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "ابتدا یک اتصال API فعال در بخش اتصال‌ها بسازید."
                    } else {
                        "Create and enable an API connection first."
                    }
                )
                return@launch
            }
            val modelId = _selectedModelId.value?.takeIf { it.isNotBlank() } ?: conn.defaultModelId
            if (modelId.isBlank()) {
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "لطفاً یک شناسه مدل (Model ID) انتخاب یا وارد کنید."
                    } else {
                        "Select or configure a Model ID first."
                    }
                )
                return@launch
            }

            cancelGenerationAndJoin(conv.id, markInterrupted = false)

            repo.deleteMessagesFrom(conv.id, assistantMsg.createdAt)
            cleanupOrphanAttachmentFiles()
            val history = repo.getMessages(conv.id)
            if (history.isNotEmpty()) {
                launchAssistantGeneration(conv, conn, modelId, history)
            }
        }
    }

    fun stopGeneration(conversationId: String? = _activeConversationId.value) {
        val targetId = conversationId ?: activeGenerations.keys.firstOrNull() ?: return
        val handle = activeGenerations.remove(targetId) ?: return
        _generatingConversationIds.value = activeGenerations.keys.toSet()
        handle.job.cancel()
        viewModelScope.launch {
            markMessageInterrupted(targetId, handle.assistantMessageId)
        }
    }

    private fun stopAllGenerations() {
        val handles = activeGenerations.entries.toList()
        activeGenerations.clear()
        _generatingConversationIds.value = emptySet()
        handles.forEach { (convId, handle) ->
            handle.job.cancel()
            viewModelScope.launch {
                markMessageInterrupted(convId, handle.assistantMessageId)
            }
        }
    }

    private suspend fun cancelGenerationAndJoin(conversationId: String, markInterrupted: Boolean) {
        val handle = activeGenerations.remove(conversationId) ?: return
        _generatingConversationIds.value = activeGenerations.keys.toSet()
        handle.job.cancelAndJoin()
        if (markInterrupted) {
            markMessageInterrupted(conversationId, handle.assistantMessageId)
        }
    }

    private suspend fun markMessageInterrupted(conversationId: String, messageId: String) {
        val msgs = repo.getMessages(conversationId)
        val target = msgs.firstOrNull { it.id == messageId }
        if (target != null && (target.status == MessageStatus.STREAMING || target.status == MessageStatus.SENDING)) {
            repo.upsertMessage(target.copy(status = MessageStatus.INTERRUPTED))
        }
    }

    private fun launchAssistantGeneration(
        conversation: Conversation,
        connection: ConnectionConfig,
        modelId: String,
        history: List<ChatMessage>
    ) {
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantCreatedAt = (history.maxOfOrNull { it.createdAt } ?: System.currentTimeMillis()) + 1
        val initialAssistant = ChatMessage(
            id = assistantMsgId,
            conversationId = conversation.id,
            role = MessageRole.ASSISTANT,
            content = "",
            modelId = modelId,
            connectionName = connection.name,
            status = MessageStatus.SENDING,
            createdAt = assistantCreatedAt
        )

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                repo.upsertMessage(initialAssistant)
                val plainKey = try {
                    repo.decryptConnectionKey(connection)
                } catch (_: Exception) {
                    repo.upsertMessage(
                        initialAssistant.copy(
                            status = MessageStatus.ERROR,
                            errorDetail = "Credential vault is locked. Unlock vault to decrypt API key."
                        )
                    )
                    return@launch
                }

                val modelCfg = models.value.firstOrNull { it.connectionId == connection.id && it.modelId == modelId }
                val nativeAudio = RequestBuilder.supportsNativeAudio(connection.protocol, modelId, modelCfg)
                var effectiveHistory = history

                if (!nativeAudio) {
                    val updatedMessages = mutableListOf<ChatMessage>()
                    var anyTranscriptionError: String? = null
                    for (msg in history) {
                        val needsAudioTranscript = msg.role == MessageRole.USER &&
                            msg.attachments.any { it.kind == AttachmentKind.AUDIO && it.extractedText.isNullOrBlank() }
                        if (!needsAudioTranscript) {
                            updatedMessages.add(msg)
                            continue
                        }
                        val updatedAtts = msg.attachments.map { att ->
                            if (att.kind == AttachmentKind.AUDIO && att.extractedText.isNullOrBlank()) {
                                val file = att.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                                if (file != null) {
                                    transcribeAudioWithFallbacks(
                                        primaryConn = connection,
                                        primaryKey = plainKey,
                                        audioFile = file
                                    ).fold(
                                        onSuccess = { transcript ->
                                            att.copy(extractedText = transcript, extractionError = null)
                                        },
                                        onFailure = { err ->
                                            anyTranscriptionError = err.message
                                            att.copy(extractionError = err.message)
                                        }
                                    )
                                } else {
                                    att
                                }
                            } else {
                                att
                            }
                        }
                        val updatedMsg = msg.copy(attachments = updatedAtts)
                        repo.upsertMessage(updatedMsg)
                        updatedMessages.add(updatedMsg)
                    }
                    effectiveHistory = updatedMessages
                    val lastUser = effectiveHistory.lastOrNull { it.role == MessageRole.USER }
                    if (anyTranscriptionError != null &&
                        lastUser != null &&
                        lastUser.content.isBlank() &&
                        lastUser.attachments.all { it.kind == AttachmentKind.AUDIO && it.extractedText.isNullOrBlank() }
                    ) {
                        val errMsg = if (settings.value.language == AppLanguage.PERSIAN) {
                            "این مدل صوت مستقیم یا سرویس تبدیل صوت (Whisper) را پشتیبانی نمی‌کند ($anyTranscriptionError). از گزینه «گفتار به متن زنده» در کنار میکروفون استفاده کنید تا متن شما مستقیم به مدل ارسال شود."
                        } else {
                            "This endpoint does not support Whisper voice transcription ($anyTranscriptionError). Switch to Live Dictation on the mic bar or enable an OpenAI/Gemini connection for voice notes."
                        }
                        repo.upsertMessage(
                            initialAssistant.copy(
                                status = MessageStatus.ERROR,
                                errorDetail = errMsg
                            )
                        )
                        return@launch
                    }
                }

                val shouldStream = settings.value.streamResponses && modelCfg?.streaming != CapabilityState.UNSUPPORTED
                val systemPrompt = buildEffectiveSystemPrompt(settings.value, conversation)
                val currentAgentCfg = _agentConfig.value

                if (currentAgentCfg.enabled) {
                    val agentRes = agentRunner.run(
                        connection = connection,
                        plainApiKey = plainKey,
                        modelId = modelId,
                        modelConfig = modelCfg,
                        history = effectiveHistory,
                        baseSystemPrompt = systemPrompt,
                        agentConfig = currentAgentCfg,
                        language = settings.value.language,
                        conversationId = conversation.id,
                        onConnectionAdapted = { adapted ->
                            repo.saveConnection(adapted)
                        },
                        onProgress = { steps, partialText, reasoning ->
                            repo.upsertMessage(
                                initialAssistant.copy(
                                    content = partialText,
                                    reasoningContent = reasoning,
                                    agentSteps = steps,
                                    status = MessageStatus.STREAMING
                                )
                            )
                        }
                    )
                    agentRes.fold(
                        onSuccess = { done ->
                            repo.upsertMessage(
                                initialAssistant.copy(
                                    content = done.finalText,
                                    reasoningContent = done.combinedReasoning,
                                    agentSteps = done.steps,
                                    status = MessageStatus.DONE,
                                    latencyMs = done.totalLatencyMs,
                                    promptTokens = done.totalPromptTokens,
                                    completionTokens = done.totalCompletionTokens
                                )
                            )
                            repo.touchConversationUpdatedAt(conversation.id)
                        },
                        onFailure = { err ->
                            val existing = repo.getMessages(conversation.id).firstOrNull { it.id == assistantMsgId }
                            repo.upsertMessage(
                                initialAssistant.copy(
                                    content = existing?.content.orEmpty(),
                                    reasoningContent = existing?.reasoningContent.orEmpty(),
                                    agentSteps = existing?.agentSteps.orEmpty(),
                                    status = MessageStatus.ERROR,
                                    errorDetail = err.message ?: "Agent execution failed"
                                )
                            )
                            repo.touchConversationUpdatedAt(conversation.id)
                        }
                    )
                } else {
                    val textAcc = StringBuilder()
                    val reasonAcc = StringBuilder()
                    var lastFlushMs = 0L

                    aiClient.sendChat(
                        connection = connection,
                        plainApiKey = plainKey,
                        modelId = modelId,
                        modelConfig = modelCfg,
                        messages = effectiveHistory,
                        systemPrompt = systemPrompt,
                        stream = shouldStream
                    ).collect { event ->
                        when (event) {
                            is StreamEvent.ConnectionAdapted -> {
                                repo.saveConnection(event.updatedConnection)
                            }
                            is StreamEvent.Delta -> {
                                textAcc.append(event.textDelta)
                                reasonAcc.append(event.reasoningDelta)
                                val now = System.currentTimeMillis()
                                if (now - lastFlushMs >= 55L) {
                                    lastFlushMs = now
                                    repo.upsertMessage(
                                        initialAssistant.copy(
                                            content = textAcc.toString(),
                                            reasoningContent = reasonAcc.toString(),
                                            status = MessageStatus.STREAMING
                                        )
                                    )
                                }
                            }
                            is StreamEvent.Completed -> {
                                val finalContent = event.fullText.ifEmpty { textAcc.toString() }
                                val finalReason = event.fullReasoning.ifEmpty { reasonAcc.toString() }
                                repo.upsertMessage(
                                    initialAssistant.copy(
                                        content = finalContent,
                                        reasoningContent = finalReason,
                                        status = MessageStatus.DONE,
                                        latencyMs = event.latencyMs,
                                        promptTokens = event.promptTokens,
                                        completionTokens = event.completionTokens
                                    )
                                )
                                repo.touchConversationUpdatedAt(conversation.id)
                            }
                            is StreamEvent.Failed -> {
                                repo.upsertMessage(
                                    initialAssistant.copy(
                                        content = textAcc.toString(),
                                        reasoningContent = reasonAcc.toString(),
                                        status = MessageStatus.ERROR,
                                        errorDetail = event.message
                                    )
                                )
                                repo.touchConversationUpdatedAt(conversation.id)
                            }
                        }
                    }
                }
            } finally {
                if (activeGenerations[conversation.id]?.assistantMessageId == assistantMsgId) {
                    activeGenerations.remove(conversation.id)
                    _generatingConversationIds.value = activeGenerations.keys.toSet()
                }
            }
        }
        activeGenerations[conversation.id] = GenerationHandle(job = job, assistantMessageId = assistantMsgId)
        _generatingConversationIds.value = activeGenerations.keys.toSet()
        job.start()
    }

    private fun buildEffectiveSystemPrompt(appSettings: AppSettings, conversation: Conversation): String {
        val parts = mutableListOf<String>()
        if (appSettings.globalSystemPrompt.isNotBlank()) {
            parts.add(appSettings.globalSystemPrompt.trim())
        }
        if (appSettings.preferredResponseLanguage.isNotBlank()) {
            parts.add("Preferred response language: ${appSettings.preferredResponseLanguage.trim()}.")
        }
        when (appSettings.responseStyle) {
            "concise" -> parts.add("Keep responses concise, direct, and well-structured.")
            "detailed" -> parts.add("Provide thorough, well-explained, comprehensive responses.")
            "technical" -> parts.add("Use precise technical terminology and engineering-grade detail.")
        }
        if (conversation.systemPrompt.isNotBlank()) {
            parts.add(conversation.systemPrompt.trim())
        }
        return parts.joinToString("\n\n")
    }

    private suspend fun transcribeAudioWithFallbacks(
        primaryConn: ConnectionConfig,
        primaryKey: String,
        audioFile: File
    ): Result<String> {
        var lastFailure: Throwable? = null

        // Tier 1: Primary connection STT (/v1/audio/transcriptions or Gemini native audio)
        if (primaryConn.protocol != ApiProtocol.ANTHROPIC_MESSAGES) {
            val discoveredWhispers = models.value
                .filter { it.connectionId == primaryConn.id && it.modelId.contains("whisper", ignoreCase = true) }
                .map { it.modelId }
            val primaryRes = aiClient.transcribeAudio(
                connection = primaryConn,
                plainApiKey = primaryKey,
                audioFile = audioFile,
                preferredSttModels = discoveredWhispers
            )
            if (primaryRes.isSuccess) return primaryRes
            lastFailure = primaryRes.exceptionOrNull()
        }

        // Tier 2: Audio-capable chat model discovered on the SAME gateway (e.g. Gemini or gpt-4o-audio-preview)
        val sameGatewayAudioModels = models.value
            .filter { m ->
                m.connectionId == primaryConn.id &&
                    !m.modelId.contains("tts", ignoreCase = true) &&
                    !m.modelId.contains("realtime", ignoreCase = true) &&
                    (m.audio == CapabilityState.SUPPORTED ||
                        m.modelId.contains("gemini", ignoreCase = true) ||
                        m.modelId.contains("-audio", ignoreCase = true))
            }
            .sortedByDescending {
                when {
                    it.modelId.contains("flash", ignoreCase = true) -> 3
                    it.modelId.contains("gemini", ignoreCase = true) -> 2
                    else -> 1
                }
            }
            .take(2)
        for (audioModel in sameGatewayAudioModels) {
            val viaModelRes = aiClient.transcribeAudioViaChatModel(
                connection = primaryConn,
                plainApiKey = primaryKey,
                modelId = audioModel.modelId,
                modelConfig = audioModel,
                audioFile = audioFile
            )
            if (viaModelRes.isSuccess) return viaModelRes
            lastFailure = viaModelRes.exceptionOrNull()
        }

        // Tier 3: Other enabled connections saved in HOMA (e.g. a Gemini or OpenAI/Groq Whisper connection)
        val otherConns = connections.value.filter { it.enabled && it.id != primaryConn.id }
        for (otherConn in otherConns) {
            val otherKey = try {
                repo.decryptConnectionKey(otherConn)
            } catch (_: Exception) {
                continue
            }
            val otherRes = if (otherConn.protocol == ApiProtocol.GOOGLE_GEMINI) {
                val gemModel = otherConn.defaultModelId.trim()
                    .takeIf { it.contains("gemini", ignoreCase = true) }
                    ?: models.value.firstOrNull {
                        it.connectionId == otherConn.id && it.modelId.contains("gemini", ignoreCase = true)
                    }?.modelId
                    ?: "gemini-2.5-flash"
                aiClient.transcribeAudioViaChatModel(
                    connection = otherConn,
                    plainApiKey = otherKey,
                    modelId = gemModel,
                    modelConfig = null,
                    audioFile = audioFile
                )
            } else if (otherConn.protocol != ApiProtocol.ANTHROPIC_MESSAGES) {
                aiClient.transcribeAudio(
                    connection = otherConn,
                    plainApiKey = otherKey,
                    audioFile = audioFile
                )
            } else {
                continue
            }
            if (otherRes.isSuccess) return otherRes
            if (lastFailure == null) lastFailure = otherRes.exceptionOrNull()
        }

        return Result.failure(lastFailure ?: IllegalStateException("Audio transcription is unavailable for this connection"))
    }

    private fun generateLocalTitle(prompt: String, attachments: List<MessageAttachment>): String {
        val clean = prompt.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (clean.isNotEmpty()) {
            return if (clean.length > 44) clean.take(44).trimEnd() + "…" else clean
        }
        return attachments.firstOrNull()?.name?.take(40) ?: "HOMA Chat"
    }

    private fun getActiveConnection(): ConnectionConfig? {
        val all = connections.value
        val selected = _selectedConnectionId.value?.let { id -> all.firstOrNull { it.id == id } }
        return selected?.takeIf { it.enabled } ?: all.firstOrNull { it.enabled } ?: selected
    }

    // Connections & Models
    suspend fun fetchDraftModels(
        connection: ConnectionConfig,
        plainApiKey: String
    ): ModelDiscoveryResult = discovery.discoverModels(connection, plainApiKey)

    fun saveConnection(
        connection: ConnectionConfig,
        plainApiKeyInput: String?,
        discoveredModels: List<ModelConfig> = emptyList()
    ) {
        viewModelScope.launch {
            val normalizedBase = EndpointResolver.normalizeBaseUrl(connection.baseUrl).ifEmpty { connection.baseUrl.trim() }
            val normalizedConn = if (normalizedBase != connection.baseUrl) {
                connection.copy(baseUrl = normalizedBase)
            } else {
                connection
            }
            repo.saveConnection(normalizedConn, plainApiKeyInput)
            if (discoveredModels.isNotEmpty()) {
                val normalized = discoveredModels.map {
                    it.copy(
                        id = "${normalizedConn.id}::${it.modelId}",
                        connectionId = normalizedConn.id
                    )
                }
                repo.replaceDiscoveredModels(normalizedConn.id, normalized)
            }
            if ((_selectedConnectionId.value == null || _selectedConnectionId.value == normalizedConn.id) && normalizedConn.enabled) {
                _selectedConnectionId.value = normalizedConn.id
                if (_selectedModelId.value.isNullOrBlank() && normalizedConn.defaultModelId.isNotBlank()) {
                    _selectedModelId.value = normalizedConn.defaultModelId
                }
            }
        }
    }

    fun duplicateConnection(connection: ConnectionConfig) {
        viewModelScope.launch {
            val suffix = if (settings.value.language == AppLanguage.PERSIAN) "کپی" else "Copy"
            repo.duplicateConnection(connection, suffix)
        }
    }

    fun toggleConnectionEnabled(connection: ConnectionConfig) {
        viewModelScope.launch {
            repo.saveConnection(connection.copy(enabled = !connection.enabled))
        }
    }

    fun deleteConnection(connectionId: String) {
        viewModelScope.launch {
            repo.deleteConnection(connectionId)
        }
    }

    fun decryptConnectionKeyForEdit(connection: ConnectionConfig): String {
        return try {
            repo.decryptConnectionKey(connection)
        } catch (_: Exception) {
            ""
        }
    }

    fun testConnection(
        connection: ConnectionConfig,
        overridePlainKey: String? = null,
        persistResult: Boolean = true
    ) {
        viewModelScope.launch {
            _testingConnectionId.value = connection.id
            try {
                val plainKey = overridePlainKey ?: try {
                    repo.decryptConnectionKey(connection)
                } catch (_: Exception) {
                    _snackbarEvents.emit("Vault is locked")
                    return@launch
                }
                val result = tester.testConnection(connection, plainKey)
                _lastConnectionTestResult.value = connection.id to result
                if (persistResult) {
                    val baseToSave = result.adaptedConnection ?: connection
                    repo.saveConnection(
                        baseToSave.copy(
                            lastTestStatus = result.status,
                            lastTestHttpCode = result.httpCode,
                            lastTestLatencyMs = result.latencyMs,
                            lastTestMessage = result.detailMessage,
                            lastTestedAt = System.currentTimeMillis()
                        )
                    )
                }
            } finally {
                _testingConnectionId.value = null
            }
        }
    }

    fun clearLastConnectionTestResult(connectionId: String? = null) {
        if (connectionId == null || _lastConnectionTestResult.value?.first == connectionId) {
            _lastConnectionTestResult.value = null
        }
    }

    fun discoverModelsForConnection(connection: ConnectionConfig) {
        viewModelScope.launch {
            _discoveringConnectionId.value = connection.id
            try {
                val plainKey = try {
                    repo.decryptConnectionKey(connection)
                } catch (_: Exception) {
                    _snackbarEvents.emit("Vault is locked")
                    return@launch
                }
                when (val res = discovery.discoverModels(connection, plainKey)) {
                    is ModelDiscoveryResult.Success -> {
                        res.adaptedConnection?.let { adapted ->
                            repo.saveConnection(adapted)
                        }
                        repo.replaceDiscoveredModels(connection.id, res.models)
                        val msg = if (settings.value.language == AppLanguage.PERSIAN) {
                            "${res.models.size} مدل دریافت و ثبت شد."
                        } else {
                            "Discovered ${res.models.size} models."
                        }
                        _snackbarEvents.emit(msg)
                    }
                    is ModelDiscoveryResult.Failure -> {
                        _snackbarEvents.emit(res.message)
                    }
                }
            } finally {
                _discoveringConnectionId.value = null
            }
        }
    }

    fun saveModel(model: ModelConfig) {
        viewModelScope.launch {
            repo.upsertModel(model)
        }
    }

    fun toggleFavoriteModel(model: ModelConfig) {
        viewModelScope.launch {
            repo.upsertModel(model.copy(isFavorite = !model.isFavorite))
        }
    }

    fun setDefaultModel(model: ModelConfig) {
        viewModelScope.launch {
            repo.setDefaultModel(model)
            _selectedConnectionId.value = model.connectionId
            _selectedModelId.value = model.modelId
        }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch {
            val deleted = repo.getModelById(modelId)
            repo.deleteModel(modelId)
            if (deleted != null &&
                _selectedConnectionId.value == deleted.connectionId &&
                _selectedModelId.value == deleted.modelId
            ) {
                val remainingForConn = repo.getAllModels().filter { it.connectionId == deleted.connectionId }
                val conn = repo.getConnectionById(deleted.connectionId)
                _selectedModelId.value = remainingForConn.firstOrNull { it.isDefault }?.modelId
                    ?: remainingForConn.firstOrNull()?.modelId
                    ?: conn?.defaultModelId?.takeIf { it.isNotBlank() && it != deleted.modelId }
            }
        }
    }

    // Settings & Vault
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repo.updateSettings(transform)
        }
    }

    fun setVaultPassphrase(passphrase: String) {
        viewModelScope.launch {
            repo.enableVaultPassphrase(passphrase)
            _snackbarEvents.emit(
                if (settings.value.language == AppLanguage.PERSIAN) "رمز گاوصندوق فعال شد." else "Vault passphrase enabled."
            )
        }
    }

    suspend fun unlockVault(passphrase: String): Boolean = repo.unlockVault(passphrase)

    fun lockVaultNow() {
        repo.vault.lock()
    }

    suspend fun removeVaultPassphrase(currentPassphrase: String): Boolean =
        repo.removeVaultPassphrase(currentPassphrase)

    fun clearAllApiKeys() {
        viewModelScope.launch {
            repo.deleteAllApiKeys()
            _snackbarEvents.emit(
                if (settings.value.language == AppLanguage.PERSIAN) "همه کلیدهای API پاک شدند." else "All API keys deleted."
            )
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            stopAllGenerations()
            _activeConversationId.value = null
            _pendingAttachments.value = emptyList()
            _selectedConnectionId.value = null
            _selectedModelId.value = null
            _lastConnectionTestResult.value = null
            repo.clearAllAppData()
            withContext(Dispatchers.IO) {
                File(app.filesDir, "homa_attachments").deleteRecursively()
            }
            _snackbarEvents.emit(
                if (settings.value.language == AppLanguage.PERSIAN) "تمام داده‌های برنامه پاک شدند." else "All local app data cleared."
            )
        }
    }

    private suspend fun cleanupOrphanAttachmentFiles() = withContext(Dispatchers.IO) {
        val dir = File(app.filesDir, "homa_attachments")
        if (!dir.exists()) return@withContext
        val referenced = buildSet {
            repo.getAllMessages().forEach { msg ->
                msg.attachments.forEach { att -> att.localFilePath?.let { add(it) } }
            }
            _pendingAttachments.value.forEach { att -> att.localFilePath?.let { add(it) } }
        }
        dir.listFiles()?.forEach { file ->
            if (file.absolutePath !in referenced) {
                file.delete()
            }
        }
    }

    // Export / Import
    suspend fun buildConversationsExportJson(): String = withContext(Dispatchers.IO) {
        DataBackupManager.exportConversationsJson(
            folders = repo.getAllFolders(),
            conversations = repo.getAllConversations(),
            messages = repo.getAllMessages()
        )
    }

    suspend fun buildConversationMarkdown(conversation: Conversation): String = withContext(Dispatchers.IO) {
        val msgs = repo.getMessages(conversation.id)
        DataBackupManager.exportConversationMarkdown(conversation, msgs)
    }

    suspend fun buildSettingsExportJson(): String = withContext(Dispatchers.IO) {
        DataBackupManager.exportSettingsAndConnectionsJson(
            settings = settings.value,
            connections = repo.getAllConnections(),
            models = repo.getAllModels()
        )
    }

    fun importConversationsJson(rawJson: String) {
        viewModelScope.launch {
            try {
                val bundle = withContext(Dispatchers.Default) {
                    DataBackupManager.importConversationsJson(rawJson)
                }
                bundle.folders.forEach { repo.upsertFolder(it) }
                bundle.conversations.forEach { repo.upsertConversation(it) }
                bundle.messages.forEach { repo.upsertMessage(it) }
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "${bundle.conversations.size} گفتگو بازیابی شد."
                    } else {
                        "Imported ${bundle.conversations.size} conversations."
                    }
                )
            } catch (e: Exception) {
                _snackbarEvents.emit("Import failed: ${e.message}")
            }
        }
    }

    fun importSettingsJson(rawJson: String) {
        viewModelScope.launch {
            try {
                val bundle = withContext(Dispatchers.Default) {
                    DataBackupManager.importSettingsAndConnectionsJson(rawJson)
                }
                bundle.settings?.let { imported ->
                    repo.updateSettings { current ->
                        imported.copy(vaultPassphraseEnabled = current.vaultPassphraseEnabled)
                    }
                }
                bundle.connections.forEach { importedConn ->
                    val existing = repo.getConnectionById(importedConn.id)
                    val merged = if (existing != null) {
                        importedConn.copy(
                            encryptedApiKey = existing.encryptedApiKey,
                            lastTestStatus = existing.lastTestStatus,
                            lastTestHttpCode = existing.lastTestHttpCode,
                            lastTestLatencyMs = existing.lastTestLatencyMs,
                            lastTestMessage = existing.lastTestMessage,
                            lastTestedAt = existing.lastTestedAt
                        )
                    } else {
                        importedConn
                    }
                    repo.saveConnection(merged)
                }
                bundle.models.forEach { repo.upsertModel(it) }
                _snackbarEvents.emit(
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "${bundle.connections.size} اتصال و تنظیمات بازیابی شد."
                    } else {
                        "Imported ${bundle.connections.size} connections & settings."
                    }
                )
            } catch (e: Exception) {
                _snackbarEvents.emit("Import failed: ${e.message}")
            }
        }
    }

    fun notifyMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }
}
