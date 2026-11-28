package io.github.haperwu.oback.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.haperwu.oback.BuildConfig
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObTheme
import io.github.haperwu.oback.ui.ObSettingsState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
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
            RadioButtonPreference(
                title = stringResource(R.string.theme_md3),
                summary = stringResource(R.string.hint_theme_style),
                selected = state.themeStyle == ObTheme.STYLE_MD3,
                onClick = { state.updateThemeStyle(ObTheme.STYLE_MD3) }
            )
            RadioButtonPreference(
                title = stringResource(R.string.theme_miuix),
                selected = state.themeStyle == ObTheme.STYLE_MIUIX,
                onClick = { state.updateThemeStyle(ObTheme.STYLE_MIUIX) }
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
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionDoubleTap,
                title = stringResource(R.string.label_action_double_tap),
                summary = stringResource(R.string.hint_action_double_tap),
                onSelectedIndexChange = { state.updateActionDoubleTap(it) }
            )
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionPress,
                title = stringResource(R.string.label_action_press),
                summary = stringResource(R.string.hint_action_press),
                onSelectedIndexChange = { state.updateActionPress(it) }
            )
            OverlayDropdownPreference(
                items = actionLabels,
                selectedIndex = state.actionLongPress,
                title = stringResource(R.string.label_action_long_press),
                summary = stringResource(R.string.hint_action_long_press),
                onSelectedIndexChange = { state.updateActionLongPress(it) }
            )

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
