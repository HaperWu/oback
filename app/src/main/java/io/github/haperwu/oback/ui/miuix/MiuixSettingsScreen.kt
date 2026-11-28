package io.github.haperwu.oback.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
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
import io.github.haperwu.oback.ui.ObSettingsState
import io.github.haperwu.oback.ui.PickerStyle
import io.github.haperwu.oback.ui.identityLabels
import io.github.haperwu.oback.ui.rememberBackupActions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Miuix 风格的设置界面。
 *
 * 与 MD3 版共用 [ObSettingsState]，内容完全一致，只有视觉层不同。
 */
@Composable
fun MiuixSettingsScreen(state: ObSettingsState) {
    val backup = rememberBackupActions(state)
    val actionLabels = stringArrayResource(R.array.action_labels).toList()

    Scaffold(
        topBar = {
            SmallTopAppBar(
                title = stringResource(R.string.config_title),
                actions = {
                    TextButton(
                        text = stringResource(R.string.about_reset),
                        onClick = { state.resetDefaults() }
                    )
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
            SmallTitle(stringResource(R.string.section_appearance))
            OverlayDropdownPreference(
                items = listOf(
                    stringResource(R.string.theme_md3),
                    stringResource(R.string.theme_miuix)
                ),
                selectedIndex = if (state.themeStyle == ObTheme.STYLE_MIUIX) 1 else 0,
                title = stringResource(R.string.label_theme_style),
                summary = stringResource(R.string.hint_theme_style),
                startAction = {
                    Icon(
                        painter = painterResource(R.drawable.ic_style_theme),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                },
                onSelectedIndexChange = { state.updateThemeStyle(it) }
            )

            // ---------------------------------------------------- 总开关
            SmallTitle(stringResource(R.string.section_switch))
            SwitchPreference(
                checked = state.enabled,
                onCheckedChange = state::updateEnabled,
                title = stringResource(R.string.label_enabled),
                summary = stringResource(R.string.hint_enabled)
            )

            // ---------------------------------------------------- 动作
            SmallTitle(stringResource(R.string.section_action))
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionTap,
                title = stringResource(R.string.label_action_tap),
                summary = stringResource(R.string.hint_action_tap),
                onSelectedIndexChange = { state.updateActionTap(it) }
            )
            if (state.actionTap == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdTap, state::updateCmdTap)
                IdentityPreference(
                    selected = state.cmdIdentityTap,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_TAP, it) }
                )
            }
            if (state.actionTap == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchTapPkg,
                    style = PickerStyle.MIUIX,
                    onSelected = state::updateLaunchTap
                )
            }
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionDoubleTap,
                title = stringResource(R.string.label_action_double_tap),
                summary = stringResource(R.string.hint_action_double_tap),
                onSelectedIndexChange = { state.updateActionDoubleTap(it) }
            )
            if (state.actionDoubleTap == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdDoubleTap, state::updateCmdDoubleTap)
                IdentityPreference(
                    selected = state.cmdIdentityDoubleTap,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_DOUBLE_TAP, it) }
                )
            }
            if (state.actionDoubleTap == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchDoubleTapPkg,
                    style = PickerStyle.MIUIX,
                    onSelected = state::updateLaunchDoubleTap
                )
            }
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionPress,
                title = stringResource(R.string.label_action_press),
                summary = stringResource(R.string.hint_action_press),
                onSelectedIndexChange = { state.updateActionPress(it) }
            )
            if (state.actionPress == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdPress, state::updateCmdPress)
                IdentityPreference(
                    selected = state.cmdIdentityPress,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_PRESS, it) }
                )
            }
            if (state.actionPress == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchPressPkg,
                    style = PickerStyle.MIUIX,
                    onSelected = state::updateLaunchPress
                )
            }
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionLongPress,
                title = stringResource(R.string.label_action_long_press),
                summary = stringResource(R.string.hint_action_long_press),
                onSelectedIndexChange = { state.updateActionLongPress(it) }
            )
            if (state.actionLongPress == ObConfig.ACTION_CUSTOM) {
                CommandField(state.cmdLongPress, state::updateCmdLongPress)
                IdentityPreference(
                    selected = state.cmdIdentityLongPress,
                    onSelected = { state.updateCmdIdentity(ObConfig.SLOT_LONG_PRESS, it) }
                )
            }
            if (state.actionLongPress == ObConfig.ACTION_LAUNCH_APP) {
                LaunchAppField(
                    selectedPackage = state.launchLongPressPkg,
                    style = PickerStyle.MIUIX,
                    onSelected = state::updateLaunchLongPress
                )
            }

            // ---------------------------------------------------- 参数
            SmallTitle(stringResource(R.string.section_parameter))
            SliderPreference(
                value = state.doubleTapInterval.toFloat(),
                onValueChange = { state.previewDoubleTapInterval(it.roundToInt()) },
                onValueChangeFinished = { state.commitDoubleTapInterval(state.doubleTapInterval) },
                title = stringResource(R.string.label_double_tap_interval),
                summary = stringResource(R.string.hint_double_tap_interval),
                valueText = stringResource(R.string.value_millis, state.doubleTapInterval),
                valueRange = 100f..600f,
                steps = 9
            )
            SliderPreference(
                value = state.pressThreshold.toFloat(),
                onValueChange = { state.previewPressThreshold(it.roundToInt()) },
                onValueChangeFinished = { state.commitPressThreshold(state.pressThreshold) },
                title = stringResource(R.string.label_press_threshold),
                summary = stringResource(R.string.hint_press_threshold),
                valueText = stringResource(R.string.value_millis, state.pressThreshold),
                valueRange = 80f..500f,
                steps = 20
            )
            SliderPreference(
                value = state.bandPadding.toFloat(),
                onValueChange = { state.previewBandPadding(it.roundToInt()) },
                onValueChangeFinished = { state.commitBandPadding(state.bandPadding) },
                title = stringResource(R.string.label_band_padding),
                summary = stringResource(R.string.hint_band_padding),
                valueText = stringResource(R.string.value_dp, state.bandPadding),
                valueRange = 0f..24f,
                steps = 11
            )

            // ---------------------------------------------------- 触摸区大小
            SmallTitle(stringResource(R.string.section_touch_region))
            SliderPreference(
                value = state.touchRegionWidthPx.toFloat(),
                onValueChange = { state.updateTouchRegionWidthPx(it.roundToInt()) },
                onValueChangeFinished = { state.updateTouchRegionWidthPx(state.touchRegionWidthPx) },
                title = stringResource(R.string.label_touch_region_width),
                summary = stringResource(R.string.hint_touch_region_width),
                valueText = if (state.touchRegionWidthPx == 0) {
                    stringResource(R.string.value_auto)
                } else {
                    stringResource(R.string.value_px, state.touchRegionWidthPx)
                },
                valueRange = 0f..1200f,
                steps = 59
            )
            SliderPreference(
                value = state.touchRegionHeightPx.toFloat(),
                onValueChange = { state.updateTouchRegionHeightPx(it.roundToInt()) },
                onValueChangeFinished = { state.updateTouchRegionHeightPx(state.touchRegionHeightPx) },
                title = stringResource(R.string.label_touch_region_height),
                summary = stringResource(R.string.hint_touch_region_height),
                valueText = if (state.touchRegionHeightPx == 0) {
                    stringResource(R.string.value_auto)
                } else {
                    stringResource(R.string.value_px, state.touchRegionHeightPx)
                },
                valueRange = 0f..600f,
                steps = 29
            )
            SwitchPreference(
                checked = state.touchRegionOverlay,
                onCheckedChange = state::updateTouchRegionOverlay,
                title = stringResource(R.string.label_touch_region_overlay),
                summary = stringResource(R.string.hint_touch_region_overlay)
            )

            // ---------------------------------------------------- 其他
            SmallTitle(stringResource(R.string.section_other))
            SwitchPreference(
                checked = state.vibrate,
                onCheckedChange = state::updateVibrate,
                title = stringResource(R.string.label_vibrate),
                summary = stringResource(R.string.hint_vibrate)
            )
            SwitchPreference(
                checked = state.antiMisfire,
                onCheckedChange = state::updateAntiMisfire,
                title = stringResource(R.string.label_anti_misfire),
                summary = stringResource(R.string.hint_anti_misfire)
            )
            SwitchPreference(
                checked = state.preventTouchThrough,
                onCheckedChange = state::updatePreventTouchThrough,
                title = stringResource(R.string.label_prevent_touch_through),
                summary = stringResource(R.string.hint_prevent_touch_through)
            )
            SwitchPreference(
                checked = state.rippleEnabled,
                onCheckedChange = state::updateRippleEnabled,
                title = stringResource(R.string.label_ripple),
                summary = stringResource(R.string.hint_ripple)
            )
            SwitchPreference(
                checked = state.logEnabled,
                onCheckedChange = state::updateLogEnabled,
                title = stringResource(R.string.label_log),
                summary = stringResource(R.string.hint_log)
            )
            SwitchPreference(
                checked = state.keepAliveEnabled,
                onCheckedChange = state::updateKeepAliveEnabled,
                title = stringResource(R.string.label_keep_alive),
                summary = stringResource(R.string.hint_keep_alive)
            )
            if (state.keepAliveNeeded) {
                Text(
                    text = stringResource(
                        if (state.keepAliveRunning) R.string.keepalive_status_running
                        else R.string.keepalive_status_stopped
                    ),
                    style = MiuixTheme.textStyles.footnote2,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // ---------------------------------------------------- 隐藏桌面图标
            SmallTitle(stringResource(R.string.section_hide_icons))
            SwitchPreference(
                checked = state.hideIconEnabled,
                onCheckedChange = state::updateHideIconEnabled,
                title = stringResource(R.string.label_hide_icon),
                summary = stringResource(R.string.hint_hide_icon)
            )

            // ---------------------------------------------------- 备份与还原
            SmallTitle(stringResource(R.string.section_backup))
            BackupCard(
                exportText = stringResource(R.string.action_export),
                importText = stringResource(R.string.action_import),
                onExport = backup.export,
                onImport = backup.import
            )

            // ---------------------------------------------------- 关于
            SmallTitle(stringResource(R.string.section_about))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.about_version,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    style = MiuixTheme.textStyles.body1
                )
                Text(
                    text = stringResource(R.string.about_scope),
                    style = MiuixTheme.textStyles.footnote2
                )
                Text(
                    text = stringResource(R.string.about_note),
                    style = MiuixTheme.textStyles.footnote2
                )
            }
        }
    }
}

