package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.files.AudioUtils
import com.example.core.files.DocumentProcessor
import com.example.core.files.LiveSpeechController
import com.example.core.files.TtsSpeakerController
import com.example.core.files.VoicePlayerController
import com.example.core.files.VoiceRecorderController
import com.example.core.i18n.LocalStrings
import com.example.core.model.AgentConfig
import com.example.core.model.AgentToolType
import com.example.core.model.AppLanguage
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
import com.example.core.network.RequestBuilder
import com.example.ui.components.AccessibilityDisclosureDialog
import com.example.ui.components.AgenticConfigDialog
import com.example.ui.components.AgenticModeSwitcher
import com.example.ui.components.AgenticTimelineCard
import com.example.ui.components.AgenticWorkspaceHero
import com.example.ui.components.AutomationStatusStrip
import com.example.ui.components.HomaLogoMark
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.MiniBadge
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HomaGlassDefaults
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHomaSpacing
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatWorkspaceScreen(
    connections: List<ConnectionConfig>,
    models: List<ModelConfig>,
    activeConversation: Conversation?,
    messages: List<ChatMessage>,
    isMessagesLoading: Boolean = false,
    selectedConnectionId: String?,
    selectedModelId: String?,
    pendingAttachments: List<MessageAttachment>,
    isProcessingAttachment: Boolean,
    isGenerating: Boolean,
    language: AppLanguage,
    agentConfig: AgentConfig = AgentConfig(),
    isAutomationServiceEnabled: Boolean = false,
    onSetAgenticEnabled: (Boolean) -> Unit = {},
    onToggleAgentTool: (AgentToolType) -> Unit = {},
    onSetAgentMaxSteps: (Int) -> Unit = {},
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onSelectConnectionAndModel: (String, String) -> Unit,
    onOpenConnections: () -> Unit,
    onUpdateConversationSystemPrompt: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit = {},
    onExportMarkdown: suspend (Conversation) -> String,
    onAddImages: (List<Uri>) -> Unit,
    onAddDocuments: (List<Uri>) -> Unit,
    onAddVoiceAttachment: (MessageAttachment, Boolean, String) -> Unit = { _, _, _ -> },
    onPasteClipboard: ((String) -> Unit, String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onEditMessage: (ChatMessage, String) -> Unit,
    onRegenerateMessage: (ChatMessage) -> Unit,
    onBranchConversation: (ChatMessage) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var composerText by remember { mutableStateOf("") }
    var showModelSelector by remember { mutableStateOf(false) }
    var showAgenticConfig by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showConvSystemPromptDialog by remember { mutableStateOf(false) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewImageAttachment by remember { mutableStateOf<MessageAttachment?>(null) }
    var previewDocAttachment by remember { mutableStateOf<MessageAttachment?>(null) }
    var pendingSaveFileContent by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Voice & TTS Controllers
    val voiceRecorder = remember(scope) { VoiceRecorderController(scope) }
    val voicePlayer = remember(scope) { VoicePlayerController(scope) }
    val liveSpeech = remember(context) { LiveSpeechController(context) }
    val ttsController = remember(context) { TtsSpeakerController(context) }

    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingElapsedMs by voiceRecorder.elapsedMs.collectAsStateWithLifecycle()
    val recordingWaveform by voiceRecorder.waveform.collectAsStateWithLifecycle()
    val playingAttachmentId by voicePlayer.playingAttachmentId.collectAsStateWithLifecycle()
    val isPlayingVoice by voicePlayer.isPlaying.collectAsStateWithLifecycle()
    val voicePlayProgress by voicePlayer.progress.collectAsStateWithLifecycle()
    val isListeningSpeech by liveSpeech.isListening.collectAsStateWithLifecycle()
    val partialSpeech by liveSpeech.partialText.collectAsStateWithLifecycle()
    val speakingMessageId by ttsController.speakingMessageId.collectAsStateWithLifecycle()

    var voicePanelExpanded by remember { mutableStateOf(false) }
    var useLiveDictation by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.release()
            liveSpeech.destroy()
            ttsController.shutdown()
        }
    }

    val activeConn = remember(connections, selectedConnectionId) {
        val selected = connections.firstOrNull { it.id == selectedConnectionId }
        selected?.takeIf { it.enabled } ?: connections.firstOrNull { it.enabled } ?: selected
    }
    val activeModels = remember(models, activeConn) {
        if (activeConn == null) emptyList()
        else models.filter { it.connectionId == activeConn.id }
    }
    val activeModelId = remember(selectedModelId, activeConn, activeModels) {
        selectedModelId?.takeIf { it.isNotBlank() }
            ?: activeConn?.defaultModelId?.takeIf { it.isNotBlank() }
            ?: activeModels.firstOrNull { it.isDefault }?.modelId
            ?: activeModels.firstOrNull()?.modelId
            ?: ""
    }
    val activeModelCfg = remember(activeModels, activeModelId) {
        activeModels.firstOrNull { it.modelId == activeModelId }
    }
    val supportsDirectAudio = remember(activeConn, activeModelId, activeModelCfg) {
        activeConn != null && RequestBuilder.supportsNativeAudio(
            protocol = activeConn.protocol,
            modelId = activeModelId,
            modelConfig = activeModelCfg
        )
    }

    fun startVoicePanel(liveMode: Boolean) {
        voicePanelExpanded = true
        useLiveDictation = liveMode
        scope.launch {
            if (liveMode) {
                voiceRecorder.cancelAndAwait()
                liveSpeech.startListening(
                    language = language,
                    onFinalResult = { spoken ->
                        composerText = if (composerText.isBlank()) spoken else "$composerText $spoken"
                    },
                    onError = { err -> onNotify(err) }
                )
            } else {
                val wasListening = liveSpeech.isListening.value
                liveSpeech.stopListening()
                if (wasListening) kotlinx.coroutines.delay(100)
                voiceRecorder.startRecording(
                    context = context,
                    onMaxDurationReached = {
                        scope.launch {
                            val att = voiceRecorder.stopAndSave(context)
                            voicePanelExpanded = false
                            if (att != null) onAddVoiceAttachment(att, false, "")
                        }
                    },
                    onError = { err ->
                        voicePanelExpanded = false
                        onNotify(err)
                    }
                )
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val defaultLive = !supportsDirectAudio && liveSpeech.isAvailable()
            startVoicePanel(defaultLive)
        } else {
            onNotify(strings.micPermissionRequired)
        }
    }

    fun onMicClicked() {
        if (voicePanelExpanded) {
            voiceRecorder.cancel()
            liveSpeech.stopListening()
            voicePanelExpanded = false
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val defaultLive = !supportsDirectAudio && liveSpeech.isAvailable()
            startVoicePanel(defaultLive)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val payload = pendingSaveFileContent
        pendingSaveFileContent = null
        if (uri != null && payload != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.second.toByteArray(Charsets.UTF_8))
                }
                onNotify(if (strings.isRtl) "فایل ذخیره شد." else "File saved.")
            } catch (e: Exception) {
                onNotify(e.message ?: "Save failed")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) onAddImages(uris)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddDocuments(uris)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeConversation?.id, messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex, scrollOffset = 10_000)
        }
    }
    LaunchedEffect(messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisible >= messages.lastIndex - 1) {
                listState.scrollToItem(messages.lastIndex, scrollOffset = 10_000)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Minimal Floating Glass Top Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("open_sidebar_button")
                ) {
                    Icon(Icons.Outlined.Menu, contentDescription = strings.folders)
                }

                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    alphaBoost = 0.02f,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showModelSelector = true }
                        .testTag("model_selector_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val dotColor = when {
                            activeConn == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            activeConn.lastTestStatus == ConnectionTestStatus.SUCCESS -> StatusSuccess
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = activeModelCfg?.displayName?.ifBlank { activeModelId }
                                ?: activeModelId.ifBlank { strings.selectConnectionAndModel },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("new_chat_top_button")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = strings.newChat, modifier = Modifier.size(20.dp))
                }

                if (activeConversation != null) {
                    Box {
                        IconButton(
                            onClick = { showTopOverflowMenu = true },
                            modifier = Modifier.testTag("chat_options_menu_button")
                        ) {
                            Icon(
                                Icons.Outlined.MoreVert,
                                contentDescription = strings.systemPromptForChat
                            )
                        }
                        DropdownMenu(
                            expanded = showTopOverflowMenu,
                            onDismissRequest = { showTopOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.systemPromptForChat) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Tune,
                                        contentDescription = null,
                                        tint = if (activeConversation.systemPrompt.isNotBlank()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                },
                                onClick = {
                                    showTopOverflowMenu = false
                                    showConvSystemPromptDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.exportMarkdown) },
                                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                                onClick = {
                                    showTopOverflowMenu = false
                                    scope.launch {
                                        val md = onExportMarkdown(activeConversation)
                                        val safeTitle = activeConversation.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "chat" }
                                        pendingSaveFileContent = "$safeTitle.md" to md
                                        saveFileLauncher.launch("$safeTitle.md")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showTopOverflowMenu = false
                                    onDeleteConversation(activeConversation.id)
                                }
                            )
                        }
                    }
                }
            }

            // Centered minimal Chat / Agentic Mode Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AgenticModeSwitcher(
                    agenticEnabled = agentConfig.enabled,
                    onSelectAgentic = onSetAgenticEnabled
                )
                AnimatedVisibility(visible = agentConfig.enabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(6.dp))
                        GlassSurface(
                            shape = CircleShape,
                            alphaBoost = 0.04f,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { showAgenticConfig = true }
                                .testTag("agentic_config_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = strings.agenticToolsTitle,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Message List or Empty State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                isMessagesLoading && messages.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.2.dp)
                }
                activeConversation != null && messages.isEmpty() -> {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeConversation.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.emptyThreadPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                messages.isEmpty() -> {
                    ChatEmptyState(
                        hasConnections = connections.any { it.enabled },
                        activeModelLabel = activeModelCfg?.displayName?.ifBlank { activeModelId } ?: activeModelId,
                        activeConnectionName = activeConn?.name,
                        agentConfig = agentConfig,
                        isAutomationServiceEnabled = isAutomationServiceEnabled,
                        onRequestEnableAutomation = { showAccessibilityDisclosure = true },
                        onToggleAgentTool = onToggleAgentTool,
                        onOpenAgentConfig = { showAgenticConfig = true },
                        onCreateConnection = onOpenConnections,
                        onPickStarterPrompt = { prompt -> composerText = prompt }
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxSize()
                            .testTag("chat_messages_list")
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatMessageBubble(
                                message = msg,
                                language = language,
                                playingAttachmentId = playingAttachmentId,
                                isPlayingVoice = isPlayingVoice,
                                voicePlayProgress = voicePlayProgress,
                                isSpeakingTts = speakingMessageId == msg.id,
                                onTogglePlayVoice = { att ->
                                    voicePlayer.togglePlay(context, att) { err -> onNotify(err) }
                                },
                                onToggleSpeakTts = {
                                    ttsController.toggleSpeak(msg.id, msg.content, language) { err -> onNotify(err) }
                                },
                                onPreviewImage = { previewImageAttachment = it },
                                onPreviewDocument = { previewDocAttachment = it },
                                onSaveCodeFile = { name, code ->
                                    pendingSaveFileContent = name to code
                                    saveFileLauncher.launch(name)
                                },
                                onCopySuccess = { onNotify(strings.copied) },
                                onEdit = { editingMessage = msg },
                                onRegenerate = { onRegenerateMessage(msg) },
                                onBranch = { onBranchConversation(msg) },
                                onDelete = { onDeleteMessage(msg.id) }
                            )
                        }
                    }
                }
            }
        }

        // Floating Frosted Glass Composer Capsule
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (agentConfig.enabled &&
                    AgentToolType.DEVICE_AUTOMATION in agentConfig.enabledTools &&
                    !isAutomationServiceEnabled &&
                    messages.isNotEmpty()
                ) {
                    AutomationStatusStrip(
                        isEnabled = false,
                        onEnableClick = { showAccessibilityDisclosure = true },
                        modifier = Modifier.testTag("composer_automation_status_strip")
                    )
                }

                val hasImages = pendingAttachments.any { it.kind == AttachmentKind.IMAGE }
                if (hasImages && activeModelCfg != null) {
                    if (activeModelCfg.vision == CapabilityState.UNSUPPORTED) {
                        WarningBanner(strings.visionUnsupportedWarning, isError = true)
                    } else if (activeModelCfg.vision == CapabilityState.UNKNOWN) {
                        WarningBanner(strings.visionUnknownWarning, isError = false)
                    }
                }

                if (isProcessingAttachment) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                if (pendingAttachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pendingAttachments.forEach { att ->
                            PendingAttachmentChip(
                                attachment = att,
                                isPlayingAudio = playingAttachmentId == att.id && isPlayingVoice,
                                onPreview = {
                                    when (att.kind) {
                                        AttachmentKind.IMAGE -> previewImageAttachment = att
                                        AttachmentKind.AUDIO -> voicePlayer.togglePlay(context, att) { err -> onNotify(err) }
                                        AttachmentKind.DOCUMENT -> previewDocAttachment = att
                                    }
                                },
                                onRemove = { onRemoveAttachment(att.id) }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = voicePanelExpanded) {
                    VoiceComposerPanel(
                        useLiveDictation = useLiveDictation,
                        isRecording = isRecording,
                        elapsedMs = recordingElapsedMs,
                        waveform = recordingWaveform,
                        isListeningSpeech = isListeningSpeech,
                        partialSpeech = partialSpeech,
                        composerText = composerText,
                        canSendImmediately = !isGenerating,
                        onSelectMode = { liveMode ->
                            if (liveMode != useLiveDictation) {
                                startVoicePanel(liveMode)
                            }
                        },
                        onCancel = {
                            voiceRecorder.cancel()
                            liveSpeech.stopListening()
                            voicePanelExpanded = false
                        },
                        onAttachRecording = {
                            scope.launch {
                                val att = voiceRecorder.stopAndSave(context)
                                voicePanelExpanded = false
                                if (att != null) {
                                    onAddVoiceAttachment(att, false, "")
                                } else {
                                    onNotify(strings.voiceTooShort)
                                }
                            }
                        },
                        onSendRecordingNow = {
                            scope.launch {
                                val att = voiceRecorder.stopAndSave(context)
                                voicePanelExpanded = false
                                if (att != null) {
                                    val txt = composerText
                                    composerText = ""
                                    onAddVoiceAttachment(att, true, txt)
                                } else {
                                    onNotify(strings.voiceTooShort)
                                }
                            }
                        },
                        onToggleSpeechListening = {
                            if (isListeningSpeech) {
                                liveSpeech.stopListening()
                            } else {
                                startVoicePanel(liveMode = true)
                            }
                        },
                        onSendDictationNow = {
                            val combined = listOf(composerText.trim(), partialSpeech.trim())
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                                .trim()
                            liveSpeech.stopListening()
                            voicePanelExpanded = false
                            if (combined.isNotBlank()) {
                                composerText = ""
                                onSendMessage(combined)
                            }
                        }
                    )
                }

                GlassSurface(
                    shape = RoundedCornerShape(26.dp),
                    alphaBoost = 0.08f,
                    accentTint = if (agentConfig.enabled) MaterialTheme.colorScheme.primary else null,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 8.dp)) {
                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            placeholder = {
                                Text(
                                    text = if (agentConfig.enabled) strings.agenticPlaceholder else strings.composerPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            },
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_composer_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box {
                                    IconButton(
                                        onClick = { showAttachMenu = true },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(HomaGlassDefaults.glassSubtleColor())
                                            .testTag("attach_more_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.Add,
                                            contentDescription = strings.attachMore,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showAttachMenu,
                                        onDismissRequest = { showAttachMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(strings.attachImage) },
                                            leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                            onClick = {
                                                showAttachMenu = false
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            modifier = Modifier.testTag("attach_image_button")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.attachFile) },
                                            leadingIcon = { Icon(Icons.Outlined.AttachFile, contentDescription = null) },
                                            onClick = {
                                                showAttachMenu = false
                                                documentPickerLauncher.launch(arrayOf("*/*"))
                                            },
                                            modifier = Modifier.testTag("attach_file_button")
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.pasteFromClipboard) },
                                            leadingIcon = { Icon(Icons.Outlined.ContentPaste, contentDescription = null) },
                                            onClick = {
                                                showAttachMenu = false
                                                onPasteClipboard(
                                                    { pasted ->
                                                        composerText = if (composerText.isEmpty()) pasted else "$composerText\n$pasted"
                                                    },
                                                    strings.noClipboardContent
                                                )
                                            },
                                            modifier = Modifier.testTag("paste_clipboard_button")
                                        )
                                    }
                                }

                                // Compact inline Agentic pill inside composer
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (agentConfig.enabled) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        HomaGlassDefaults.glassSubtleColor()
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (agentConfig.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clickable { onSetAgenticEnabled(!agentConfig.enabled) }
                                        .testTag("agentic_mode_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Bolt,
                                            contentDescription = null,
                                            tint = if (agentConfig.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.agenticModeLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (agentConfig.enabled) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (agentConfig.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { onMicClicked() },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (voicePanelExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            else Color.Transparent
                                        )
                                        .testTag("voice_record_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = strings.voiceChat,
                                        tint = if (voicePanelExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isGenerating) {
                                    IconButton(
                                        onClick = onStopGeneration,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface)
                                            .testTag("chat_stop_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Stop,
                                            contentDescription = strings.stop,
                                            tint = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    val canSend = composerText.isNotBlank() || pendingAttachments.isNotEmpty()
                                    IconButton(
                                        onClick = {
                                            val txt = composerText
                                            composerText = ""
                                            onSendMessage(txt)
                                        },
                                        enabled = canSend,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (canSend) MaterialTheme.colorScheme.onSurface
                                                else HomaGlassDefaults.glassSubtleColor()
                                            )
                                            .testTag("chat_send_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowUpward,
                                            contentDescription = strings.send,
                                            tint = if (canSend) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAgenticConfig) {
        AgenticConfigDialog(
            agentConfig = agentConfig,
            isAutomationServiceEnabled = isAutomationServiceEnabled,
            onRequestEnableAutomation = {
                showAgenticConfig = false
                showAccessibilityDisclosure = true
            },
            onSetEnabled = onSetAgenticEnabled,
            onToggleTool = onToggleAgentTool,
            onSetMaxSteps = onSetAgentMaxSteps,
            onDismiss = { showAgenticConfig = false }
        )
    }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onConfirm = {
                showAccessibilityDisclosure = false
                try {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    onNotify(e.message ?: "Unable to open Accessibility Settings")
                }
            },
            onDismiss = { showAccessibilityDisclosure = false }
        )
    }

    if (showModelSelector) {
        ModelSelectorSheet(
            connections = connections,
            models = models,
            selectedConnectionId = activeConn?.id,
            selectedModelId = activeModelId,
            onSelect = onSelectConnectionAndModel,
            onOpenConnections = onOpenConnections,
            onDismiss = { showModelSelector = false }
        )
    }

    if (showConvSystemPromptDialog && activeConversation != null) {
        var promptDraft by remember(activeConversation.id) { mutableStateOf(activeConversation.systemPrompt) }
        AlertDialog(
            onDismissRequest = { showConvSystemPromptDialog = false },
            title = { Text(strings.systemPromptForChat) },
            text = {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    placeholder = { Text(strings.systemPromptPlaceholder) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateConversationSystemPrompt(activeConversation.id, promptDraft)
                    showConvSystemPromptDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showConvSystemPromptDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    editingMessage?.let { target ->
        var editText by remember(target.id) { mutableStateOf(target.content) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(strings.editMessage) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditMessage(target, editText)
                    editingMessage = null
                }) { Text(strings.send) }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text(strings.cancel) }
            }
        )
    }

    previewImageAttachment?.let { img ->
        Dialog(onDismissRequest = { previewImageAttachment = null }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(img.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                        IconButton(onClick = { previewImageAttachment = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = strings.close)
                        }
                    }
                    val imageFile = img.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                    if (imageFile != null) {
                        AsyncImage(
                            model = imageFile,
                            contentDescription = img.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BrokenImage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (strings.isRtl) "فایل تصویر در دسترس نیست." else "Image file is unavailable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    previewDocAttachment?.let { doc ->
        AlertDialog(
            onDismissRequest = { previewDocAttachment = null },
            title = { Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = buildString {
                            append(DocumentProcessor.formatSize(doc.sizeBytes))
                            doc.pageCount?.let { append(" • ").append(strings.pagesCountLabel.format(it)) }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    when {
                        doc.needsOcr -> Text(strings.ocrRequiredWarning, color = StatusWarning)
                        !doc.extractionError.isNullOrBlank() -> Text(doc.extractionError, color = StatusError)
                        !doc.extractedText.isNullOrBlank() -> {
                            if (doc.truncated) {
                                Text(strings.truncatedNotice, style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                            }
                            Text(doc.extractedText, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewDocAttachment = null }) { Text(strings.close) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatEmptyState(
    hasConnections: Boolean,
    activeModelLabel: String,
    activeConnectionName: String?,
    agentConfig: AgentConfig,
    isAutomationServiceEnabled: Boolean,
    onRequestEnableAutomation: () -> Unit,
    onToggleAgentTool: (AgentToolType) -> Unit,
    onOpenAgentConfig: () -> Unit,
    onCreateConnection: () -> Unit,
    onPickStarterPrompt: (String) -> Unit
) {
    val strings = LocalStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 540.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassSurface(
                shape = CircleShape,
                alphaBoost = 0.04f,
                accentTint = MaterialTheme.colorScheme.primary
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    HomaLogoMark(size = 38.dp, showContainer = false)
                }
            }
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("empty_state_brand_title")
            )
            Text(
                text = strings.slogan,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("empty_state_slogan")
            )

            if (hasConnections && activeModelLabel.isNotBlank()) {
                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    alphaBoost = -0.02f
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(StatusSuccess)
                        )
                        Text(
                            text = if (!activeConnectionName.isNullOrBlank()) {
                                "$activeConnectionName • $activeModelLabel"
                            } else {
                                activeModelLabel
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!hasConnections) {
                Text(
                    text = strings.noConnectionConfiguredSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 380.dp)
                )
                Button(
                    onClick = onCreateConnection,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_state_create_connection")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.addConnectionAction)
                }
            } else if (agentConfig.enabled) {
                AgenticWorkspaceHero(
                    agentConfig = agentConfig,
                    isAutomationServiceEnabled = isAutomationServiceEnabled,
                    onRequestEnableAutomation = onRequestEnableAutomation,
                    onToggleTool = onToggleAgentTool,
                    onOpenConfig = onOpenAgentConfig,
                    onPickGoal = onPickStarterPrompt
                )
            } else {
                Text(
                    text = strings.minimalWelcomeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                val starters = if (strings.isRtl) {
                    listOf(
                        "این متن یا سند را خلاصه کن",
                        "یک راه‌حل مهندسی تمیز پیشنهاد بده",
                        "این کد را بررسی و بهینه کن"
                    )
                } else {
                    listOf(
                        "Summarize key insights from a document",
                        "Compare architecture trade-offs",
                        "Review code and spot edge cases"
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    starters.forEach { sample ->
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            alphaBoost = -0.04f,
                            modifier = Modifier.clickable { onPickStarterPrompt(sample) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(sample, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WarningBanner(message: String, isError: Boolean) {
    val tint = if (isError) StatusError else StatusWarning
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = tint)
        }
    }
}

@Composable
private fun VoiceComposerPanel(
    useLiveDictation: Boolean,
    isRecording: Boolean,
    elapsedMs: Long,
    waveform: List<Float>,
    isListeningSpeech: Boolean,
    partialSpeech: String,
    composerText: String,
    canSendImmediately: Boolean,
    onSelectMode: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onAttachRecording: () -> Unit,
    onSendRecordingNow: () -> Unit,
    onToggleSpeechListening: () -> Unit,
    onSendDictationNow: () -> Unit
) {
    val strings = LocalStrings.current
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        alphaBoost = 0.08f,
        accentTint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_composer_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !useLiveDictation,
                    onClick = { onSelectMode(false) },
                    label = { Text(strings.voiceNoteMode, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("voice_mode_record")
                )
                FilterChip(
                    selected = useLiveDictation,
                    onClick = { onSelectMode(true) },
                    label = { Text(strings.liveSpeechMode, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("voice_mode_dictation")
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("voice_cancel_button")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = strings.cancel)
                }
            }

            if (!useLiveDictation) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) StatusError else MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                    Text(
                        text = AudioUtils.formatDuration(elapsedMs),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // Real-time amplitude waveform bars
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        waveform.forEach { level ->
                            val barHeight = (6f + level * 22f).dp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f + level * 0.6f))
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onAttachRecording,
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("voice_attach_button")
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = strings.attachVoice, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onSendRecordingNow,
                        enabled = canSendImmediately,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSendImmediately) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .testTag("voice_send_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = strings.sendVoiceNow,
                            tint = if (canSendImmediately) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onToggleSpeechListening,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (isListeningSpeech) StatusError.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                            .testTag("voice_toggle_dictation_button")
                    ) {
                        Icon(
                            imageVector = if (isListeningSpeech) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = strings.liveSpeechMode,
                            tint = if (isListeningSpeech) StatusError else MaterialTheme.colorScheme.primary
                        )
                    }
                    val dictationPreview = partialSpeech.ifBlank {
                        composerText.ifBlank {
                            if (isListeningSpeech) strings.listeningSpeech else strings.voiceChat
                        }
                    }
                    Text(
                        text = dictationPreview,
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val canSendDictation = canSendImmediately &&
                        (partialSpeech.isNotBlank() || composerText.isNotBlank())
                    IconButton(
                        onClick = onSendDictationNow,
                        enabled = canSendDictation,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSendDictation) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .testTag("voice_dictation_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = strings.sendVoiceNow,
                            tint = if (canSendDictation) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: MessageAttachment,
    isPlayingAudio: Boolean = false,
    onPreview: () -> Unit,
    onRemove: () -> Unit
) {
    val hasIssue = attachment.needsOcr || !attachment.extractionError.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (hasIssue) StatusWarning.copy(alpha = 0.14f) else HomaGlassDefaults.glassContainerColor(0.02f),
        border = if (hasIssue) BorderStroke(1.dp, StatusWarning) else HomaGlassDefaults.glassBorderStroke(),
        modifier = Modifier.clickable { onPreview() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when {
                attachment.kind == AttachmentKind.IMAGE && attachment.localFilePath != null -> {
                    AsyncImage(
                        model = File(attachment.localFilePath),
                        contentDescription = attachment.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                attachment.kind == AttachmentKind.AUDIO -> {
                    Icon(
                        imageVector = if (isPlayingAudio) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (isPlayingAudio) LocalStrings.current.pauseVoice else LocalStrings.current.playVoice,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = if (hasIssue) Icons.Outlined.WarningAmber else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = if (hasIssue) StatusWarning else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.widthIn(max = 140.dp)) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (attachment.kind == AttachmentKind.AUDIO && attachment.durationMs != null) {
                            append(AudioUtils.formatDuration(attachment.durationMs))
                            append(" • ")
                        }
                        append(DocumentProcessor.formatSize(attachment.sizeBytes))
                        attachment.pageCount?.let { append(" • ${it}p") }
                        if (attachment.needsOcr) append(" • OCR?")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasIssue) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val strings = LocalStrings.current
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = strings.delete, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AudioAttachmentPlayerCard(
    attachment: MessageAttachment,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit
) {
    val strings = LocalStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HomaGlassDefaults.glassContainerColor(0.04f),
        border = HomaGlassDefaults.glassBorderStroke(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_attachment_${attachment.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (isPlaying) strings.pauseVoice else strings.playVoice,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = attachment.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = AudioUtils.formatDuration(attachment.durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (isPlaying) progress else 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
            if (!attachment.extractedText.isNullOrBlank()) {
                Text(
                    text = "${strings.voiceTranscriptLabel} ${attachment.extractedText}",
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    language: AppLanguage,
    playingAttachmentId: String? = null,
    isPlayingVoice: Boolean = false,
    voicePlayProgress: Float = 0f,
    isSpeakingTts: Boolean = false,
    onTogglePlayVoice: (MessageAttachment) -> Unit = {},
    onToggleSpeakTts: () -> Unit = {},
    onPreviewImage: (MessageAttachment) -> Unit,
    onPreviewDocument: (MessageAttachment) -> Unit,
    onSaveCodeFile: (String, String) -> Unit,
    onCopySuccess: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onBranch: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    val clipboard = LocalClipboardManager.current
    val isUser = message.role == MessageRole.USER
    var showReasoning by remember { mutableStateOf(false) }

    val timeLabel = remember(message.createdAt, language) {
        val fmt = SimpleDateFormat("HH:mm", if (language == AppLanguage.PERSIAN) Locale.forLanguageTag("fa") else Locale.US)
        fmt.format(Date(message.createdAt))
    }

    val isDark = HomaGlassDefaults.isDarkTheme()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("message_${message.role.name.lowercase()}_${message.id}"),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (isUser) {
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 6.dp, bottomStart = 22.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.12f),
                border = HomaGlassDefaults.glassBorderStroke(
                    accentTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                ),
                modifier = Modifier.widthIn(max = 580.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (message.attachments.isNotEmpty()) {
                        val audioAttachments = message.attachments.filter { it.kind == AttachmentKind.AUDIO }
                        val nonAudioAttachments = message.attachments.filter { it.kind != AttachmentKind.AUDIO }
                        audioAttachments.forEach { att ->
                            val isThisPlaying = playingAttachmentId == att.id && isPlayingVoice
                            AudioAttachmentPlayerCard(
                                attachment = att,
                                isPlaying = isThisPlaying,
                                progress = if (playingAttachmentId == att.id) voicePlayProgress else 0f,
                                onTogglePlay = { onTogglePlayVoice(att) }
                            )
                        }
                        if (nonAudioAttachments.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                nonAudioAttachments.forEach { att ->
                                    if (att.kind == AttachmentKind.IMAGE && att.localFilePath != null) {
                                        AsyncImage(
                                            model = File(att.localFilePath),
                                            contentDescription = att.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(110.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onPreviewImage(att) }
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = HomaGlassDefaults.glassSubtleColor(),
                                            modifier = Modifier.clickable { onPreviewDocument(att) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Text(att.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (message.content.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(message.content))
                        onCopySuccess()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = strings.copy,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = strings.editMessage,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onBranch, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.AltRoute,
                        contentDescription = strings.branchConversation,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        } else {
            // Assistant Message — Open ChatGPT-like canvas directly over atmospheric backdrop
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        HomaLogoMark(size = 20.dp, showContainer = false)
                        Text(
                            text = message.modelId ?: "HOMA",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (message.status == MessageStatus.STREAMING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.6.dp
                            )
                        }
                    }
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }

                if (message.agentSteps.isNotEmpty()) {
                    AgenticTimelineCard(
                        steps = message.agentSteps,
                        isRunning = message.status == MessageStatus.SENDING || message.status == MessageStatus.STREAMING
                    )
                }

                if (message.reasoningContent.isNotBlank()) {
                    GlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        alphaBoost = -0.05f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReasoning = !showReasoning }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
                                Text(strings.reasoningProcess, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.weight(1f))
                                Icon(if (showReasoning) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            AnimatedVisibility(visible = showReasoning) {
                                Text(
                                    text = message.reasoningContent,
                                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (message.status == MessageStatus.SENDING && message.content.isBlank() && message.agentSteps.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp)
                        Text(strings.streamingLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (message.content.isNotBlank()) {
                    MarkdownMessageContent(
                        markdown = message.content,
                        onSaveCodeFile = onSaveCodeFile,
                        messageKey = message.id
                    )
                }

                if (message.status == MessageStatus.INTERRUPTED) {
                    Text(
                        text = strings.interruptedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusWarning
                    )
                }

                if (message.status == MessageStatus.ERROR && !message.errorDetail.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusError.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(message.errorDetail, style = MaterialTheme.typography.bodySmall, color = StatusError)
                            OutlinedButton(onClick = onRegenerate, modifier = Modifier.height(36.dp)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.retry)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(message.content))
                                onCopySuccess()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = strings.copy,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (message.content.isNotBlank() && message.status != MessageStatus.STREAMING) {
                            IconButton(
                                onClick = onToggleSpeakTts,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("tts_button_${message.id}")
                            ) {
                                Icon(
                                    imageVector = if (isSpeakingTts) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                                    contentDescription = if (isSpeakingTts) strings.stopReading else strings.readAloud,
                                    tint = if (isSpeakingTts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        IconButton(onClick = onRegenerate, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = strings.regenerate,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = onBranch, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.AutoMirrored.Outlined.AltRoute,
                                contentDescription = strings.branchConversation,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (message.latencyMs != null || message.completionTokens != null) {
                        Text(
                            text = buildString {
                                message.latencyMs?.let { append("${it}ms") }
                                message.completionTokens?.let {
                                    if (isNotEmpty()) append(" • ")
                                    append("$it tok")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationSidebarContent(
    conversations: List<Conversation>,
    folders: List<Folder>,
    activeConversationId: String?,
    generatingConversationIds: Set<String> = emptySet(),
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (Conversation) -> Unit,
    onRenameConversation: (Conversation, String) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onToggleArchive: (Conversation) -> Unit,
    onMoveToFolder: (Conversation, String?) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var deleteFolderTarget by remember { mutableStateOf<Folder?>(null) }
    var renamingConv by remember { mutableStateOf<Conversation?>(null) }
    var movingConv by remember { mutableStateOf<Conversation?>(null) }

    val filtered = remember(conversations, selectedFolderId, showArchived) {
        conversations.filter { c ->
            c.archived == showArchived && (selectedFolderId == null || c.folderId == selectedFolderId)
        }
    }
    val pinned = remember(filtered) { filtered.filter { it.pinned } }
    val regular = remember(filtered) { filtered.filter { !it.pinned } }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomaLogoMark(size = 30.dp)
                Column {
                    Text(strings.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(strings.slogan, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onNewChat) {
                Icon(Icons.Outlined.Add, contentDescription = strings.newChat)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(strings.searchChatsPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sidebar_search_input")
        )

        // Folders row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedFolderId == null && !showArchived,
                onClick = {
                    selectedFolderId = null
                    showArchived = false
                },
                label = { Text(strings.allChats) }
            )
            folders.forEach { folder ->
                val isSelected = selectedFolderId == folder.id
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedFolderId = if (isSelected) null else folder.id
                        showArchived = false
                    },
                    label = { Text(folder.name) },
                    leadingIcon = { Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = strings.delete,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { deleteFolderTarget = folder }
                            )
                        }
                    } else null
                )
            }
            FilterChip(
                selected = showArchived,
                onClick = { showArchived = !showArchived },
                label = { Text(strings.archivedChats) }
            )
            IconButton(onClick = { showCreateFolderDialog = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.CreateNewFolder, contentDescription = strings.newFolder, modifier = Modifier.size(18.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = strings.sidebarEmptyLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            if (pinned.isNotEmpty()) {
                item {
                    Text(
                        strings.pinnedChats,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                items(pinned, key = { "pin_${it.id}" }) { conv ->
                    SidebarConversationRow(
                        conversation = conv,
                        isActive = conv.id == activeConversationId,
                        isGenerating = conv.id in generatingConversationIds,
                        isRtl = strings.isRtl,
                        onSelect = { onSelectConversation(conv) },
                        onRename = { renamingConv = conv },
                        onTogglePin = { onTogglePin(conv) },
                        onToggleArchive = { onToggleArchive(conv) },
                        onMoveToFolder = { movingConv = conv },
                        onDelete = { onDeleteConversation(conv.id) }
                    )
                }
            }
            if (regular.isNotEmpty()) {
                item {
                    Text(
                        if (showArchived) strings.archivedChats else strings.recentChats,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                items(regular, key = { it.id }) { conv ->
                    SidebarConversationRow(
                        conversation = conv,
                        isActive = conv.id == activeConversationId,
                        isGenerating = conv.id in generatingConversationIds,
                        isRtl = strings.isRtl,
                        onSelect = { onSelectConversation(conv) },
                        onRename = { renamingConv = conv },
                        onTogglePin = { onTogglePin(conv) },
                        onToggleArchive = { onToggleArchive(conv) },
                        onMoveToFolder = { movingConv = conv },
                        onDelete = { onDeleteConversation(conv.id) }
                    )
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        var fName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text(strings.newFolder) },
            text = {
                OutlinedTextField(
                    value = fName,
                    onValueChange = { fName = it },
                    label = { Text(strings.folderName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateFolder(fName)
                    showCreateFolderDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    renamingConv?.let { target ->
        var titleDraft by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingConv = null },
            title = { Text(strings.rename) },
            text = {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameConversation(target, titleDraft)
                    renamingConv = null
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renamingConv = null }) { Text(strings.cancel) }
            }
        )
    }

    movingConv?.let { target ->
        AlertDialog(
            onDismissRequest = { movingConv = null },
            title = { Text(strings.moveToFolder) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onMoveToFolder(target, null)
                        movingConv = null
                    }) { Text(strings.allChats) }
                    folders.forEach { folder ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                onMoveToFolder(target, folder.id)
                                movingConv = null
                            }) { Text(folder.name) }
                            IconButton(onClick = { onDeleteFolder(folder.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = strings.delete, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingConv = null }) { Text(strings.close) }
            }
        )
    }
    deleteFolderTarget?.let { targetFolder ->
        AlertDialog(
            onDismissRequest = { deleteFolderTarget = null },
            title = { Text(strings.delete) },
            text = { Text(targetFolder.name) },
            confirmButton = {
                TextButton(onClick = {
                    if (selectedFolderId == targetFolder.id) selectedFolderId = null
                    onDeleteFolder(targetFolder.id)
                    deleteFolderTarget = null
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SidebarConversationRow(
    conversation: Conversation,
    isActive: Boolean,
    isGenerating: Boolean = false,
    isRtl: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onMoveToFolder: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    val updatedLabel = remember(conversation.updatedAt, isRtl) {
        val fmt = SimpleDateFormat("MMM d • HH:mm", if (isRtl) Locale.forLanguageTag("fa") else Locale.US)
        fmt.format(Date(conversation.updatedAt))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        border = if (isActive) HomaGlassDefaults.glassBorderStroke(accentTint = MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("sidebar_conv_${conversation.id}")
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(8.dp))
            } else if (conversation.pinned) {
                Icon(
                    Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = conversation.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        textDirection = TextDirection.Content
                    ),
                    color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        conversation.modelId?.takeIf { it.isNotBlank() }?.let {
                            append(it)
                            append(" • ")
                        }
                        append(updatedLabel)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isGenerating) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(14.dp),
                    strokeWidth = 2.dp
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = strings.rename,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.rename) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (conversation.pinned) strings.unpin else strings.pin) },
                        leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                        onClick = { menuExpanded = false; onTogglePin() }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.moveToFolder) },
                        leadingIcon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
                        onClick = { menuExpanded = false; onMoveToFolder() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (conversation.archived) strings.restore else strings.archive) },
                        leadingIcon = {
                            Icon(
                                if (conversation.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = null
                            )
                        },
                        onClick = { menuExpanded = false; onToggleArchive() }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}
