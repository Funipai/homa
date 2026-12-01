package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.core.i18n.HomaStrings
import com.example.core.i18n.LocalStrings
import com.example.core.model.AgentConfig
import com.example.core.model.AgentStep
import com.example.core.model.AgentStepKind
import com.example.core.model.AgentStepStatus
import com.example.core.model.AgentToolType
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun AgenticModeSwitcher(
    agenticEnabled: Boolean,
    onSelectAgentic: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    GlassSurface(
        shape = RoundedCornerShape(999.dp),
        alphaBoost = 0.04f,
        modifier = modifier.testTag("workspace_mode_switcher")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ModeSegmentPill(
                label = strings.chatModeLabel,
                icon = null,
                selected = !agenticEnabled,
                onClick = { onSelectAgentic(false) },
                modifier = Modifier.testTag("mode_chat_pill")
            )
            ModeSegmentPill(
                label = strings.agenticModeLabel,
                icon = Icons.Outlined.Bolt,
                selected = agenticEnabled,
                onClick = { onSelectAgentic(true) },
                modifier = Modifier.testTag("mode_agentic_pill")
            )
        }
    }
}

@Composable
private fun ModeSegmentPill(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
        label = "mode_pill_bg"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun AgenticTimelineCard(
    steps: List<AgentStep>,
    isRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var expanded by remember(isRunning) { mutableStateOf(isRunning) }

    val runningStep = steps.lastOrNull { it.status == AgentStepStatus.RUNNING }
    val headerLabel = when {
        isRunning && runningStep != null -> runningStep.title
        isRunning -> strings.agenticRunning
        else -> strings.agenticStepsCompleted.format(steps.size)
    }

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        alphaBoost = 0.02f,
        accentTint = if (isRunning) MaterialTheme.colorScheme.primary else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("agentic_timeline_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    steps.forEach { step ->
                        AgentStepRow(step = step)
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentStepRow(step: AgentStep) {
    var showDetail by remember { mutableStateOf(false) }
    val icon = when (step.kind) {
        AgentStepKind.PLAN -> Icons.Outlined.Psychology
        AgentStepKind.TOOL_CALL -> when (step.toolName?.lowercase()) {
            "web_search" -> Icons.Outlined.TravelExplore
            "fetch_webpage" -> Icons.Outlined.Language
            "calculate" -> Icons.Outlined.Calculate
            "current_datetime" -> Icons.Outlined.Schedule
            "search_chat_memory" -> Icons.Outlined.History
            "phone_list_apps" -> Icons.Outlined.Apps
            "phone_open_app" -> Icons.AutoMirrored.Outlined.OpenInNew
            "phone_screen_state" -> Icons.Outlined.Visibility
            "phone_tap" -> Icons.Outlined.TouchApp
            "phone_type_text" -> Icons.Outlined.Keyboard
            "phone_scroll" -> Icons.Outlined.SwapVert
            "phone_global_action", "phone_wait" -> Icons.Outlined.PhoneAndroid
            else -> Icons.Outlined.Bolt
        }
        AgentStepKind.OBSERVATION -> Icons.Outlined.AutoAwesome
        AgentStepKind.FINAL -> Icons.Outlined.CheckCircle
    }
    val statusColor = when (step.status) {
        AgentStepStatus.RUNNING -> MaterialTheme.colorScheme.primary
        AgentStepStatus.DONE -> StatusSuccess
        AgentStepStatus.FAILED -> StatusError
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f))
            .clickable(enabled = step.output.isNotBlank() || !step.toolInput.isNullOrBlank()) {
                showDetail = !showDetail
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = step.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (step.durationMs != null) {
                Text(
                    text = "${step.durationMs}ms",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (step.status) {
                AgentStepStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp)
                AgentStepStatus.DONE -> Icon(Icons.Outlined.Check, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(13.dp))
                AgentStepStatus.FAILED -> Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StatusError, modifier = Modifier.size(13.dp))
            }
        }
        if (!step.toolInput.isNullOrBlank()) {
            Text(
                text = step.toolInput,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (showDetail) 4 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showDetail && step.output.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Text(
                text = step.output.take(700),
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgenticWorkspaceHero(
    agentConfig: AgentConfig,
    isAutomationServiceEnabled: Boolean = false,
    onRequestEnableAutomation: () -> Unit = {},
    onToggleTool: (AgentToolType) -> Unit,
    onOpenConfig: () -> Unit,
    onPickGoal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("agentic_workspace_hero"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassSurface(
            shape = RoundedCornerShape(18.dp),
            accentTint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = strings.agenticToolsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                        modifier = Modifier.clickable { onOpenConfig() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(
                                text = strings.agenticMaxStepsLabel.format(agentConfig.maxSteps),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                Text(
                    text = strings.agenticTagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentToolType.entries.forEach { tool ->
                        val enabled = tool in agentConfig.enabledTools
                        FilterChip(
                            selected = enabled,
                            onClick = { onToggleTool(tool) },
                            label = { Text(toolLabel(tool, strings), style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    imageVector = toolIcon(tool),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("tool_chip_${tool.id}")
                        )
                    }
                }

                if (AgentToolType.DEVICE_AUTOMATION in agentConfig.enabledTools) {
                    AutomationStatusStrip(
                        isEnabled = isAutomationServiceEnabled,
                        onEnableClick = onRequestEnableAutomation,
                        modifier = Modifier.testTag("hero_automation_status_strip")
                    )
                }
            }
        }

        val agentStarters = if (strings.isRtl) {
            listOf(
                "تلگرام را باز کن و به مخاطب مورد نظرم سلام بفرست",
                "تنظیمات وای‌فای گوشی را باز کن و وضعیتش را بررسی کن",
                "آخرین خبرهای مهم هوش مصنوعی امروز را جستجو کن و خلاصه بده"
            )
        } else {
            listOf(
                "Open Telegram and send a hello message to my contact",
                "Open Wi-Fi settings on this phone and inspect its state",
                "Search the web for today's top AI engineering news and summarize"
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            agentStarters.forEachIndexed { idx, prompt ->
                GlassSurface(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickGoal(prompt) }
                        .testTag("agentic_starter_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (idx <= 1) Icons.Outlined.PhoneAndroid else Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AutomationStatusStrip(
    isEnabled: Boolean,
    onEnableClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val tint = if (isEnabled) StatusSuccess else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isEnabled) Icons.Outlined.CheckCircle else Icons.Outlined.AccessibilityNew,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isEnabled) strings.automationActiveLabel else strings.automationNeedsPermissionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (!isEnabled) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onEnableClick() }
                        .testTag("enable_automation_button")
                ) {
                    Text(
                        text = strings.automationEnableAction,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            shape = RoundedCornerShape(22.dp),
            alphaBoost = 0.15f,
            accentTint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .testTag("accessibility_disclosure_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccessibilityNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Text(
                        text = strings.automationDisclosureTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = strings.automationDisclosureBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("automation_disclosure_cancel")
                    ) {
                        Text(strings.cancel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("automation_disclosure_confirm")
                    ) {
                        Text(strings.automationDisclosureContinue)
                    }
                }
            }
        }
    }
}

@Composable
fun AgenticConfigDialog(
    agentConfig: AgentConfig,
    isAutomationServiceEnabled: Boolean = false,
    onRequestEnableAutomation: () -> Unit = {},
    onSetEnabled: (Boolean) -> Unit,
    onToggleTool: (AgentToolType) -> Unit,
    onSetMaxSteps: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            shape = RoundedCornerShape(22.dp),
            alphaBoost = 0.14f,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("agentic_config_sheet")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.agenticModeLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = strings.close)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.agenticTagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = agentConfig.enabled,
                        onCheckedChange = onSetEnabled,
                        modifier = Modifier.testTag("agentic_dialog_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(strings.agenticMaxStepsLabel.format(agentConfig.maxSteps), style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = agentConfig.maxSteps.toFloat(),
                    onValueChange = { onSetMaxSteps(it.toInt().coerceIn(1, 20)) },
                    valueRange = 1f..20f,
                    steps = 18
                )

                Text(strings.agenticToolsTitle, style = MaterialTheme.typography.labelLarge)
                AgentToolType.entries.forEach { tool ->
                    val enabled = tool in agentConfig.enabledTools
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTool(tool) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = toolIcon(tool),
                                contentDescription = null,
                                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = toolLabel(tool, strings),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = enabled, onCheckedChange = { onToggleTool(tool) })
                        }
                    }
                }

                if (AgentToolType.DEVICE_AUTOMATION in agentConfig.enabledTools) {
                    AutomationStatusStrip(
                        isEnabled = isAutomationServiceEnabled,
                        onEnableClick = onRequestEnableAutomation,
                        modifier = Modifier.testTag("dialog_automation_status_strip")
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.close)
                    }
                }
            }
        }
    }
}

private fun toolLabel(tool: AgentToolType, strings: HomaStrings): String = when (tool) {
    AgentToolType.WEB_SEARCH -> strings.toolWebSearch
    AgentToolType.FETCH_WEBPAGE -> strings.toolFetchWebpage
    AgentToolType.CALCULATOR -> strings.toolCalculator
    AgentToolType.DATETIME -> strings.toolDateTime
    AgentToolType.CHAT_MEMORY -> strings.toolChatMemory
    AgentToolType.DEVICE_AUTOMATION -> strings.toolDeviceAutomation
}

private fun toolIcon(tool: AgentToolType): ImageVector = when (tool) {
    AgentToolType.WEB_SEARCH -> Icons.Outlined.TravelExplore
    AgentToolType.FETCH_WEBPAGE -> Icons.Outlined.Language
    AgentToolType.CALCULATOR -> Icons.Outlined.Calculate
    AgentToolType.DATETIME -> Icons.Outlined.Schedule
    AgentToolType.CHAT_MEMORY -> Icons.Outlined.History
    AgentToolType.DEVICE_AUTOMATION -> Icons.Outlined.PhoneAndroid
}
