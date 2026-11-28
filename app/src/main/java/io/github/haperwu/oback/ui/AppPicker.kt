package io.github.haperwu.oback.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.AppList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 两套主题共用的「启动应用」选择器。 */
enum class PickerStyle { MD3, MIUIX }

/**
 * 异步读取可启动应用列表。
 *
 * 读取放到 IO 线程，避免在首帧阻塞设置页；结果缓存到本次打开期间。
 */
@Composable
fun rememberLaunchableApps(active: Boolean): List<AppList.App> {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<AppList.App>()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        apps = withContext(Dispatchers.IO) { AppList.load(context) }
    }
    return apps
}

/** 后台加载「包名 → 应用名」，用于展示已选应用的名字（不加载图标，开销很小）。 */
@Composable
fun rememberAppLabels(): Map<String, String> {
    val context = LocalContext.current
    var labels by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(Unit) {
        labels = withContext(Dispatchers.IO) { AppList.loadLabels(context) }
    }
    return labels
}

/**
 * 「启动应用」动作的配置行：显示当前选中的应用，并提供选择入口。
 */
@Composable
fun LaunchAppField(
    selectedPackage: String,
    style: PickerStyle,
    onSelected: (String) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val apps = rememberLaunchableApps(showPicker)
    val labels = rememberAppLabels()
    val title = stringResource(R.string.label_launch_app)
    val summary = when {
        selectedPackage.isBlank() -> stringResource(R.string.hint_launch_app)
        else -> labels[selectedPackage] ?: selectedPackage
    }

    when (style) {
        PickerStyle.MD3 -> ListItem(
            headlineContent = { M3Text(title) },
            supportingContent = { M3Text(summary) },
            trailingContent = {
                TextButton(onClick = { showPicker = true }) {
                    M3Text(stringResource(R.string.action_pick_app))
                }
            },
            modifier = Modifier.clickable { showPicker = true }
        )

        PickerStyle.MIUIX -> Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable { showPicker = true }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.padding(end = 12.dp)) {
                    MiuixText(text = title, style = MiuixTheme.textStyles.body1)
                    MiuixText(
                        text = summary,
                        style = MiuixTheme.textStyles.footnote2,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                MiuixTextButton(
                    text = stringResource(R.string.action_pick_app),
                    onClick = { showPicker = true }
                )
            }
        }
    }

    if (showPicker) {
        AppPickerDialog(
            apps = apps,
            style = style,
            onPick = { app ->
                onSelected(app.packageName)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

/** 应用选择弹窗。 */
@Composable
private fun AppPickerDialog(
    apps: List<AppList.App>,
    style: PickerStyle,
    onPick: (AppList.App) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }
    val title = stringResource(R.string.app_picker_title)
    val empty = stringResource(R.string.app_picker_empty)
    val cancel = stringResource(R.string.action_cancel)

    when (style) {
        PickerStyle.MD3 -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { M3Text(title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { M3Text(stringResource(R.string.app_picker_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (filtered.isEmpty()) {
                        M3Text(
                            text = empty,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(filtered, key = { it.packageName }) { app ->
                                AppRowMd3(app) { onPick(app) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { M3Text(cancel) }
            }
        )

        PickerStyle.MIUIX -> Dialog(onDismissRequest = onDismiss) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    MiuixText(
                        text = title,
                        style = MiuixTheme.textStyles.title1,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    MiuixSearchField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    if (filtered.isEmpty()) {
                        MiuixText(
                            text = empty,
                            style = MiuixTheme.textStyles.body1,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(filtered, key = { it.packageName }) { app ->
                                AppRowMiuix(app) { onPick(app) }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        MiuixTextButton(text = cancel, onClick = onDismiss)
                    }
                }
            }
        }
    }
}

/** Miuix 风格的搜索框（androidx 1.13 的 rememberTextFieldState 没有 onValueChange，用 snapshotFlow 监听）。 */
@Composable
private fun MiuixSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fieldState = rememberTextFieldState(initialText = value)
    val latest by rememberUpdatedState(value)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .collect { text -> if (text != latest) onValueChange(text) }
    }
    MiuixTextField(
        state = fieldState,
        label = stringResource(R.string.app_picker_search),
        useLabelAsPlaceholder = true,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun AppRowMd3(app: AppList.App, onClick: () -> Unit) {
    ListItem(
        headlineContent = { M3Text(app.label) },
        supportingContent = { M3Text(app.packageName) },
        leadingContent = { AppIcon(app) },
        modifier = Modifier.clickable { onClick() }
    )
}

@Composable
private fun AppRowMiuix(app: AppList.App, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(app)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            MiuixText(text = app.label, style = MiuixTheme.textStyles.body1)
            MiuixText(
                text = app.packageName,
                style = MiuixTheme.textStyles.footnote2,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** 应用图标；Drawable 转 Bitmap 只在行真正显示时发生（LazyColumn 不会一次转换全部图标）。 */
@Composable
private fun AppIcon(app: AppList.App) {
    val drawable = app.icon
    if (drawable == null) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {}
        return
    }
    val bitmap = remember(drawable) {
        runCatching { drawable.toBitmap().asImageBitmap() }.getOrNull()
    }
    if (bitmap == null) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {}
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(40.dp)
        )
    }
}
