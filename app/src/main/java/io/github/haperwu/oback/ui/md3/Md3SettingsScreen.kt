package io.github.haperwu.oback.ui.md3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.haperwu.oback.BuildConfig
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObTheme
import io.github.haperwu.oback.ui.LaunchAppField
import io.github.haperwu.oback.ui.rememberBackupActions
import io.github.haperwu.oback.ui.ObSettingsState
import io.github.haperwu.oback.ui.PickerStyle
import io.github.haperwu.oback.ui.identityLabels
import kotlin.math.roundToInt

/**
 * MD3（Material You）风格的设置界面。
 *
 * 与 Miuix 版共用 [ObSettingsState]，内容完全一致，只有视觉层不同。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Md3SettingsScreen(state: ObSettingsState) {
    val actionLabels = stringArrayResource(R.array.action_labels).toList()
    val backup = rememberBackupActions(state)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.config_title)) },
                actions = {
                    TextButton(onClick = { state.resetDefaults() }) {
                        Text(stringResource(R.string.about_reset))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(bottom = 24.dp)
        ) {
            // ---------------------------------------------------- 外观
            SectionTitle(stringResource(R.string.section_appearance))
            ThemeRow(
                current = state.themeStyle,
                onSelected = state::updateThemeStyle
            )

            // ---------------------------------------------------- 总开关
            SectionTitle(stringResource(R.string.section_switch))
            SwitchRow(
                title = stringResource(R.string.label_enabled),
                summary = stringResource(R.string.hint_enabled),
                checked = state.enabled,
                onCheckedChange = state::updateEnabled
            )

            // ---------------------------------------------------- 动作
            SectionTitle(stringResource(R.string.section_action))
            DropdownRow(
                title = stringResource(R.string.label_action_tap),
                summary = stringResource(R.string.hint_action_tap),
                items = actionLabels,
                selectedIndex = state.actionTap,
                onSelected = state::updateActionTap
            )
            if (state.actionTap == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdTap, state::updateCmdTap)
                IdentityRow(
                    selected = state.cmdIdentityTap,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_TAP, it) }
                )
            }
            if (state.actionTap == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchTapPkg,
                    style = PickerStyle.MD3,
                    onSelected = state::updateLaunchTap
                )
            }
            DropdownRow(
                title = stringResource(R.string.label_action_double_tap),
                summary = stringResource(R.string.hint_action_double_tap),
                items = actionLabels,
                selectedIndex = state.actionDoubleTap,
                onSelected = state::updateActionDoubleTap
            )
            if (state.actionDoubleTap == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdDoubleTap, state::updateCmdDoubleTap)
                IdentityRow(
                    selected = state.cmdIdentityDoubleTap,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_DOUBLE_TAP, it) }
                )
            }
            if (state.actionDoubleTap == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchDoubleTapPkg,
                    style = PickerStyle.MD3,
                    onSelected = state::updateLaunchDoubleTap
                )
            }
            DropdownRow(
                title = stringResource(R.string.label_action_press),
                summary = stringResource(R.string.hint_action_press),
                items = actionLabels,
                selectedIndex = state.actionPress,
                onSelected = state::updateActionPress
            )
            if (state.actionPress == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdPress, state::updateCmdPress)
                IdentityRow(
                    selected = state.cmdIdentityPress,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_PRESS, it) }
                )
            }
            if (state.actionPress == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchPressPkg,
                    style = PickerStyle.MD3,
                    onSelected = state::updateLaunchPress
                )
            }
            DropdownRow(
                title = stringResource(R.string.label_action_long_press),
                summary = stringResource(R.string.hint_action_long_press),
                items = actionLabels,
                selectedIndex = state.actionLongPress,
                onSelected = state::updateActionLongPress
            )
            if (state.actionLongPress == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdLongPress, state::updateCmdLongPress)
                IdentityRow(
                    selected = state.cmdIdentityLongPress,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_LONG_PRESS, it) }
                )
            }
            if (state.actionLongPress == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchLongPressPkg,
                    style = PickerStyle.MD3,
                    onSelected = state::updateLaunchLongPress
                )
            }

            // ---------------------------------------------------- 参数
            SectionTitle(stringResource(R.string.section_parameter))
            SliderRow(
                title = stringResource(R.string.label_double_tap_interval),
                summary = stringResource(R.string.hint_double_tap_interval),
                value = state.doubleTapInterval,
                valueRange = 100f..600f,
                steps = 9,
                valueText = stringResource(R.string.value_millis, state.doubleTapInterval),
                onPreview = state::previewDoubleTapInterval,
                onCommit = { state.commitDoubleTapInterval(state.doubleTapInterval) }
            )
            SliderRow(
                title = stringResource(R.string.label_press_threshold),
                summary = stringResource(R.string.hint_press_threshold),
                value = state.pressThreshold,
                valueRange = 80f..500f,
                steps = 20,
                valueText = stringResource(R.string.value_millis, state.pressThreshold),
                onPreview = state::previewPressThreshold,
                onCommit = { state.commitPressThreshold(state.pressThreshold) }
            )
            SliderRow(
                title = stringResource(R.string.label_band_padding),
                summary = stringResource(R.string.hint_band_padding),
                value = state.bandPadding,
                valueRange = 0f..24f,
                steps = 11,
                valueText = stringResource(R.string.value_dp, state.bandPadding),
                onPreview = state::previewBandPadding,
                onCommit = { state.commitBandPadding(state.bandPadding) }
            )

            // ---------------------------------------------------- 触摸区大小
            SectionTitle(stringResource(R.string.section_touch_region))
            SliderRow(
                title = stringResource(R.string.label_touch_region_width),
                summary = stringResource(R.string.hint_touch_region_width),
                value = state.touchRegionWidthPx,
                valueRange = 0f..1200f,
                steps = 59,
                valueText = if (state.touchRegionWidthPx == 0) {
                    stringResource(R.string.value_auto)
                } else {
                    stringResource(R.string.value_px, state.touchRegionWidthPx)
                },
                onPreview = { state.updateTouchRegionWidthPx(it) },
                onCommit = { state.updateTouchRegionWidthPx(state.touchRegionWidthPx) }
            )
            SliderRow(
                title = stringResource(R.string.label_touch_region_height),
                summary = stringResource(R.string.hint_touch_region_height),
                value = state.touchRegionHeightPx,
                valueRange = 0f..600f,
                steps = 29,
                valueText = if (state.touchRegionHeightPx == 0) {
                    stringResource(R.string.value_auto)
                } else {
                    stringResource(R.string.value_px, state.touchRegionHeightPx)
                },
                onPreview = { state.updateTouchRegionHeightPx(it) },
                onCommit = { state.updateTouchRegionHeightPx(state.touchRegionHeightPx) }
            )
            SwitchRow(
                title = stringResource(R.string.label_touch_region_overlay),
                summary = stringResource(R.string.hint_touch_region_overlay),
                checked = state.touchRegionOverlay,
                onCheckedChange = { state.updateTouchRegionOverlay(it) }
            )

            // ---------------------------------------------------- 其他
            SectionTitle(stringResource(R.string.section_other))
            SwitchRow(
                title = stringResource(R.string.label_vibrate),
                summary = stringResource(R.string.hint_vibrate),
                checked = state.vibrate,
                onCheckedChange = state::updateVibrate
            )
            SwitchRow(
                title = stringResource(R.string.label_anti_misfire),
                summary = stringResource(R.string.hint_anti_misfire),
                checked = state.antiMisfire,
                onCheckedChange = state::updateAntiMisfire
            )
            SwitchRow(
                title = stringResource(R.string.label_prevent_touch_through),
                summary = stringResource(R.string.hint_prevent_touch_through),
                checked = state.preventTouchThrough,
                onCheckedChange = state::updatePreventTouchThrough
            )
            SwitchRow(
                title = stringResource(R.string.label_ripple),
                summary = stringResource(R.string.hint_ripple),
                checked = state.rippleEnabled,
                onCheckedChange = state::updateRippleEnabled
            )
            SwitchRow(
                title = stringResource(R.string.label_log),
                summary = stringResource(R.string.hint_log),
                checked = state.logEnabled,
                onCheckedChange = state::updateLogEnabled
            )
            SwitchRow(
                title = stringResource(R.string.label_keep_alive),
                summary = stringResource(R.string.hint_keep_alive),
                checked = state.keepAliveEnabled,
                onCheckedChange = state::updateKeepAliveEnabled
            )
            if (state.keepAliveNeeded) {
                HintRow(
                    text = stringResource(
                        if (state.keepAliveRunning) R.string.keepalive_status_running
                        else R.string.keepalive_status_stopped
                    )
                )
            }

            // ---------------------------------------------------- 隐藏桌面图标
            SectionTitle(stringResource(R.string.section_hide_icons))
            SwitchRow(
                title = stringResource(R.string.label_hide_icon),
                summary = stringResource(R.string.hint_hide_icon),
                checked = state.hideIconEnabled,
                onCheckedChange = state::updateHideIconEnabled
            )

            // ---------------------------------------------------- 备份与还原
            SectionTitle(stringResource(R.string.section_backup))
            ActionRow(
                title = stringResource(R.string.label_backup_export),
                summary = stringResource(R.string.hint_backup_export),
                buttonText = stringResource(R.string.action_export),
                onClick = backup.export
            )
            ActionRow(
                title = stringResource(R.string.label_backup_import),
                summary = stringResource(R.string.hint_backup_import),
                buttonText = stringResource(R.string.action_import),
                onClick = backup.import
            )

            // ---------------------------------------------------- 关于
            SectionTitle(stringResource(R.string.section_about))
            ListItem(
                headlineContent = {
                    Text(
                        stringResource(
                            R.string.about_version,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        )
                    )
                },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.about_scope))
                        Text(stringResource(R.string.about_note))
                    }
                }
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
    )
}

/**
 * 「界面风格」行：左侧图标 + 标题 + 副标题 + 右侧当前值（点击展开下拉）。
 *
 * 参考 coloros-mod / ColorOS 设置里的统一样式行。
 */
