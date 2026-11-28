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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.haperwu.oback.BuildConfig
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObTheme
import io.github.haperwu.oback.ui.ObSettingsState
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
            ListItem(
                headlineContent = { Text(stringResource(R.string.label_theme_style)) },
                supportingContent = { Text(stringResource(R.string.hint_theme_style)) },
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.themeStyle == ObTheme.STYLE_MD3,
                            onClick = { state.updateThemeStyle(ObTheme.STYLE_MD3) },
                            label = { Text(stringResource(R.string.theme_md3)) }
                        )
                        FilterChip(
                            selected = state.themeStyle == ObTheme.STYLE_MIUIX,
                            onClick = { state.updateThemeStyle(ObTheme.STYLE_MIUIX) },
                            label = { Text(stringResource(R.string.theme_miuix)) }
                        )
                    }
                }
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
            DropdownRow(
                title = stringResource(R.string.label_action_double_tap),
                summary = stringResource(R.string.hint_action_double_tap),
                items = actionLabels,
                selectedIndex = state.actionDoubleTap,
                onSelected = state::updateActionDoubleTap
            )
            DropdownRow(
                title = stringResource(R.string.label_action_press),
                summary = stringResource(R.string.hint_action_press),
                items = actionLabels,
                selectedIndex = state.actionPress,
                onSelected = state::updateActionPress
            )
            DropdownRow(
                title = stringResource(R.string.label_action_long_press),
                summary = stringResource(R.string.hint_action_long_press),
                items = actionLabels,
                selectedIndex = state.actionLongPress,
                onSelected = state::updateActionLongPress
            )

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
