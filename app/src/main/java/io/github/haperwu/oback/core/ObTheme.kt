package io.github.haperwu.oback.core

import android.content.SharedPreferences

/**
 * OBack 设置页的「双主题引擎」定义。
 *
 * 两套设计风格共用同一份配置模型（[io.github.haperwu.oback.ui.ObSettingsState]），
 * 只是渲染层不同：
 *
 * - [STYLE_MD3]：Jetpack Compose Material 3（Material You，支持 Android 12+ 动态取色）。
 * - [STYLE_MIUIX]：Miuix 0.9.5-rc01（Compose Multiplatform，HyperOS 风格）。
 *
 * 主题选择本身也是一个配置项（[KEY_THEME_STYLE]），保存在设备保护存储里，
 * 因此被 Hook 的进程也能读到，重启后依然生效。
 */
object ObTheme {

    /** Material Design 3 */
    const val STYLE_MD3 = 0

    /** Miuix（0.9.5-rc01） */
    const val STYLE_MIUIX = 1

    /** 配置项名称：设计风格 */
    const val KEY_THEME_STYLE = "oback_theme_style"

    /** 默认风格：Material 3 */
    const val DEFAULT_THEME_STYLE = STYLE_MD3

    /** 读取当前风格（非法值一律回落到 MD3）。 */
    fun readStyle(prefs: SharedPreferences): Int {
        val raw = ObConfig.readInt(prefs, KEY_THEME_STYLE, DEFAULT_THEME_STYLE)
        return if (raw == STYLE_MIUIX) STYLE_MIUIX else STYLE_MD3
    }
}
