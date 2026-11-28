package io.github.haperwu.oback.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObBackup

/**
 * 备份 / 还原的动作（两套主题共用）。
 *
 * 走 SAF（`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`）：
 * - 不需要任何存储权限；
 * - 保存位置由用户在系统文件选择器里挑，不会往 `/sdcard` 里乱丢文件；
 * - 导出的内容是一个 JSON 文档（见 [ObBackup.exportJson]）。
 */
class BackupActions(
    /** 导出（弹出「保存为」对话框）。 */
    val export: () -> Unit,
    /** 导入（弹出「打开文件」对话框）。 */
    val import: () -> Unit
)

/** 记住导出 / 导入两个 SAF 启动器，并处理结果提示。 */
@Composable
fun rememberBackupActions(state: ObSettingsState): BackupActions {
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ObBackup.MIME)
    ) { uri ->
        io.github.haperwu.oback.core.ObLog.i("backup export result uri=$uri")
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = state.exportBackup(uri)
        Toast.makeText(
            context,
            if (ok) R.string.backup_export_ok else R.string.backup_export_failed,
            Toast.LENGTH_SHORT
        ).show()
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        io.github.haperwu.oback.core.ObLog.i("backup import result uri=$uri")
        if (uri == null) return@rememberLauncherForActivityResult
        val count = state.importBackup(uri)
        Toast.makeText(
            context,
            if (count > 0) context.getString(R.string.backup_import_ok, count)
            else context.getString(R.string.backup_import_failed),
            Toast.LENGTH_SHORT
        ).show()
    }

    return remember(exportLauncher, importLauncher) {
        BackupActions(
            export = { exportLauncher.launch(ObBackup.suggestedFileName()) },
            import = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
        )
    }
}