@Composable
private fun ThemeRow(current: Int, onSelected: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val labels = listOf(
        stringResource(R.string.theme_md3),
        stringResource(R.string.theme_miuix)
    )
    val index = if (current == ObTheme.STYLE_MIUIX) 1 else 0

    ListItem(
        leadingContent = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_style_theme),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        headlineContent = { Text(stringResource(R.string.label_theme_style)) },
        supportingContent = { Text(stringResource(R.string.hint_theme_style)) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = labels[index],
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    labels.forEachIndexed { itemIndex, label ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                expanded = false
                                onSelected(itemIndex)
                            }
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable { expanded = true }
    )
}

/** 「自定义 Shell」动作的命令输入框。 */
@Composable
private fun CommandField(value: String, onValueChange: (String) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(R.string.label_custom_command)) },
            supportingText = { Text(stringResource(R.string.hint_custom_warning)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 「自定义 Shell」的执行身份下拉。 */
@Composable
private fun IdentityRow(selected: Int, onSelected: (Int) -> Unit) {
    DropdownRow(
        title = stringResource(R.string.label_cmd_identity),
        summary = stringResource(R.string.hint_cmd_identity),
        items = identityLabels(),
        selectedIndex = selected,
        onSelected = onSelected
    )
}

/** 带一个按钮的操作行（备份 / 还原）。 */
@Composable
private fun ActionRow(
    title: String,
    summary: String,
    buttonText: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = {
            TextButton(onClick = onClick) { Text(buttonText) }
        }
    )
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}

/** 状态提示行（例如保活服务是否在运行）。 */
@Composable
private fun HintRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

@Composable
private fun DropdownRow(
    title: String,
    summary: String,
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = items.getOrElse(safeIndex) { "" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    items.forEachIndexed { index, label ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                expanded = false
                                onSelected(index)
                            }
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable { expanded = true }
    )
}

@Composable
private fun SliderRow(
    title: String,
    summary: String,
    value: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueText: String,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit
) {
    ListItem(
        headlineContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title)
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        supportingContent = {
            Column {
                Text(summary)
                Slider(
                    value = value.toFloat().coerceIn(valueRange.start, valueRange.endInclusive),
                    onValueChange = { onPreview(it.roundToInt()) },
                    onValueChangeFinished = onCommit,
                    valueRange = valueRange,
                    steps = steps,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    )
}
