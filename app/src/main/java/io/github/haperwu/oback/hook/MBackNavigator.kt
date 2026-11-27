package io.github.haperwu.oback.hook

import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObReflect

/**
 * 导航动作执行器。
 *
 * 与 coloros-mod 的 GestureHooks.triggerNavigation / injectKey / dispatchNavigationButton
 * 保持一致：
 *
 * - HOME：优先注入 `KEYCODE_HOME`；失败则调用导航栏真实的 Home 按钮。
 * - BACK：Android 17(SDK 37) 起先注入带 `FLAG_FALLBACK` 标记的 `KEYCODE_BACK`
 *   （配合 system_server 的 QuickBack 绕过）；否则直接调用导航栏真实的返回按钮。
 * - RECENTS：调用导航栏最近任务按钮；失败则注入 `KEYCODE_APP_SWITCH`。
 */
internal object MBackNavigator {

    /** `KeyEvent.FLAG_FALLBACK`：hidden 常量，这里使用字面量避免编译期不可见。 */
    private const val FLAG_FALLBACK = 0x02000000

    fun navigate(handle: View?, action: Int) {
        if (handle == null) {
            ObLog.w("navigate skipped: no handle")
            return
        }
        try {
            when (action) {
                ObConfig.ACTION_HOME -> navigateHome(handle)
                ObConfig.ACTION_BACK -> navigateBack(handle)
                ObConfig.ACTION_RECENTS -> navigateRecents(handle)
                else -> ObLog.i("navigate: no action")
            }
        } catch (t: Throwable) {
            ObLog.e("navigate failed: action=$action", t)
        }
    }

    private fun navigateHome(handle: View) {
        if (injectKey(handle, KeyEvent.KEYCODE_HOME, false)) return
        dispatchNavButton(handle, KeyEvent.KEYCODE_HOME)
    }

    private fun navigateBack(handle: View) {
        if (Build.VERSION.SDK_INT >= 37 && injectKey(handle, KeyEvent.KEYCODE_BACK, true)) return
        if (dispatchNavButton(handle, KeyEvent.KEYCODE_BACK)) return
        injectKey(handle, KeyEvent.KEYCODE_BACK, false)
    }

    private fun navigateRecents(handle: View) {
        if (dispatchNavButton(handle, KeyEvent.KEYCODE_APP_SWITCH)) return
        injectKey(handle, KeyEvent.KEYCODE_APP_SWITCH, false)
    }

    /**
     * 注入硬按键事件。
     *
     * @param mBackMarker 是否打上 `FLAG_FALLBACK` 标记（Android 17 QuickBack 用）。
     */
    private fun injectKey(handle: View, keyCode: Int, mBackMarker: Boolean): Boolean {
        return try {
            val clazz = inputManagerClass() ?: return false
            val instance = clazz.getMethod("getInstance").invoke(null)
            val inject = clazz.getMethod(
                "injectInputEvent",
                android.view.InputEvent::class.java,
                Int::class.javaPrimitiveType
            )
            val now = SystemClock.uptimeMillis()
            var flags = KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY
            if (mBackMarker) flags = flags or FLAG_FALLBACK
            val down = KeyEvent(
                now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags, InputDevice.SOURCE_KEYBOARD
            )
            val up = KeyEvent(
                now, now, KeyEvent.ACTION_UP, keyCode, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags, InputDevice.SOURCE_KEYBOARD
            )
            val displayId = try {
                handle.display?.displayId
            } catch (t: Throwable) {
                null
            }
            if (displayId != null) {
                setDisplayId(down, displayId)
                setDisplayId(up, displayId)
            }
            inject.invoke(instance, down, 0)
            var ok = false
            var attempt = 0
            while (attempt < 3 && !ok) {
                try {
                    inject.invoke(instance, up, 0)
                    ok = true
                } catch (t: Throwable) {
                    attempt++
                    try {
                        Thread.sleep(10)
                    } catch (ignored: Throwable) {
                    }
                }
            }
            if (ok) ObLog.v("key injected: $keyCode")
            ok
        } catch (t: Throwable) {
            ObLog.w("key injection failed: $keyCode (${t.javaClass.simpleName})")
            false
        }
    }

    /** `KeyEvent.setDisplayId` 是 hidden API，用反射调用，失败则忽略。 */
    private fun setDisplayId(event: KeyEvent, displayId: Int) {
        try {
            val method = KeyEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
            method.invoke(event, displayId)
        } catch (t: Throwable) {
            // 忽略
        }
    }

    /**
     * 取得可以注入输入事件的 InputManager。
     *
     * 优先 `InputManagerGlobal`（系统级注入，SystemUI 进程可用），
     * 回退到普通的 `InputManager`。
     */
    private fun inputManagerClass(): Class<*>? {
        return try {
            Class.forName("android.hardware.input.InputManagerGlobal")
        } catch (t: Throwable) {
            try {
                Class.forName("android.hardware.input.InputManager")
            } catch (ignored: Throwable) {
                null
            }
        }
    }

    /**
     * 调用导航栏上真实的按钮（Home / 返回 / 最近任务）。
     *
     * 走真实按钮可以保留 ColorOS 自带的动画与手势衔接。
     */
    private fun dispatchNavButton(handle: View, keyCode: Int): Boolean {
        return try {
            val navBarView = MBackViews.findNavBarView(handle) ?: return false
            val button = when (keyCode) {
                KeyEvent.KEYCODE_HOME -> ObReflect.callMethod(navBarView, "getHomeButton")
                KeyEvent.KEYCODE_BACK -> ObReflect.callMethod(navBarView, "getBackButton")
                KeyEvent.KEYCODE_APP_SWITCH -> ObReflect.callMethod(navBarView, "getRecentsButton")
                else -> null
            } ?: return false
            val view = ObReflect.callMethod(button, "getCurrentView") ?: return false
            val code = ObReflect.getIntField(view, "mCode")
            if (code != null && code != keyCode) {
                ObLog.v("nav button mismatch: expect=$keyCode actual=$code")
                return false
            }
            val now = SystemClock.uptimeMillis()
            val flags = KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY
            ObReflect.setLongField(view, "mDownTime", now)
            ObReflect.callMethod(view, "sendEvent", 0, flags, now)
            ObReflect.callMethod(view, "sendEvent", 1, flags)
            ObLog.v("nav button dispatched: $keyCode")
            true
        } catch (t: Throwable) {
            ObLog.v("nav button dispatch failed: $keyCode (${t.javaClass.simpleName})")
            false
        }
    }
}
