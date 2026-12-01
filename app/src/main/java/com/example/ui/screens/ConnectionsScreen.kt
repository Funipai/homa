package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalStrings
import com.example.core.model.ApiProtocol
import com.example.core.model.AuthMethod
import com.example.core.model.ConnectionConfig
import com.example.core.model.ConnectionTestStatus
import com.example.core.model.CustomHeader
import com.example.core.model.ModelConfig
import com.example.core.network.ConnectionTestResult
import com.example.core.network.EndpointResolver
import com.example.core.network.ModelDiscoveryResult
import androidx.compose.ui.graphics.Color
import com.example.ui.components.MiniBadge
import com.example.ui.theme.HomaGlassDefaults
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHomaSpacing
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun ConnectionsScreen(
    connections: List<ConnectionConfig>,
    testingConnectionId: String?,
    discoveringConnectionId: String?,
    lastTestResult: Pair<String, ConnectionTestResult>?,
    decryptKeyForEdit: (ConnectionConfig) -> String,
    onSaveConnection: (ConnectionConfig, String?, List<ModelConfig>) -> Unit,
    onDuplicateConnection: (ConnectionConfig) -> Unit,
    onToggleEnabled: (ConnectionConfig) -> Unit,
    onDeleteConnection: (String) -> Unit,
    onTestConnection: (ConnectionConfig, String?, Boolean) -> Unit,
    onClearTestResult: (String?) -> Unit = {},
    onDiscoverModels: (ConnectionConfig) -> Unit,
    onFetchDraftModels: suspend (ConnectionConfig, String) -> ModelDiscoveryResult,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    var editingConnection by remember { mutableStateOf<ConnectionConfig?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var deleteConfirmTarget by remember { mutableStateOf<ConnectionConfig?>(null) }

    if (editingConnection != null || isCreatingNew) {
        val initial = remember(editingConnection?.id, isCreatingNew) {
            editingConnection ?: ConnectionConfig(
                name = "",
                baseUrl = "",
                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
                authMethod = AuthMethod.BEARER_TOKEN
            )
        }
        val initialPlainKey = remember(editingConnection?.id) {
            if (editingConnection != null) decryptKeyForEdit(editingConnection!!) else ""
        }
        ConnectionEditorScreen(
            initial = initial,
            initialPlainKey = initialPlainKey,
            isNew = isCreatingNew,
            isTesting = testingConnectionId == initial.id,
            testResult = if (lastTestResult?.first == initial.id) lastTestResult.second else null,
            onSave = { updated, plainKey, discovered ->
                onSaveConnection(updated, plainKey, discovered)
                onClearTestResult(initial.id)
                editingConnection = null
                isCreatingNew = false
            },
            onTest = { draft, plainKey ->
                onTestConnection(draft, plainKey, false)
            },
            onFetchModels = onFetchDraftModels,
            onClose = {
                onClearTestResult(initial.id)
                editingConnection = null
                isCreatingNew = false
            }
        )
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isCreatingNew = true },
                modifier = Modifier.testTag("add_connection_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = strings.addConnection)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxSize()
                    .padding(horizontal = spacing.screenPadding)
            ) {
                Spacer(Modifier.height(spacing.cardSpacing))
                Text(
                    text = strings.connectionsTitle,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = strings.connectionsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(spacing.cardSpacing))

                if (connections.isEmpty()) {
                    EmptyConnectionsCard(onCreate = { isCreatingNew = true })
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing)
                    ) {
                        items(connections, key = { it.id }) { conn ->
                            ConnectionCard(
                                connection = conn,
                                isTesting = testingConnectionId == conn.id,
                                isDiscovering = discoveringConnectionId == conn.id,
                                liveTestResult = if (lastTestResult?.first == conn.id) lastTestResult.second else null,
                                onEdit = { editingConnection = conn },
                                onDuplicate = { onDuplicateConnection(conn) },
                                onToggleEnabled = { onToggleEnabled(conn) },
                                onTest = { onTestConnection(conn, null, true) },
                                onDiscoverModels = { onDiscoverModels(conn) },
                                onDelete = { deleteConfirmTarget = conn }
                            )
                        }
                    }
                }
            }
        }
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = { Text(strings.delete) },
            text = { Text("${target.name} (${target.baseUrl})") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteConnection(target.id)
                    deleteConfirmTarget = null
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun EmptyConnectionsCard(onCreate: () -> Unit) {
    val strings = LocalStrings.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = HomaGlassDefaults.glassContainerColor(),
        border = HomaGlassDefaults.glassBorderStroke(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Hub,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = strings.noConnectionsTitle,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = strings.noConnectionsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onCreate,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_add_connection_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.addConnectionAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionCard(
    connection: ConnectionConfig,
    isTesting: Boolean,
    isDiscovering: Boolean,
    liveTestResult: ConnectionTestResult?,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleEnabled: () -> Unit,
    onTest: () -> Unit,
    onDiscoverModels: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    val statusColor = when (connection.lastTestStatus) {
        ConnectionTestStatus.SUCCESS -> StatusSuccess
        ConnectionTestStatus.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
        ConnectionTestStatus.RATE_LIMITED -> StatusWarning
        else -> StatusError
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = HomaGlassDefaults.glassContainerColor(),
        border = HomaGlassDefaults.glassBorderStroke(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("connection_card_${connection.id}")
    ) {
        Column(
            modifier = Modifier.padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = connection.name.ifBlank { connection.baseUrl },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (connection.providerLabel.isNotBlank()) {
                            MiniBadge(connection.providerLabel)
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = connection.baseUrl,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = connection.enabled,
                    onCheckedChange = { onToggleEnabled() }
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniBadge(strings.protocolLabel(connection.protocol))
                MiniBadge(strings.authMethodLabel(connection.authMethod))
                if (connection.defaultModelId.isNotBlank()) {
                    MiniBadge(connection.defaultModelId)
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = buildString {
                            append(strings.testStatusLabel(connection.lastTestStatus))
                            connection.lastTestHttpCode?.let { append(" • $it") }
                            connection.lastTestLatencyMs?.let { append(" • ${it}ms") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (connection.lastTestMessage.isNotBlank() || liveTestResult != null) {
                val msg = liveTestResult?.detailMessage ?: connection.lastTestMessage
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connection.lastTestStatus == ConnectionTestStatus.SUCCESS) {
                        StatusSuccess
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    modifier = Modifier.height(40.dp)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTesting) strings.testingConnection else strings.testConnection, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onDiscoverModels,
                    enabled = !isDiscovering,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    if (isDiscovering) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isDiscovering) strings.fetchingModels else strings.fetchModels,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = strings.editConnection)
                }

                var cardMenuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { cardMenuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = strings.editConnection)
                    }
                    DropdownMenu(
                        expanded = cardMenuOpen,
                        onDismissRequest = { cardMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.duplicate) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                            onClick = {
                                cardMenuOpen = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                cardMenuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConnectionEditorScreen(
    initial: ConnectionConfig,
    initialPlainKey: String,
    isNew: Boolean,
    isTesting: Boolean,
    testResult: ConnectionTestResult?,
    onSave: (ConnectionConfig, String?, List<ModelConfig>) -> Unit,
    onTest: (ConnectionConfig, String?) -> Unit,
    onFetchModels: suspend (ConnectionConfig, String) -> ModelDiscoveryResult,
    onClose: () -> Unit
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }

    var name by remember { mutableStateOf(initial.name) }
    var providerLabel by remember { mutableStateOf(initial.providerLabel) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initialPlainKey) }
    var keyCleared by remember { mutableStateOf(false) }
    var revealKey by remember { mutableStateOf(false) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var authMethod by remember { mutableStateOf(initial.authMethod) }
    var authHeaderName by remember { mutableStateOf(initial.authHeaderName) }
    var authQueryParamName by remember { mutableStateOf(initial.authQueryParamName) }
    var defaultModelId by remember { mutableStateOf(initial.defaultModelId) }
    var defaultModelDisplayName by remember { mutableStateOf(initial.defaultModelDisplayName) }
    var customEndpointPath by remember { mutableStateOf(initial.customEndpointPath) }
    var customModelsPath by remember { mutableStateOf(initial.customModelsEndpointPath) }
    var apiVersion by remember { mutableStateOf(initial.apiVersion) }
    var description by remember { mutableStateOf(initial.description) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var headers by remember { mutableStateOf(initial.customHeaders) }
    var paramsJson by remember { mutableStateOf(initial.customParametersJson.ifBlank { "{}" }) }

    var discoveredModels by remember { mutableStateOf<List<ModelConfig>>(emptyList()) }
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var hasAttemptedFetch by remember { mutableStateOf(false) }
    var lastFetchSignature by remember { mutableStateOf<String?>(null) }
    var showAllDiscovered by remember { mutableStateOf(false) }

    var showImportHeadersDialog by remember { mutableStateOf(false) }
    var protocolMenuExpanded by remember { mutableStateOf(false) }
    var authMenuExpanded by remember { mutableStateOf(false) }
    var userTouchedProtocol by remember { mutableStateOf(!isNew) }
    var userTouchedAuth by remember { mutableStateOf(!isNew) }

    val urlError = remember(baseUrl) {
        if (baseUrl.isBlank()) null else EndpointResolver.validateBaseUrl(baseUrl)
    }
    val jsonError = remember(paramsJson) { EndpointResolver.validateJsonObject(paramsJson) }

    LaunchedEffect(baseUrl, apiKey) {
        if (isNew && (!userTouchedProtocol || !userTouchedAuth)) {
            val inferred = EndpointResolver.inferProviderDefaults(baseUrl, apiKey)
            if (inferred != null) {
                if (!userTouchedProtocol) protocol = inferred.first
                if (!userTouchedAuth) authMethod = inferred.second
            }
        }
    }

    fun buildDraft(): ConnectionConfig {
        val normalizedBase = EndpointResolver.normalizeBaseUrl(baseUrl).ifEmpty { baseUrl.trim() }
        val fallbackHostName = try {
            Uri.parse(normalizedBase).host?.takeIf { it.isNotBlank() } ?: normalizedBase
        } catch (_: Exception) {
            normalizedBase
        }
        return initial.copy(
            name = name.trim().ifEmpty { providerLabel.trim().ifEmpty { fallbackHostName } },
            providerLabel = providerLabel.trim(),
            baseUrl = normalizedBase,
            protocol = protocol,
            authMethod = authMethod,
            authHeaderName = authHeaderName.trim().ifEmpty { "Authorization" },
            authQueryParamName = authQueryParamName.trim().ifEmpty { "key" },
            defaultModelId = defaultModelId.trim(),
            defaultModelDisplayName = defaultModelDisplayName.trim(),
            customEndpointPath = customEndpointPath.trim(),
            customModelsEndpointPath = customModelsPath.trim(),
            apiVersion = apiVersion.trim(),
            customHeaders = headers,
            customParametersJson = paramsJson.trim().ifEmpty { "{}" },
            description = description.trim(),
            enabled = enabled
        )
    }

    val resolvedPreview = remember(baseUrl, protocol, customEndpointPath, defaultModelId, authMethod, authQueryParamName) {
        if (baseUrl.isBlank()) "" else {
            EndpointResolver.resolveChatEndpoint(
                connection = buildDraft(),
                modelId = defaultModelId.ifBlank { "{model}" },
                streaming = false,
                plainApiKey = if (apiKey.isNotEmpty()) "***" else ""
            ).redactedUrl
        }
    }

    // Parse quick numeric params from paramsJson without discarding unknown keys
    val parsedJsonObj = remember(paramsJson) {
        try { JSONObject(paramsJson.ifBlank { "{}" }) } catch (_: Exception) { null }
    }
    val tempValue = parsedJsonObj?.optDouble("temperature", 0.7)?.toFloat()?.coerceIn(0f, 2f) ?: 0.7f
    val topPValue = parsedJsonObj?.optDouble("top_p", 1.0)?.toFloat()?.coerceIn(0f, 1f) ?: 1.0f
    var maxTokensText by remember(paramsJson) {
        mutableStateOf(
            parsedJsonObj?.optInt("max_tokens", 0)?.takeIf { it > 0 }?.toString()
                ?: parsedJsonObj?.optInt("max_output_tokens", 0)?.takeIf { it > 0 }?.toString()
                ?: ""
        )
    }

    fun updateJsonField(key: String, value: Any?) {
        val obj = try { JSONObject(paramsJson.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
        if (value == null) obj.remove(key) else obj.put(key, value)
        paramsJson = obj.toString(2)
    }

    val fetchTriggerKey = remember(
        baseUrl,
        apiKey,
        protocol,
        authMethod,
        customModelsPath,
        authHeaderName,
        authQueryParamName,
        headers
    ) {
        "${baseUrl.trim()}|${protocol.name}|${authMethod.name}|${apiKey.trim()}|${customModelsPath.trim()}|${authHeaderName.trim()}|${authQueryParamName.trim()}|${headers.hashCode()}"
    }

    suspend fun runModelFetch(force: Boolean) {
        val cleanUrl = baseUrl.trim()
        val cleanKey = apiKey.trim()
        if (cleanUrl.isEmpty() || EndpointResolver.validateBaseUrl(cleanUrl) != null) return
        if (authMethod != AuthMethod.NONE && cleanKey.isEmpty()) return
        if (!force && fetchTriggerKey == lastFetchSignature) return

        isFetchingModels = true
        fetchError = null
        val draft = buildDraft()
        when (val res = onFetchModels(draft, cleanKey)) {
            is ModelDiscoveryResult.Success -> {
                res.adaptedConnection?.let { adapted ->
                    if (adapted.baseUrl.isNotBlank()) baseUrl = adapted.baseUrl
                    protocol = adapted.protocol
                    authMethod = adapted.authMethod
                    authHeaderName = adapted.authHeaderName
                    authQueryParamName = adapted.authQueryParamName
                    headers = adapted.customHeaders
                    if (adapted.customModelsEndpointPath.isNotBlank()) {
                        customModelsPath = adapted.customModelsEndpointPath
                    }
                }
                lastFetchSignature = fetchTriggerKey
                hasAttemptedFetch = true
                discoveredModels = res.models
                if (res.models.isNotEmpty()) {
                    if (defaultModelId.isBlank()) {
                        defaultModelId = res.models.first().modelId
                        defaultModelDisplayName = res.models.first().displayName
                    } else if (defaultModelDisplayName.isBlank()) {
                        res.models.firstOrNull { it.modelId == defaultModelId }?.let { matched ->
                            defaultModelDisplayName = matched.displayName
                        }
                    }
                }
            }
            is ModelDiscoveryResult.Failure -> {
                lastFetchSignature = fetchTriggerKey
                hasAttemptedFetch = true
                fetchError = res.message
            }
        }
        isFetchingModels = false
    }

    LaunchedEffect(testResult) {
        val adapted = testResult?.adaptedConnection ?: return@LaunchedEffect
        if (adapted.baseUrl.isNotBlank()) baseUrl = adapted.baseUrl
        protocol = adapted.protocol
        authMethod = adapted.authMethod
        authHeaderName = adapted.authHeaderName
        authQueryParamName = adapted.authQueryParamName
        headers = adapted.customHeaders
    }

    LaunchedEffect(fetchTriggerKey) {
        val cleanUrl = baseUrl.trim()
        val cleanKey = apiKey.trim()
        val canAutoFetch = cleanUrl.isNotEmpty() &&
            EndpointResolver.validateBaseUrl(cleanUrl) == null &&
            (authMethod == AuthMethod.NONE || cleanKey.isNotEmpty())
        if (!canAutoFetch) return@LaunchedEffect
        delay(650)
        runModelFetch(force = false)
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) strings.addConnection else strings.editConnection) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val baseDraft = buildDraft()
                            val draft = if (testResult != null) {
                                baseDraft.copy(
                                    lastTestStatus = testResult.status,
                                    lastTestHttpCode = testResult.httpCode,
                                    lastTestLatencyMs = testResult.latencyMs,
                                    lastTestMessage = testResult.detailMessage,
                                    lastTestedAt = System.currentTimeMillis()
                                )
                            } else {
                                baseDraft
                            }
                            val keyArg = when {
                                keyCleared && apiKey.isEmpty() -> ""
                                apiKey != initialPlainKey -> apiKey
                                isNew -> apiKey
                                else -> null
                            }
                            onSave(draft, keyArg, discoveredModels)
                        },
                        enabled = baseUrl.isNotBlank() && urlError == null && jsonError == null,
                        modifier = Modifier.testTag("save_connection_button")
                    ) {
                        Text(strings.save, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.screenPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing)
            ) {
                // Optional editable starter templates
                if (isNew) {
                    Text(strings.optionalTemplatesTitle, style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                name = ""
                                providerLabel = ""
                                baseUrl = ""
                                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
                                authMethod = AuthMethod.BEARER_TOKEN
                                customEndpointPath = ""
                                userTouchedProtocol = false
                                userTouchedAuth = false
                            },
                            label = { Text(strings.templateCustomUniversal) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (name.isBlank()) name = "OpenAI-Compatible"
                                baseUrl = "https://api.openai.com"
                                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
                                authMethod = AuthMethod.BEARER_TOKEN
                                customEndpointPath = "/v1/chat/completions"
                                defaultModelId = "gpt-4o-mini"
                                userTouchedProtocol = true
                                userTouchedAuth = true
                            },
                            label = { Text(strings.templateOpenAiCompat) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (name.isBlank()) name = "Anthropic"
                                baseUrl = "https://api.anthropic.com"
                                protocol = ApiProtocol.ANTHROPIC_MESSAGES
                                authMethod = AuthMethod.X_API_KEY
                                customEndpointPath = "/v1/messages"
                                apiVersion = "2023-06-01"
                                defaultModelId = "claude-3-7-sonnet-latest"
                                userTouchedProtocol = true
                                userTouchedAuth = true
                            },
                            label = { Text(strings.templateAnthropic) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (name.isBlank()) name = "Google Gemini"
                                baseUrl = "https://generativelanguage.googleapis.com"
                                protocol = ApiProtocol.GOOGLE_GEMINI
                                authMethod = AuthMethod.QUERY_PARAM
                                authQueryParamName = "key"
                                customEndpointPath = ""
                                defaultModelId = "gemini-2.5-flash"
                                userTouchedProtocol = true
                                userTouchedAuth = true
                            },
                            label = { Text(strings.templateGemini) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (name.isBlank()) name = "Local Gateway"
                                baseUrl = "http://127.0.0.1:11434"
                                protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
                                authMethod = AuthMethod.NONE
                                customEndpointPath = "/v1/chat/completions"
                                defaultModelId = "llama3.2"
                                userTouchedProtocol = true
                                userTouchedAuth = true
                            },
                            label = { Text(strings.templateLocalGateway) }
                        )
                    }
                }

                // Identity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings.connectionName) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("conn_name_input")
                    )
                    OutlinedTextField(
                        value = providerLabel,
                        onValueChange = { providerLabel = it },
                        label = { Text(strings.providerLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Base URL (LTR text direction while preserving RTL label alignment)
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text(strings.baseUrl) },
                    placeholder = { Text(strings.baseUrlHint) },
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conn_base_url_input")
                )

                // Protocol Dropdown
                ExposedDropdownMenuBox(
                    expanded = protocolMenuExpanded,
                    onExpandedChange = { protocolMenuExpanded = !protocolMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = strings.protocolLabel(protocol),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.protocol) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = protocolMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = protocolMenuExpanded,
                        onDismissRequest = { protocolMenuExpanded = false }
                    ) {
                        ApiProtocol.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(strings.protocolLabel(item)) },
                                onClick = {
                                    protocol = item
                                    userTouchedProtocol = true
                                    protocolMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Auth Method Dropdown + API Key
                ExposedDropdownMenuBox(
                    expanded = authMenuExpanded,
                    onExpandedChange = { authMenuExpanded = !authMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = strings.authMethodLabel(authMethod),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.authMethod) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = authMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = authMenuExpanded,
                        onDismissRequest = { authMenuExpanded = false }
                    ) {
                        AuthMethod.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(strings.authMethodLabel(item)) },
                                onClick = {
                                    authMethod = item
                                    userTouchedAuth = true
                                    authMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (authMethod == AuthMethod.CUSTOM_HEADER) {
                    OutlinedTextField(
                        value = authHeaderName,
                        onValueChange = { authHeaderName = it },
                        label = { Text(strings.customAuthHeaderName) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (authMethod == AuthMethod.QUERY_PARAM) {
                    OutlinedTextField(
                        value = authQueryParamName,
                        onValueChange = { authQueryParamName = it },
                        label = { Text(strings.customAuthQueryParamName) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (authMethod != AuthMethod.NONE) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            keyCleared = false
                        },
                        label = { Text(strings.apiKey) },
                        placeholder = { Text(strings.apiKeyHint) },
                        visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(onClick = { revealKey = !revealKey }) {
                                    Icon(
                                        imageVector = if (revealKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (revealKey) strings.hideKey else strings.revealKey
                                    )
                                }
                                if (apiKey.isNotEmpty()) {
                                    IconButton(onClick = {
                                        apiKey = ""
                                        keyCleared = true
                                    }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = strings.clearKey)
                                    }
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("conn_api_key_input")
                    )
                }

                // Available Models Auto-Discovery & Selection
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = HomaGlassDefaults.glassContainerColor(),
                    border = HomaGlassDefaults.glassBorderStroke(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("available_models_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.availableModelsTitle,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            OutlinedButton(
                                onClick = { scope.launch { runModelFetch(force = true) } },
                                enabled = !isFetchingModels && baseUrl.isNotBlank() && urlError == null && (authMethod == AuthMethod.NONE || apiKey.isNotBlank()),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("editor_fetch_models_button")
                            ) {
                                if (isFetchingModels) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isFetchingModels) strings.fetchingModels else strings.fetchModelsNow,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        when {
                            isFetchingModels -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = strings.fetchingModels,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            fetchError != null -> {
                                Text(
                                    text = fetchError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    modifier = Modifier.testTag("editor_fetch_error")
                                )
                            }
                            discoveredModels.isNotEmpty() -> {
                                Text(
                                    text = strings.selectDiscoveredModelHint.format(discoveredModels.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusSuccess
                                )
                                val visibleModels = if (showAllDiscovered || discoveredModels.size <= 24) {
                                    discoveredModels
                                } else {
                                    discoveredModels.take(24)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    visibleModels.forEach { m ->
                                        val selected = defaultModelId.trim() == m.modelId
                                        val labelText = if (m.displayName.isNotBlank() && m.displayName != m.modelId) {
                                            "${m.displayName} (${m.modelId})"
                                        } else {
                                            m.modelId
                                        }
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                defaultModelId = m.modelId
                                                defaultModelDisplayName = m.displayName
                                            },
                                            leadingIcon = if (selected) {
                                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            label = {
                                                Text(
                                                    text = labelText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            modifier = Modifier.testTag("discovered_model_${m.modelId}")
                                        )
                                    }
                                }
                                if (discoveredModels.size > 24) {
                                    TextButton(onClick = { showAllDiscovered = !showAllDiscovered }) {
                                        Text(if (showAllDiscovered) strings.showLess else "${strings.showMore} (${discoveredModels.size})")
                                    }
                                }
                            }
                            hasAttemptedFetch -> {
                                Text(
                                    text = strings.noModelsReturned,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            else -> {
                                Text(
                                    text = strings.autoFetchHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Model ID & Display Name (editable manually or populated from discovered model)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = defaultModelId,
                                onValueChange = { defaultModelId = it },
                                label = { Text(strings.defaultModelId) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    textDirection = TextDirection.Ltr
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("conn_model_id_input")
                            )
                            OutlinedTextField(
                                value = defaultModelDisplayName,
                                onValueChange = { defaultModelDisplayName = it },
                                label = { Text(strings.defaultModelDisplayName) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Custom Endpoint Paths & Version
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customEndpointPath,
                        onValueChange = { customEndpointPath = it },
                        label = { Text(strings.customEndpointPath) },
                        placeholder = { Text(protocol.defaultChatPath) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customModelsPath,
                            onValueChange = { customModelsPath = it },
                            label = { Text(strings.customModelsPath) },
                            placeholder = { Text(protocol.defaultModelsPath) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                textDirection = TextDirection.Ltr
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = apiVersion,
                            onValueChange = { apiVersion = it },
                            label = { Text(strings.apiVersion) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                textDirection = TextDirection.Ltr
                            ),
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }

                if (resolvedPreview.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(strings.resolvedEndpointPreview, style = MaterialTheme.typography.labelSmall)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = resolvedPreview,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Custom HTTP Headers
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = HomaGlassDefaults.glassContainerColor(),
                    border = HomaGlassDefaults.glassBorderStroke()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.customHeaders, style = MaterialTheme.typography.titleSmall)
                            Row {
                                TextButton(onClick = { showImportHeadersDialog = true }) {
                                    Text(strings.importHeadersJson)
                                }
                                TextButton(onClick = {
                                    headers = headers + CustomHeader(name = "", value = "", enabled = true)
                                }) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.addHeader)
                                }
                            }
                        }
                        headers.forEachIndexed { idx, h ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Switch(
                                    checked = h.enabled,
                                    onCheckedChange = { checked ->
                                        headers = headers.toMutableList().also {
                                            it[idx] = h.copy(enabled = checked)
                                        }
                                    }
                                )
                                OutlinedTextField(
                                    value = h.name,
                                    onValueChange = { v ->
                                        headers = headers.toMutableList().also { it[idx] = h.copy(name = v) }
                                    },
                                    placeholder = { Text(strings.headerName) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = h.value,
                                    onValueChange = { v ->
                                        headers = headers.toMutableList().also { it[idx] = h.copy(value = v) }
                                    },
                                    placeholder = { Text(strings.headerValue) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    headers = headers.filterNot { it.id == h.id }
                                }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = strings.delete)
                                }
                            }
                        }
                    }
                }

                // Quick Parameters + Raw JSON Parameters
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = HomaGlassDefaults.glassContainerColor(),
                    border = HomaGlassDefaults.glassBorderStroke()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(strings.quickParams, style = MaterialTheme.typography.titleSmall)
                        Text("${strings.temperature}: ${String.format(Locale.US, "%.2f", tempValue)}", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = tempValue,
                            onValueChange = { v -> updateJsonField("temperature", ((v * 100.0).roundToInt() / 100.0)) },
                            valueRange = 0f..2f
                        )
                        Text("${strings.topP}: ${String.format(Locale.US, "%.2f", topPValue)}", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = topPValue,
                            onValueChange = { v -> updateJsonField("top_p", ((v * 100.0).roundToInt() / 100.0)) },
                            valueRange = 0f..1f
                        )
                        OutlinedTextField(
                            value = maxTokensText,
                            onValueChange = { txt ->
                                maxTokensText = txt.filter { it.isDigit() }
                                val num = maxTokensText.toIntOrNull()
                                updateJsonField("max_tokens", num)
                            },
                            label = { Text(strings.maxTokens) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = paramsJson,
                            onValueChange = { paramsJson = it },
                            label = { Text(strings.customParametersJson) },
                            isError = jsonError != null,
                            supportingText = {
                                Text(
                                    text = if (jsonError == null) strings.jsonValid else strings.jsonInvalid.format(jsonError),
                                    color = if (jsonError == null) StatusSuccess else StatusError
                                )
                            },
                            minLines = 4,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                textDirection = TextDirection.Ltr
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.connectionDescription) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Test Connection Button & Diagnostics Card
                Button(
                    onClick = { onTest(buildDraft(), apiKey) },
                    enabled = !isTesting && baseUrl.isNotBlank() && urlError == null && jsonError == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("editor_test_connection_button")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Outlined.NetworkCheck, contentDescription = null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isTesting) strings.testingConnection else strings.testConnection)
                }

                if (testResult != null) {
                    TestDiagnosticsCard(testResult)
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showImportHeadersDialog) {
        var jsonText by remember { mutableStateOf("{\n  \"X-Title\": \"HOMA\"\n}") }
        var parseErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showImportHeadersDialog = false },
            title = { Text(strings.importHeadersJson) },
            text = {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = {
                        jsonText = it
                        parseErr = null
                    },
                    isError = parseErr != null,
                    supportingText = parseErr?.let { e -> { Text(e) } },
                    minLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val obj = JSONObject(jsonText)
                        val imported = buildList {
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                add(CustomHeader(name = k, value = obj.get(k).toString(), enabled = true))
                            }
                        }
                        headers = headers + imported
                        showImportHeadersDialog = false
                    } catch (e: Exception) {
                        parseErr = e.message
                    }
                }) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportHeadersDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun TestDiagnosticsCard(result: ConnectionTestResult) {
    val isOk = result.status == ConnectionTestStatus.SUCCESS
    val tint = if (isOk) StatusSuccess else StatusError

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isOk) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = tint
                )
                Text(
                    text = buildString {
                        append(result.status.name)
                        result.httpCode?.let { append(" • HTTP $it") }
                        append(" • ${result.latencyMs}ms")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = tint
                )
            }
            Text(result.detailMessage, style = MaterialTheme.typography.bodySmall)
            if (result.troubleshootingHint.isNotBlank()) {
                Text(
                    text = result.troubleshootingHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "Endpoint: ${result.resolvedEndpoint} | Config:${result.configValid} Reachable:${result.endpointReachable} Auth:${result.authValid} Model:${result.modelResponded}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