/** 「自定义 Shell」动作的命令输入框。 */
/** 备份 / 还原按钮卡片。 */
@Composable
private fun BackupCard(
    exportText: String,
    importText: String,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TextButton(text = exportText, onClick = onExport)
            TextButton(text = importText, onClick = onImport)
        }
    }
}

@Composable
private fun CommandField(value: String, onValueChange: (String) -> Unit) {
    // androidx 1.13 的 rememberTextFieldState(initialText, initialSelection) 没有 onValueChange，
    // 这里用 snapshotFlow 监听文本变化再回写配置。
    val fieldState = rememberTextFieldState(initialText = value)
    val latest by rememberUpdatedState(value)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .collect { text ->
                if (text != latest) onValueChange(text)
            }
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        TextField(
            state = fieldState,
            label = stringResource(R.string.label_custom_command),
            useLabelAsPlaceholder = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.hint_custom_warning),
            style = MiuixTheme.textStyles.footnote2,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}


/** 「自定义 Shell」的执行身份下拉（Miuix 版）。 */
@Composable
private fun IdentityPreference(selected: Int, onSelected: (Int) -> Unit) {
    OverlayDropdownPreference(
        items = identityLabels(),
        selectedIndex = selected,
        title = stringResource(R.string.label_cmd_identity),
        summary = stringResource(R.string.hint_cmd_identity),
        onSelectedIndexChange = { onSelected(it) }
    )
}
