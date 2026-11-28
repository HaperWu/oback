package io.github.haperwu.oback.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 「隐藏 OBack 自己的桌面图标」。
 *
 * 实现方式：把带 `LAUNCHER` intent-filter 的 activity-alias
 * （`.ui.ConfigActivityLauncher`）设为 disabled —— 系统桌面和应用抽屉
 * 就不再显示 OBack 的图标。
 *
 * 这样做的几个好处：
 * - 不需要给模块加 `com.android.launcher` 作用域，也不需要 Hook 桌面进程；
 * - 模块本身照常被 LSPosed 加载，设置页依然能从管理器打开
 *   （管理器走的是 `de.robv.android.xposed.category.MODULE_SETTINGS`，
 *   对应的是 `.ui.ConfigActivity` 这个真正的 Activity，不受别名禁用影响）；
 * - 随时可以改回 enabled，图标立刻回来。
 */
object ObLauncherIcon {

    /** 带 LAUNCHER 的别名（全名）。 */
    const val LAUNCHER_ALIAS = "io.github.haperwu.oback.ui.ConfigActivityLauncher"

    /**
     * 应用「隐藏 / 显示图标」状态。
     *
     * @param hidden true = 隐藏图标
     */
    fun apply(context: Context, hidden: Boolean) {
        try {
            val component = ComponentName(context.packageName, LAUNCHER_ALIAS)
            val state = if (hidden) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            context.packageManager.setComponentEnabledSetting(
                component,
                state,
                PackageManager.DONT_KILL_APP
            )
            ObLog.i("launcher icon " + (if (hidden) "hidden" else "shown"))
        } catch (t: Throwable) {
            ObLog.w("launcher icon toggle failed", t)
        }
    }

    /** 当前图标是否处于隐藏状态。 */
    fun isHidden(context: Context): Boolean = try {
        val component = ComponentName(context.packageName, LAUNCHER_ALIAS)
        context.packageManager.getComponentEnabledSetting(component) ==
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    } catch (t: Throwable) {
        false
    }
}
