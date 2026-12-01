package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalStrings
import com.example.core.model.AccentPreset
import com.example.core.model.ApiProtocol
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.FontScalePreset
import com.example.core.model.ThemeMode
import com.example.core.model.UiDensity
import com.example.core.security.VaultState
import com.example.ui.StarterPersonas
import com.example.ui.components.HomaLogoMark
import com.example.ui.theme.HomaGlassDefaults
import com.example.ui.theme.LocalHomaSpacing
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    vaultState: VaultState,
    connectionsCount: Int,
    modelsCount: Int,
    conversationsCount: Int,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSetVaultPassphrase: (String) -> Unit,
    onLockVaultNow: () -> Unit,
    onRemoveVaultPassphrase: suspend (String) -> Boolean,
    onExportConversationsJson: suspend () -> String,
    onImportConversationsJson: (String) -> Unit,
    onExportSettingsJson: suspend () -> String,
    onImportSettingsJson: (String) -> Unit,
    onClearApiKeys: () -> Unit,
    onClearAllData: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val spacing = LocalHomaSpacing.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSetPassphraseDialog by remember { mutableStateOf(false) }
    var showRemovePassphraseDialog by remember { mutableStateOf(false) }
    var showClearKeysConfirm by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var pendingExportKind by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val kind = pendingExportKind
        pendingExportKind = null
        if (uri != null && kind != null) {
            scope.launch {
                try {
                    val json = if (kind == "conversations") onExportConversationsJson() else onExportSettingsJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                    onNotify(if (strings.isRtl) "فایل خروجی با موفقیت ذخیره شد." else "Exported successfully.")
                } catch (e: Exception) {
                    onNotify(e.message ?: "Export failed")
                }
            }
        }
    }

    val importConvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    }
                    if (!raw.isNullOrBlank()) {
                        onImportConversationsJson(raw)
                    } else {
                        onNotify("Import failed: empty or unreadable file")
                    }
                } catch (e: Exception) {
                    onNotify("Import failed: ${e.message ?: "unreadable file"}")
                }
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    }
                    if (!raw.isNullOrBlank()) {
                        onImportSettingsJson(raw)
                    } else {
                        onNotify("Import failed: empty or unreadable file")
                    }
                } catch (e: Exception) {
                    onNotify("Import failed: ${e.message ?: "unreadable file"}")
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing)
        ) {
            Text(strings.settingsTitle, style = MaterialTheme.typography.headlineSmall)

            // 1. General
            SettingsSectionCard(strings.settingsGeneral) {
                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = settings.language == AppLanguage.PERSIAN,
                        onClick = { onUpdateSettings { it.copy(language = AppLanguage.PERSIAN) } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("lang_persian_button")
                    ) { Text(strings.persianLabel) }
                    SegmentedButton(
                        selected = settings.language == AppLanguage.ENGLISH,
                        onClick = { onUpdateSettings { it.copy(language = AppLanguage.ENGLISH) } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("lang_english_button")
                    ) { Text(strings.englishLabel) }
                }

                SettingsSwitchRow(
                    title = strings.streamByDefaultLabel,
                    checked = settings.streamResponses,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(streamResponses = c) } }
                )
                SettingsSwitchRow(
                    title = strings.autoTitleLabel,
                    checked = settings.autoGenerateTitles,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoGenerateTitles = c) } }
                )
                SettingsSwitchRow(
                    title = strings.openLastChatLabel,
                    checked = settings.openLastConversationOnStartup,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(openLastConversationOnStartup = c) } }
                )
            }

            // 2. Appearance
            SettingsSectionCard(strings.settingsAppearance) {
                Text(strings.themeModeLabel, style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(ThemeMode.DARK to strings.themeDark, ThemeMode.LIGHT to strings.themeLight, ThemeMode.SYSTEM to strings.themeSystem)
                    modes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, modes.size)
                        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }

                Text(strings.accentColorLabel, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val isSelected = settings.accentPreset == preset
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.RadioButton) {
                                    onUpdateSettings { it.copy(accentPreset = preset) }
                                }
                                .semantics {
                                    contentDescription = preset.id
                                    selected = isSelected
                                }
                                .testTag("accent_preset_${preset.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.primaryHex))
                                    .then(
                                        if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(strings.fontSizeLabel, style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val scales = listOf(
                        FontScalePreset.SMALL to strings.fontSmall,
                        FontScalePreset.MEDIUM to strings.fontMedium,
                        FontScalePreset.LARGE to strings.fontLarge
                    )
                    scales.forEachIndexed { idx, (preset, label) ->
                        SegmentedButton(
                            selected = settings.fontScale == preset,
                            onClick = { onUpdateSettings { it.copy(fontScale = preset) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, scales.size)
                        ) { Text(label) }
                    }
                }

                Text(strings.densityLabel, style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val densities = listOf(
                        UiDensity.COMFORTABLE to strings.densityComfortable,
                        UiDensity.COMPACT to strings.densityCompact
                    )
                    densities.forEachIndexed { idx, (d, label) ->
                        SegmentedButton(
                            selected = settings.density == d,
                            onClick = { onUpdateSettings { it.copy(density = d) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, densities.size)
                        ) { Text(label) }
                    }
                }
            }

            // 3. Personalization
            SettingsSectionCard(strings.settingsPersonalization) {
                OutlinedTextField(
                    value = settings.globalSystemPrompt,
                    onValueChange = { v -> onUpdateSettings { it.copy(globalSystemPrompt = v) } },
                    label = { Text(strings.globalSystemPromptLabel) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(strings.personasTitle, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StarterPersonas.forEach { persona ->
                        FilterChip(
                            selected = settings.globalSystemPrompt == persona.prompt,
                            onClick = { onUpdateSettings { it.copy(globalSystemPrompt = persona.prompt) } },
                            label = { Text(if (strings.isRtl) persona.nameFa else persona.nameEn) }
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.preferredResponseLanguage,
                    onValueChange = { v -> onUpdateSettings { it.copy(preferredResponseLanguage = v) } },
                    label = { Text(strings.preferredLanguageLabel) },
                    placeholder = { Text(if (strings.isRtl) "مثلاً: فارسی یا English" else "e.g., Persian, English") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(strings.responseStyleLabel, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val styles = listOf(
                        "balanced" to strings.styleBalanced,
                        "concise" to strings.styleConcise,
                        "detailed" to strings.styleDetailed,
                        "technical" to strings.styleTechnical
                    )
                    styles.forEach { (id, label) ->
                        FilterChip(
                            selected = settings.responseStyle == id,
                            onClick = { onUpdateSettings { it.copy(responseStyle = id) } },
                            label = { Text(label) }
                        )
                    }
                }

                TextButton(onClick = {
                    onUpdateSettings {
                        it.copy(
                            globalSystemPrompt = "",
                            preferredResponseLanguage = "",
                            responseStyle = "balanced"
                        )
                    }
                }) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.resetPersonalization)
                }
            }

            // 4. Privacy & Vault
            SettingsSectionCard(strings.settingsPrivacyVault) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (vaultState) {
                            VaultState.Unlocked -> Icons.Outlined.LockOpen
                            VaultState.Locked -> Icons.Outlined.Lock
                            VaultState.KeystoreOnly -> Icons.Outlined.Shield
                        },
                        contentDescription = null,
                        tint = if (vaultState == VaultState.Unlocked) StatusSuccess else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.vaultStatusTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = when (vaultState) {
                                VaultState.Unlocked -> strings.vaultUnlockedStatus
                                VaultState.Locked -> strings.vaultLockedStatus
                                VaultState.KeystoreOnly -> strings.vaultKeystoreOnlyStatus
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!settings.vaultPassphraseEnabled) {
                        OutlinedButton(onClick = { showSetPassphraseDialog = true }) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.vaultSetPassphrase)
                        }
                    } else {
                        OutlinedButton(onClick = onLockVaultNow) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.vaultLockNow)
                        }
                        OutlinedButton(onClick = { showRemovePassphraseDialog = true }) {
                            Text(strings.vaultRemovePassphrase)
                        }
                    }
                }

                Text(
                    text = strings.vaultSecurityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = strings.storageStatsLabel.format(connectionsCount, modelsCount, conversationsCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        pendingExportKind = "conversations"
                        exportLauncher.launch("homa_conversations.json")
                    }) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportConversationsBtn)
                    }
                    OutlinedButton(onClick = {
                        importConvLauncher.launch(arrayOf("application/json", "*/*"))
                    }) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importConversationsBtn)
                    }
                    OutlinedButton(onClick = {
                        pendingExportKind = "settings"
                        exportLauncher.launch("homa_settings.json")
                    }) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportSettingsBtn)
                    }
                    OutlinedButton(onClick = {
                        importSettingsLauncher.launch(arrayOf("application/json", "*/*"))
                    }) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importSettingsBtn)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showClearKeysConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusWarning)
                    ) {
                        Icon(Icons.Outlined.KeyOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.clearApiKeysBtn)
                    }
                    OutlinedButton(
                        onClick = { showClearAllConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
                    ) {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.clearAllDataBtn)
                    }
                }
            }

            // 5. About
            SettingsSectionCard(strings.settingsAbout) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomaLogoMark(size = 48.dp)
                    Column {
                        Text(strings.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${strings.slogan} • ${strings.aboutVersionLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(strings.aboutDescription, style = MaterialTheme.typography.bodySmall)
                Text(strings.aboutProtocolsTitle, style = MaterialTheme.typography.labelLarge)
                ApiProtocol.entries.forEach { p ->
                    Text("• ${strings.protocolLabel(p)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(strings.aboutLimitationsTitle, style = MaterialTheme.typography.labelLarge)
                Text(
                    strings.aboutLimitationsBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSetPassphraseDialog) {
        var pass1 by remember { mutableStateOf("") }
        var pass2 by remember { mutableStateOf("") }
        var mismatch by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showSetPassphraseDialog = false },
            title = { Text(strings.vaultSetPassphrase) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pass1,
                        onValueChange = { pass1 = it; mismatch = false },
                        label = { Text(strings.vaultPassphraseInput) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass2,
                        onValueChange = { pass2 = it; mismatch = false },
                        label = { Text(strings.vaultConfirmPassphrase) },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = mismatch,
                        supportingText = if (mismatch) ({ Text(strings.vaultMismatchPassphrase) }) else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pass1.isNotEmpty() && pass1 == pass2) {
                            onSetVaultPassphrase(pass1)
                            showSetPassphraseDialog = false
                        } else {
                            mismatch = true
                        }
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showSetPassphraseDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showRemovePassphraseDialog) {
        var currentPass by remember { mutableStateOf("") }
        var wrongPass by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showRemovePassphraseDialog = false },
            title = { Text(strings.vaultRemovePassphrase) },
            text = {
                OutlinedTextField(
                    value = currentPass,
                    onValueChange = { currentPass = it; wrongPass = false },
                    label = { Text(strings.vaultPassphraseInput) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = wrongPass,
                    supportingText = if (wrongPass) ({ Text(strings.vaultWrongPassphrase) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        if (onRemoveVaultPassphrase(currentPass)) {
                            showRemovePassphraseDialog = false
                        } else {
                            wrongPass = true
                        }
                    }
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePassphraseDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showClearKeysConfirm) {
        AlertDialog(
            onDismissRequest = { showClearKeysConfirm = false },
            title = { Text(strings.clearApiKeysBtn) },
            text = { Text(strings.clearApiKeysConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    onClearApiKeys()
                    showClearKeysConfirm = false
                }) { Text(strings.confirm, color = StatusError) }
            },
            dismissButton = {
                TextButton(onClick = { showClearKeysConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text(strings.clearAllDataBtn) },
            text = { Text(strings.clearAllDataConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    onClearAllData()
                    showClearAllConfirm = false
                }) { Text(strings.confirm, color = StatusError) }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val spacing = LocalHomaSpacing.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = HomaGlassDefaults.glassContainerColor(),
        border = HomaGlassDefaults.glassBorderStroke(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.cardSpacing)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
