package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalStrings
import com.example.core.model.CapabilityState
import com.example.core.model.ConnectionConfig
import com.example.core.model.ModelConfig
import com.example.core.network.EndpointResolver
import androidx.compose.ui.graphics.Color
import com.example.ui.components.MiniBadge
import com.example.ui.theme.HomaGlassDefaults
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHomaSpacing
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import java.util.UUID

private enum class ModelFilterTab { ALL, FAVORITES, RECENT, VISION }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelsScreen(
    connections: List<ConnectionConfig>,
    models: List<ModelConfig>,
    discoveringConnectionId: String?,
    onDiscoverModels: (ConnectionConfig) -> Unit,
    onSaveModel: (ModelConfig) -> Unit,
    onToggleFavorite: (ModelConfig) -> Unit,
    onSetDefault: (ModelConfig) -> Unit,
    onDeleteModel: (String) -> Unit,
    onSelectForChat: (connectionId: String, modelId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(ModelFilterTab.ALL) }
    var filterConnId by remember { mutableStateOf<String?>(null) }
    var editingModel by remember { mutableStateOf<ModelConfig?>(null) }
    var isAddingManual by remember { mutableStateOf(false) }

    val connMap = remember(connections) { connections.associateBy { it.id } }

    if (editingModel != null || isAddingManual) {
        val defaultConnId = editingModel?.connectionId ?: connections.firstOrNull()?.id.orEmpty()
        ModelEditorScreen(
            initial = editingModel ?: ModelConfig(
                id = UUID.randomUUID().toString(),
                connectionId = defaultConnId,
                modelId = "",
                displayName = "",
                isManuallyAdded = true
            ),
            connections = connections,
            isNew = isAddingManual,
            onSave = { saved ->
                onSaveModel(saved)
                editingModel = null
                isAddingManual = false
            },
            onClose = {
                editingModel = null
                isAddingManual = false
            }
        )
        return
    }

    val filtered = remember(models, query, filterTab, filterConnId) {
        models.filter { m ->
            (filterConnId == null || m.connectionId == filterConnId) &&
                when (filterTab) {
                    ModelFilterTab.ALL -> true
                    ModelFilterTab.FAVORITES -> m.isFavorite
                    ModelFilterTab.RECENT -> m.lastUsedAt != null
                    ModelFilterTab.VISION -> m.vision == CapabilityState.SUPPORTED
                } &&
                (query.isBlank() ||
                    m.modelId.contains(query, ignoreCase = true) ||
                    m.displayName.contains(query, ignoreCase = true))
        }.let { list ->
            if (filterTab == ModelFilterTab.RECENT) list.sortedByDescending { it.lastUsedAt ?: 0L } else list
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (connections.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { isAddingManual = true },
                    modifier = Modifier.testTag("add_model_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = strings.addModelManually)
                }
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
                Spacer(Modifier.height(12.dp))
                Text(strings.modelsTitle, style = MaterialTheme.typography.headlineSmall)
                Text(
                    strings.modelsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.searchModelsPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("models_list")
                ) {
                    item(key = "models_filters_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = filterTab == ModelFilterTab.ALL,
                                    onClick = { filterTab = ModelFilterTab.ALL },
                                    label = { Text(strings.filterAll) }
                                )
                                FilterChip(
                                    selected = filterTab == ModelFilterTab.FAVORITES,
                                    onClick = { filterTab = ModelFilterTab.FAVORITES },
                                    label = { Text(strings.filterFavorites) }
                                )
                                FilterChip(
                                    selected = filterTab == ModelFilterTab.RECENT,
                                    onClick = { filterTab = ModelFilterTab.RECENT },
                                    label = { Text(strings.filterRecent) }
                                )
                                FilterChip(
                                    selected = filterTab == ModelFilterTab.VISION,
                                    onClick = { filterTab = ModelFilterTab.VISION },
                                    label = { Text(strings.filterVision) }
                                )
                            }

                            if (connections.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = filterConnId == null,
                                        onClick = { filterConnId = null },
                                        label = { Text(strings.filterAll) },
                                        modifier = Modifier.testTag("models_filter_conn_all")
                                    )
                                    connections.forEach { conn ->
                                        FilterChip(
                                            selected = filterConnId == conn.id,
                                            onClick = {
                                                filterConnId = if (filterConnId == conn.id) null else conn.id
                                            },
                                            label = {
                                                Text(
                                                    conn.name.ifBlank { conn.baseUrl },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("models_filter_conn_${conn.id}")
                                        )
                                    }
                                }
                            }

                            if (connections.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    connections.forEach { conn ->
                                        val isBusy = discoveringConnectionId == conn.id
                                        OutlinedButton(
                                            onClick = { onDiscoverModels(conn) },
                                            enabled = !isBusy,
                                            modifier = Modifier.height(36.dp)
                                        ) {
                                            if (isBusy) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text("${strings.fetchModels}: ${conn.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "models_empty_card") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = HomaGlassDefaults.glassContainerColor(),
                                border = HomaGlassDefaults.glassBorderStroke(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("models_empty_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(strings.noModelsTitle, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        strings.noModelsSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (connections.isNotEmpty()) {
                                        Button(onClick = { isAddingManual = true }) {
                                            Icon(Icons.Outlined.Add, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.addModelManually)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { model ->
                            val connName = connMap[model.connectionId]?.name ?: "?"
                            ModelCard(
                                model = model,
                                connectionName = connName,
                                onSelectForChat = { onSelectForChat(model.connectionId, model.modelId) },
                                onToggleFavorite = { onToggleFavorite(model) },
                                onSetDefault = { onSetDefault(model) },
                                onEdit = { editingModel = model },
                                onDelete = { onDeleteModel(model.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
    model: ModelConfig,
    connectionName: String,
    onSelectForChat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetDefault: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = HomaGlassDefaults.glassContainerColor(),
        border = HomaGlassDefaults.glassBorderStroke(
            accentTint = if (model.isDefault) MaterialTheme.colorScheme.primary else null
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_card_${model.modelId}")
    ) {
        Column(
            modifier = Modifier.padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = model.displayName.ifBlank { model.modelId },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (model.isDefault) {
                            MiniBadge(strings.defaultBadge)
                        }
                    }
                    Text(
                        text = "$connectionName • ${model.modelId}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (model.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = strings.filterFavorites,
                        tint = if (model.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (model.description.isNotBlank()) {
                Text(
                    text = model.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                model.contextWindow?.let { MiniBadge("Ctx: $it") }
                model.maxOutputTokens?.let { MiniBadge("Max: $it") }
                MiniBadge("${strings.capVision}: ${strings.capabilityLabel(model.vision)}")
                MiniBadge("${strings.capStreaming}: ${strings.capabilityLabel(model.streaming)}")
                if (model.reasoning != CapabilityState.UNKNOWN) {
                    MiniBadge("${strings.capReasoning}: ${strings.capabilityLabel(model.reasoning)}")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onSelectForChat) {
                        Text(strings.navChat)
                    }
                    if (!model.isDefault) {
                        TextButton(onClick = onSetDefault) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.setAsDefault)
                        }
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, contentDescription = strings.editModel)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelEditorScreen(
    initial: ModelConfig,
    connections: List<ConnectionConfig>,
    isNew: Boolean,
    onSave: (ModelConfig) -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalStrings.current
    BackHandler { onClose() }

    var connectionId by remember { mutableStateOf(initial.connectionId) }
    var connDropdown by remember { mutableStateOf(false) }
    var modelId by remember { mutableStateOf(initial.modelId) }
    var displayName by remember { mutableStateOf(initial.displayName) }
    var description by remember { mutableStateOf(initial.description) }
    var contextWindow by remember { mutableStateOf(initial.contextWindow?.toString() ?: "") }
    var maxOutputTokens by remember { mutableStateOf(initial.maxOutputTokens?.toString() ?: "") }
    var vision by remember { mutableStateOf(initial.vision) }
    var fileInput by remember { mutableStateOf(initial.fileInput) }
    var streaming by remember { mutableStateOf(initial.streaming) }
    var toolCalling by remember { mutableStateOf(initial.toolCalling) }
    var reasoning by remember { mutableStateOf(initial.reasoning) }
    var audio by remember { mutableStateOf(initial.audio) }
    var tempSupport by remember { mutableStateOf(initial.temperatureSupport) }
    var additionalParams by remember { mutableStateOf(initial.additionalParamsJson) }

    val jsonErr = remember(additionalParams) { EndpointResolver.validateJsonObject(additionalParams) }
    val selectedConnName = connections.firstOrNull { it.id == connectionId }?.name ?: ""

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) strings.addModelManually else strings.editModel) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.close)
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val cleanId = modelId.trim()
                            onSave(
                                initial.copy(
                                    id = if (isNew) "${connectionId}::$cleanId" else initial.id,
                                    connectionId = connectionId,
                                    modelId = cleanId,
                                    displayName = displayName.trim().ifBlank { cleanId },
                                    description = description.trim(),
                                    contextWindow = contextWindow.toIntOrNull(),
                                    maxOutputTokens = maxOutputTokens.toIntOrNull(),
                                    vision = vision,
                                    fileInput = fileInput,
                                    streaming = streaming,
                                    toolCalling = toolCalling,
                                    reasoning = reasoning,
                                    audio = audio,
                                    temperatureSupport = tempSupport,
                                    additionalParamsJson = additionalParams.trim().ifBlank { "{}" }
                                )
                            )
                        },
                        enabled = connectionId.isNotBlank() && modelId.isNotBlank() && jsonErr == null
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = connDropdown,
                    onExpandedChange = { connDropdown = !connDropdown }
                ) {
                    OutlinedTextField(
                        value = selectedConnName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.associatedConnectionLabel) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = connDropdown) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = connDropdown,
                        onDismissRequest = { connDropdown = false }
                    ) {
                        connections.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c.name) },
                                onClick = {
                                    connectionId = c.id
                                    connDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text(strings.modelIdLabel) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(strings.displayNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = contextWindow,
                        onValueChange = { contextWindow = it.filter { c -> c.isDigit() } },
                        label = { Text(strings.contextWindowLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxOutputTokens,
                        onValueChange = { maxOutputTokens = it.filter { c -> c.isDigit() } },
                        label = { Text(strings.maxOutputTokensLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(strings.capabilitiesTitle, style = MaterialTheme.typography.titleMedium)

                CapabilitySelectorRow(strings.capVision, vision) { vision = it }
                CapabilitySelectorRow(strings.capFiles, fileInput) { fileInput = it }
                CapabilitySelectorRow(strings.capStreaming, streaming) { streaming = it }
                CapabilitySelectorRow(strings.capTools, toolCalling) { toolCalling = it }
                CapabilitySelectorRow(strings.capReasoning, reasoning) { reasoning = it }
                CapabilitySelectorRow(strings.capAudio, audio) { audio = it }
                CapabilitySelectorRow(strings.capTemperature, tempSupport) { tempSupport = it }

                OutlinedTextField(
                    value = additionalParams,
                    onValueChange = { additionalParams = it },
                    label = { Text(strings.customParametersJson) },
                    isError = jsonErr != null,
                    supportingText = {
                        Text(
                            text = if (jsonErr == null) strings.jsonValid else strings.jsonInvalid.format(jsonErr),
                            color = if (jsonErr == null) StatusSuccess else StatusError
                        )
                    },
                    minLines = 3,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.connectionDescription) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CapabilitySelectorRow(
    title: String,
    state: CapabilityState,
    onChange: (CapabilityState) -> Unit
) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val states = listOf(CapabilityState.SUPPORTED, CapabilityState.UNSUPPORTED, CapabilityState.UNKNOWN)
            states.forEachIndexed { idx, cap ->
                SegmentedButton(
                    selected = state == cap,
                    onClick = { onChange(cap) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = states.size)
                ) {
                    Text(strings.capabilityLabel(cap), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
