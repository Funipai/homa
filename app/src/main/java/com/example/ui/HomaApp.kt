package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.i18n.LocalStrings
import com.example.core.security.VaultState
import com.example.ui.components.VaultLockScreen
import com.example.ui.screens.ChatWorkspaceScreen
import com.example.ui.screens.ConnectionsScreen
import com.example.ui.screens.ConversationSidebarContent
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HomaAtmosphericBackdrop
import com.example.ui.theme.HomaGlassDefaults
import com.example.ui.theme.HomaTheme
import kotlinx.coroutines.launch

@Composable
fun HomaApp(
    viewModel: HomaViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val connections by viewModel.connections.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val allConversations by viewModel.allConversations.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currentSection by viewModel.currentSection.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeConversation by viewModel.activeConversation.collectAsStateWithLifecycle()
    val activeThreadState by viewModel.activeThreadState.collectAsStateWithLifecycle()
    val selectedConnectionId by viewModel.selectedConnectionId.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val isProcessingAttachment by viewModel.isProcessingAttachment.collectAsStateWithLifecycle()
    val agentConfig by viewModel.agentConfig.collectAsStateWithLifecycle()
    val isAutomationServiceEnabled by viewModel.isAutomationServiceEnabled.collectAsStateWithLifecycle()
    val generatingConversationIds by viewModel.generatingConversationIds.collectAsStateWithLifecycle()
    val testingConnectionId by viewModel.testingConnectionId.collectAsStateWithLifecycle()
    val discoveringConnectionId by viewModel.discoveringConnectionId.collectAsStateWithLifecycle()
    val lastTestResult by viewModel.lastConnectionTestResult.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAutomationStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    HomaTheme(settings = settings) {
        HomaAtmosphericBackdrop {
            if (vaultState == VaultState.Locked) {
                VaultLockScreen(onUnlock = { pass -> viewModel.unlockVault(pass) })
                return@HomaAtmosphericBackdrop
            }

            val strings = LocalStrings.current
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            var desktopSidebarVisible by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                viewModel.snackbarEvents.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            if (currentSection != MainSection.CHAT) {
                BackHandler {
                    viewModel.navigateTo(MainSection.CHAT)
                }
            }

            if (drawerState.isOpen) {
                BackHandler {
                    scope.launch { drawerState.close() }
                }
            }

            val navItems = listOf(
                Triple(MainSection.CHAT, strings.navChat, Pair(Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline)),
                Triple(MainSection.CONNECTIONS, strings.navConnections, Pair(Icons.Filled.Hub, Icons.Outlined.Hub)),
                Triple(MainSection.MODELS, strings.navModels, Pair(Icons.Filled.Memory, Icons.Outlined.Memory)),
                Triple(MainSection.SETTINGS, strings.navSettings, Pair(Icons.Filled.Settings, Icons.Outlined.Settings))
            )

            val isCurrentConversationGenerating = activeConversationId != null &&
                activeConversationId in generatingConversationIds

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpanded = maxWidth >= 840.dp

                if (isExpanded) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding)
                        ) {
                            NavigationRail(
                                containerColor = HomaGlassDefaults.glassContainerColor(alphaBoost = -0.08f)
                            ) {
                                navItems.forEach { (section, label, icons) ->
                                    val selected = currentSection == section
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(section) },
                                        icon = {
                                            Icon(
                                                if (selected) icons.first else icons.second,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("nav_${section.name.lowercase()}")
                                    )
                                }
                            }
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            AnimatedVisibility(visible = currentSection == MainSection.CHAT && desktopSidebarVisible) {
                                Row {
                                    ConversationSidebarContent(
                                        conversations = conversations,
                                        folders = folders,
                                        activeConversationId = activeConversationId,
                                        generatingConversationIds = generatingConversationIds,
                                        searchQuery = searchQuery,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onNewChat = viewModel::startNewChat,
                                        onSelectConversation = viewModel::selectConversation,
                                        onRenameConversation = viewModel::renameConversation,
                                        onTogglePin = viewModel::togglePinConversation,
                                        onToggleArchive = viewModel::toggleArchiveConversation,
                                        onMoveToFolder = viewModel::moveConversationToFolder,
                                        onDeleteConversation = viewModel::deleteConversation,
                                        onCreateFolder = viewModel::createFolder,
                                        onDeleteFolder = viewModel::deleteFolder,
                                        modifier = Modifier
                                            .width(280.dp)
                                            .background(HomaGlassDefaults.glassContainerColor(alphaBoost = -0.06f))
                                    )
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                when (currentSection) {
                                    MainSection.CHAT -> ChatWorkspaceScreen(
                                        connections = connections,
                                        models = models,
                                        activeConversation = activeConversation,
                                        messages = activeThreadState.messages,
                                        isMessagesLoading = activeThreadState.isLoading,
                                        selectedConnectionId = selectedConnectionId,
                                        selectedModelId = selectedModelId,
                                        pendingAttachments = pendingAttachments,
                                        isProcessingAttachment = isProcessingAttachment,
                                        isGenerating = isCurrentConversationGenerating,
                                        language = settings.language,
                                        agentConfig = agentConfig,
                                        isAutomationServiceEnabled = isAutomationServiceEnabled,
                                        onSetAgenticEnabled = viewModel::setAgenticEnabled,
                                        onToggleAgentTool = viewModel::toggleAgentTool,
                                        onSetAgentMaxSteps = viewModel::setAgentMaxSteps,
                                        onOpenDrawer = { desktopSidebarVisible = !desktopSidebarVisible },
                                        onNewChat = viewModel::startNewChat,
                                        onSelectConnectionAndModel = viewModel::selectConnectionAndModel,
                                        onOpenConnections = { viewModel.navigateTo(MainSection.CONNECTIONS) },
                                        onUpdateConversationSystemPrompt = viewModel::updateConversationSystemPrompt,
                                        onDeleteConversation = viewModel::deleteConversation,
                                        onExportMarkdown = viewModel::buildConversationMarkdown,
                                        onAddImages = viewModel::addImages,
                                        onAddDocuments = viewModel::addDocuments,
                                        onAddVoiceAttachment = viewModel::addVoiceAttachment,
                                        onPasteClipboard = viewModel::pasteFromClipboard,
                                        onRemoveAttachment = viewModel::removePendingAttachment,
                                        onSendMessage = viewModel::sendUserMessage,
                                        onStopGeneration = { activeConversationId?.let(viewModel::stopGeneration) },
                                        onEditMessage = viewModel::editUserMessageAndResend,
                                        onRegenerateMessage = viewModel::regenerateFromAssistantMessage,
                                        onBranchConversation = viewModel::branchConversationAt,
                                        onDeleteMessage = viewModel::deleteMessage,
                                        onNotify = viewModel::notifyMessage
                                    )
                                    MainSection.CONNECTIONS -> ConnectionsScreen(
                                        connections = connections,
                                        testingConnectionId = testingConnectionId,
                                        discoveringConnectionId = discoveringConnectionId,
                                        lastTestResult = lastTestResult,
                                        decryptKeyForEdit = viewModel::decryptConnectionKeyForEdit,
                                        onSaveConnection = viewModel::saveConnection,
                                        onDuplicateConnection = viewModel::duplicateConnection,
                                        onToggleEnabled = viewModel::toggleConnectionEnabled,
                                        onDeleteConnection = viewModel::deleteConnection,
                                        onTestConnection = viewModel::testConnection,
                                        onClearTestResult = viewModel::clearLastConnectionTestResult,
                                        onDiscoverModels = viewModel::discoverModelsForConnection,
                                        onFetchDraftModels = viewModel::fetchDraftModels
                                    )
                                    MainSection.MODELS -> ModelsScreen(
                                        connections = connections,
                                        models = models,
                                        discoveringConnectionId = discoveringConnectionId,
                                        onDiscoverModels = viewModel::discoverModelsForConnection,
                                        onSaveModel = viewModel::saveModel,
                                        onToggleFavorite = viewModel::toggleFavoriteModel,
                                        onSetDefault = viewModel::setDefaultModel,
                                        onDeleteModel = viewModel::deleteModel,
                                        onSelectForChat = { connId, modId ->
                                            viewModel.selectConnectionAndModel(connId, modId)
                                            viewModel.navigateTo(MainSection.CHAT)
                                        }
                                    )
                                    MainSection.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        vaultState = vaultState,
                                        connectionsCount = connections.size,
                                        modelsCount = models.size,
                                        conversationsCount = allConversations.size,
                                        onUpdateSettings = viewModel::updateSettings,
                                        onSetVaultPassphrase = viewModel::setVaultPassphrase,
                                        onLockVaultNow = viewModel::lockVaultNow,
                                        onRemoveVaultPassphrase = viewModel::removeVaultPassphrase,
                                        onExportConversationsJson = viewModel::buildConversationsExportJson,
                                        onImportConversationsJson = viewModel::importConversationsJson,
                                        onExportSettingsJson = viewModel::buildSettingsExportJson,
                                        onImportSettingsJson = viewModel::importSettingsJson,
                                        onClearApiKeys = viewModel::clearAllApiKeys,
                                        onClearAllData = viewModel::clearAllData,
                                        onNotify = viewModel::notifyMessage
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Compact Mobile Layout with Frosted ModalNavigationDrawer + Floating Glass Bottom Dock
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = currentSection == MainSection.CHAT,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = HomaGlassDefaults.glassContainerColor(alphaBoost = 0.14f),
                                modifier = Modifier.width(300.dp)
                            ) {
                                ConversationSidebarContent(
                                    conversations = conversations,
                                    folders = folders,
                                    activeConversationId = activeConversationId,
                                    generatingConversationIds = generatingConversationIds,
                                    searchQuery = searchQuery,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onNewChat = {
                                        viewModel.startNewChat()
                                        scope.launch { drawerState.close() }
                                    },
                                    onSelectConversation = { conv ->
                                        viewModel.selectConversation(conv)
                                        scope.launch { drawerState.close() }
                                    },
                                    onRenameConversation = viewModel::renameConversation,
                                    onTogglePin = viewModel::togglePinConversation,
                                    onToggleArchive = viewModel::toggleArchiveConversation,
                                    onMoveToFolder = viewModel::moveConversationToFolder,
                                    onDeleteConversation = viewModel::deleteConversation,
                                    onCreateFolder = viewModel::createFolder,
                                    onDeleteFolder = viewModel::deleteFolder
                                )
                            }
                        }
                    ) {
                        val density = LocalDensity.current
                        val isImeVisible = WindowInsets.ime.getBottom(density) > WindowInsets.navigationBars.getBottom(density)
                        Scaffold(
                            containerColor = Color.Transparent,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets.safeDrawing,
                            bottomBar = {
                                if (!(currentSection == MainSection.CHAT && isImeVisible)) {
                                    HomaGlassBottomDock(
                                        items = navItems,
                                        currentSection = currentSection,
                                        onSelect = { viewModel.navigateTo(it) }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .consumeWindowInsets(innerPadding)
                            ) {
                                when (currentSection) {
                                    MainSection.CHAT -> ChatWorkspaceScreen(
                                        connections = connections,
                                        models = models,
                                        activeConversation = activeConversation,
                                        messages = activeThreadState.messages,
                                        isMessagesLoading = activeThreadState.isLoading,
                                        selectedConnectionId = selectedConnectionId,
                                        selectedModelId = selectedModelId,
                                        pendingAttachments = pendingAttachments,
                                        isProcessingAttachment = isProcessingAttachment,
                                        isGenerating = isCurrentConversationGenerating,
                                        language = settings.language,
                                        agentConfig = agentConfig,
                                        isAutomationServiceEnabled = isAutomationServiceEnabled,
                                        onSetAgenticEnabled = viewModel::setAgenticEnabled,
                                        onToggleAgentTool = viewModel::toggleAgentTool,
                                        onSetAgentMaxSteps = viewModel::setAgentMaxSteps,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onNewChat = viewModel::startNewChat,
                                        onSelectConnectionAndModel = viewModel::selectConnectionAndModel,
                                        onOpenConnections = { viewModel.navigateTo(MainSection.CONNECTIONS) },
                                        onUpdateConversationSystemPrompt = viewModel::updateConversationSystemPrompt,
                                        onDeleteConversation = viewModel::deleteConversation,
                                        onExportMarkdown = viewModel::buildConversationMarkdown,
                                        onAddImages = viewModel::addImages,
                                        onAddDocuments = viewModel::addDocuments,
                                        onAddVoiceAttachment = viewModel::addVoiceAttachment,
                                        onPasteClipboard = viewModel::pasteFromClipboard,
                                        onRemoveAttachment = viewModel::removePendingAttachment,
                                        onSendMessage = viewModel::sendUserMessage,
                                        onStopGeneration = { activeConversationId?.let(viewModel::stopGeneration) },
                                        onEditMessage = viewModel::editUserMessageAndResend,
                                        onRegenerateMessage = viewModel::regenerateFromAssistantMessage,
                                        onBranchConversation = viewModel::branchConversationAt,
                                        onDeleteMessage = viewModel::deleteMessage,
                                        onNotify = viewModel::notifyMessage
                                    )
                                    MainSection.CONNECTIONS -> ConnectionsScreen(
                                        connections = connections,
                                        testingConnectionId = testingConnectionId,
                                        discoveringConnectionId = discoveringConnectionId,
                                        lastTestResult = lastTestResult,
                                        decryptKeyForEdit = viewModel::decryptConnectionKeyForEdit,
                                        onSaveConnection = viewModel::saveConnection,
                                        onDuplicateConnection = viewModel::duplicateConnection,
                                        onToggleEnabled = viewModel::toggleConnectionEnabled,
                                        onDeleteConnection = viewModel::deleteConnection,
                                        onTestConnection = viewModel::testConnection,
                                        onClearTestResult = viewModel::clearLastConnectionTestResult,
                                        onDiscoverModels = viewModel::discoverModelsForConnection,
                                        onFetchDraftModels = viewModel::fetchDraftModels
                                    )
                                    MainSection.MODELS -> ModelsScreen(
                                        connections = connections,
                                        models = models,
                                        discoveringConnectionId = discoveringConnectionId,
                                        onDiscoverModels = viewModel::discoverModelsForConnection,
                                        onSaveModel = viewModel::saveModel,
                                        onToggleFavorite = viewModel::toggleFavoriteModel,
                                        onSetDefault = viewModel::setDefaultModel,
                                        onDeleteModel = viewModel::deleteModel,
                                        onSelectForChat = { connId, modId ->
                                            viewModel.selectConnectionAndModel(connId, modId)
                                            viewModel.navigateTo(MainSection.CHAT)
                                        }
                                    )
                                    MainSection.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        vaultState = vaultState,
                                        connectionsCount = connections.size,
                                        modelsCount = models.size,
                                        conversationsCount = allConversations.size,
                                        onUpdateSettings = viewModel::updateSettings,
                                        onSetVaultPassphrase = viewModel::setVaultPassphrase,
                                        onLockVaultNow = viewModel::lockVaultNow,
                                        onRemoveVaultPassphrase = viewModel::removeVaultPassphrase,
                                        onExportConversationsJson = viewModel::buildConversationsExportJson,
                                        onImportConversationsJson = viewModel::importConversationsJson,
                                        onExportSettingsJson = viewModel::buildSettingsExportJson,
                                        onImportSettingsJson = viewModel::importSettingsJson,
                                        onClearApiKeys = viewModel::clearAllApiKeys,
                                        onClearAllData = viewModel::clearAllData,
                                        onNotify = viewModel::notifyMessage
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

@Composable
private fun HomaGlassBottomDock(
    items: List<Triple<MainSection, String, Pair<ImageVector, ImageVector>>>,
    currentSection: MainSection,
    onSelect: (MainSection) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            shape = RoundedCornerShape(28.dp),
            alphaBoost = 0.08f,
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (section, label, icons) ->
                    val selected = currentSection == section
                    val pillShape = RoundedCornerShape(22.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .clip(pillShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else Color.Transparent
                            )
                            .clickable { onSelect(section) }
                            .padding(horizontal = 6.dp)
                            .testTag("nav_${section.name.lowercase()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) icons.first else icons.second,
                                contentDescription = label,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
