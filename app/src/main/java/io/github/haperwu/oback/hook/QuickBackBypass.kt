package io.github.haperwu.oback.hook

import android.os.Build
import android.view.KeyEvent
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObReflect

/**
 * system_server 侧的 QuickBack 绕过。
 *
 * 对应 coloros-mod 的 MBackQuickBackBypass：
 * Android 17(SDK 37) 引入了 QuickBack 手势，系统会拦截"从手势回退产生的 BACK 事件"，
 * 导致模块注入的返回被系统吃掉。这里让带 `FLAG_FALLBACK` 标记的 BACK 事件正常下发。
 *
 * Android 16(SDK 36) 上不存在 `com.android.server.wm.QuickBackInputPolicy`，直接跳过。
 */
internal object QuickBackBypass {

    /** `KeyEvent.FLAG_FALLBACK`：hidden 常量，使用字面量。 */
    private const val FLAG_FALLBACK = 0x02000000

    private const val POLICY_CLASS = "com.android.server.wm.QuickBackInputPolicy"

    private var hooked = false

    fun hook(classLoader: ClassLoader) {
        if (hooked) return
        hooked = true
        if (Build.VERSION.SDK_INT < 37) {
            ObLog.i("quickback bypass skipped: sdk=" + Build.VERSION.SDK_INT + " < 37")
            return
        }
        val clazz = ObReflect.findClass(POLICY_CLASS, classLoader)
        if (clazz == null) {
            ObLog.w("quickback bypass skipped: $POLICY_CLASS not found")
            return
        }
        val ok = ObHook.hookMethod(
            "mback.quickback.interceptKeyEventToLauncherIfNeed",
            clazz,
            "interceptKeyEventToLauncherIfNeed",
            KeyEvent::class.java
        ) { call ->
            val event = call.arg(0) as? KeyEvent
            val isFallbackBack = event != null &&
                event.keyCode == KeyEvent.KEYCODE_BACK &&
                (event.flags and FLAG_FALLBACK) != 0
            if (isFallbackBack) {
                ObLog.v("quickback fallback back allowed")
                false
            } else {
                call.proceed()
            }
        }
        if (ok) ObLog.i("quickback bypass installed")
    }
}
