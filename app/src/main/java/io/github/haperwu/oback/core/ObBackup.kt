package io.github.haperwu.oback.core

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 配置备份 / 还原（JSON 文档）。
 *
 * - **导出**：把 [ObConfig.ALL_KEYS] 里的配置写成一个 JSON 文档，
 *   通过 SAF（`ACTION_CREATE_DOCUMENT`）让用户自己挑保存位置 —— 不需要任何存储权限，
 *   也不会往 `/sdcard` 里乱丢文件。
 * - **还原**：读回 JSON 文档，只接受**已知键**，并按 [ObConfig.DEFAULTS] 里的类型
 *   （Boolean / Int / String）写回 SharedPreferences，未知键直接忽略。
 */
object ObBackup {

    /** SAF 使用的 MIME 类型。 */
    const val MIME = "application/json"

    /** 备份格式版本（以后格式变了靠它兼容）。 */
    const val FORMAT_VERSION = 1

    /**
     * 建议的备份文件名（用户在 SAF 对话框里可以改名）。
     *
     * 注意：ColorOS 的文件选择器把文件名长度限制在 20 个字符以内
     * （扩展名 `.json` 不计入），所以这里用「OBack-日期-时间」的短格式。
     */
    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyMMdd-HHmm", Locale.US).format(Date())
        return "OBack-$stamp"
    }

    /** 生成 JSON 文本。 */
    fun exportJson(prefs: SharedPreferences): String {
        val settings = JSONObject()
        for (key in ObConfig.ALL_KEYS) {
            val value = prefs.all[key] ?: ObConfig.DEFAULTS[key] ?: continue
            settings.put(key, value)
        }
        val root = JSONObject()
        root.put("app", "OBack")
        root.put("formatVersion", FORMAT_VERSION)
        root.put("moduleVersion", io.github.haperwu.oback.BuildConfig.VERSION_NAME)
        root.put("moduleVersionCode", io.github.haperwu.oback.BuildConfig.VERSION_CODE)
        root.put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
        root.put("settings", settings)
        return root.toString(2)
    }

    /** 把 JSON 文本写到 [uri]（SAF 返回的目标）。 */
    fun exportTo(context: Context, uri: Uri, prefs: SharedPreferences): Boolean {
        return try {
            val json = exportJson(prefs)
            val stream = context.contentResolver.openOutputStream(uri)
            if (stream == null) {
                ObLog.e("backup export failed: cannot open output stream")
                return false
            }
            stream.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            ObLog.i("backup exported to $uri")
            true
        } catch (t: Throwable) {
            ObLog.e("backup export failed: $t")
            false
        }
    }

    /** 从 [uri] 读取 JSON 并写回配置，返回写入了多少项。 */
    fun importFrom(context: Context, uri: Uri, prefs: SharedPreferences): Int {
        val text = try {
            val stream = context.contentResolver.openInputStream(uri)
            if (stream == null) {
                ObLog.e("backup import failed: cannot open input stream")
                return 0
            }
            stream.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }
        } catch (t: Throwable) {
            ObLog.e("backup import read failed: $t")
            return 0
        }
        val count = importJson(text, prefs)
        ObLog.i("backup imported from $uri: $count items")
        return count
    }

    /** 从 JSON 文本导入，返回写入了多少项。 */
    fun importJson(json: String, prefs: SharedPreferences): Int {
        return try {
            val root = JSONObject(json)
            val settings = root.optJSONObject("settings") ?: root
            val editor = prefs.edit()
            var count = 0
            for (key in ObConfig.ALL_KEYS) {
                if (!settings.has(key)) continue
                val default = ObConfig.DEFAULTS[key]
                when (default) {
                    is Boolean -> editor.putBoolean(key, settings.optBoolean(key, default))
                    is Int -> editor.putInt(key, settings.optInt(key, default))
                    is String -> editor.putString(key, settings.optString(key, default))
                    else -> continue
                }
                count++
            }
            editor.apply()
            count
        } catch (t: Throwable) {
            ObLog.e("backup import failed: $t")
            0
        }
    }
}
