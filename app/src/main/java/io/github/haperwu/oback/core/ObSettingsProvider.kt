package io.github.haperwu.oback.core

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.Binder

/**
 * 配置读取通道。
 *
 * 被 Hook 的进程（SystemUI / system_server）无法直接访问模块 App 的
 * data 分区，因此通过这个只读 Provider 取配置：
 *
 * - `content://io.github.haperwu.oback.settings/__all__` → 列 `k`,`v`,`s`
 * - `content://io.github.haperwu.oback.settings/<key>`    → 列 `k`,`v`,`s`
 *
 * `v` 是数值型配置（布尔/整数），`s` 是字符串型配置（自定义 shell 命令）。
 *
 * 写入只发生在模块 App 内部（SharedPreferences），Provider 不接受写请求。
 * 设计与参考工程 coloros-mod 的 SettingsProvider 保持一致。
 */
class ObSettingsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val all = try {
            ObConfig.prefs(ctx).all
        } catch (t: Throwable) {
            ObLog.e("settings query failed: $uri", t)
            emptyMap()
        }
        val cursor = MatrixCursor(arrayOf("k", "v", "s"))
        val key = uri.lastPathSegment
        try {
            if (key.isNullOrEmpty() || key == ObConfig.KEY_ALL) {
                for ((k, v) in all) {
                    cursor.addRow(rowOf(k, v))
                }
            } else {
                val value = all[key] ?: return cursor
                cursor.addRow(rowOf(key, value))
            }
        } catch (t: Throwable) {
            ObLog.e("settings rows failed: $uri", t)
        }
        return cursor
    }

    /** 一行配置：k=键，v=数值，s=字符串（无字符串时为空）。 */
    private fun rowOf(key: String, value: Any?): Array<Any> = arrayOf(
        key,
        ObConfig.toInt(value),
        if (value is String) value else ""
    )

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.oback.settings"

    /**
     * 「自定义 Shell」的执行入口。
     *
     * 被 Hook 的 SystemUI 进程通过 `ContentResolver.call()` 把命令交给
     * 模块 App 执行（用于「以用户身份 / root 身份」运行）。
     *
     * 安全：只有 **SystemUI 进程** 才能调用本方法 —— 用
     * `Binder.getCallingUid()` 与 SystemUI 的 uid 比对，避免任意应用
     * 把 OBack 当成命令执行器。
     */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != ObExec.METHOD_EXEC) return null
        val ctx = context ?: return null
        val caller = Binder.getCallingUid()
        val expected = ObExec.systemUiUid(ctx)
        if (expected <= 0 || caller != expected) {
            ObLog.w("exec rejected: caller uid=$caller, expected systemui uid=$expected")
            return Bundle().apply {
                putInt(ObExec.RESULT_EXIT, -1)
                putString(ObExec.RESULT_ERROR, "调用方不是 SystemUI，已拒绝执行")
            }
        }
        val command = extras?.getString(ObExec.EXTRA_COMMAND).orEmpty()
        val identity = extras?.getInt(ObExec.EXTRA_IDENTITY, ObConfig.IDENTITY_USER) ?: ObConfig.IDENTITY_USER
        if (command.isBlank()) {
            return Bundle().apply {
                putInt(ObExec.RESULT_EXIT, -1)
                putString(ObExec.RESULT_ERROR, "命令为空")
            }
        }
        ObLog.i("exec request from systemui: identity=$identity cmd=$command")
        val result = ObExec.execute(command, identity)
        return Bundle().apply {
            putInt(ObExec.RESULT_EXIT, result.exit)
            putString(ObExec.RESULT_OUTPUT, result.output)
            result.error?.let { putString(ObExec.RESULT_ERROR, it) }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
