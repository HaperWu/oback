package io.github.haperwu.oback.hook

import android.os.Build
import android.view.MotionEvent
import android.view.View
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObReflect

/**
 * SystemUI 侧的 Hook 安装。
 *
 * Hook 点与参考工程 coloros-mod 完全对应，保证行为一致：
 *
 * | 通道 | 目标类 | 目标方法 | 时机 | 作用 |
 * |------|--------|----------|------|------|
 * | WINDOW | `com.android.systemui.navigationbar.views.NavigationBarFrame` | `dispatchTouchEvent(MotionEvent)` | BEFORE | **主通道**：模块接管时直接消费事件（对应 coloros-mod 的 `param.setResult(true)`），避免触摸穿透到下层应用 |
 * | HANDLE | `com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle` | `handleValidTouchEvent(MotionEvent)` | BEFORE | 兜底通道：接管 ColorOS 原生"轻触手柄返回"，没有 NavigationBarFrame 时才生效 |
 * | MONITOR | `com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector` | `onMotionEventImpl(MotionEvent)` | BEFORE | Android 17+ 的输入监听通道，提前拿到原始事件 |
 * | INJECT | `com.oplus.systemui.navigationbar.gesture.OplusInputInjector` | `injectMotionEvent(MotionEvent)` | BEFORE | Android 17+ 上丢弃已被模块消费的原生注入，避免重复动作 |
 * | VISIBILITY | `com.android.systemui.navigationbar.views.NavigationBarView` | `setWindowVisible(boolean)` | AFTER | 跟踪导航栏可见性（输入法/通知栏弹出时不再误触） |
 *
 * 所有 Hook 都在异常保护下安装，失败只记录日志，不影响系统运行。
 */
internal object MBackHooks {

    private const val HANDLE_CLASS = "com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle"
    private const val FRAME_CLASS_VIEWS = "com.android.systemui.navigationbar.views.NavigationBarFrame"
    private const val FRAME_CLASS_LEGACY = "com.android.systemui.navigationbar.NavigationBarFrame"
    private const val NAV_BAR_VIEW_CLASS = "com.android.systemui.navigationbar.views.NavigationBarView"
    private const val DETECTOR_CLASS = "com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector"
    private const val INJECTOR_CLASS = "com.oplus.systemui.navigationbar.gesture.OplusInputInjector"

    /** 侧滑手势事件标记（与 coloros-mod 一致）。 */
    private const val EDGE_FLAG_SIDE = 0x40000000

    private var installed = false

    fun hookSystemUi(classLoader: ClassLoader): Boolean {
        if (installed) return true
        synchronized(MBackHooks::class.java) {
            if (installed) return true
            installed = true
        }

        val handleClass = ObReflect.findClass(HANDLE_CLASS, classLoader)
        if (handleClass == null) {
            ObLog.w("not ColorOS SystemUI: $HANDLE_CLASS not found, hooks skipped")
            installed = false
            return false
        }
        ObLog.i("ColorOS SystemUI detected, installing OBack hooks")

        hookHandle(handleClass)
        hookFrame(classLoader)
        hookNavBarVisibility(classLoader)
        // 「避免手势区域点击穿透」：把导航栏窗口改造成手势条区域的触摸目标
        // （coloros-mod 的 FLAG_SLIPPERY + touchableRegion 机制在 ColorOS 16 上的适配）。
        NavWindowTouchTargetHooks.hook(classLoader)
        if (Build.VERSION.SDK_INT >= 37) {
            hookMonitor(classLoader)
            hookInjector(classLoader)
        } else {
            ObLog.i("sdk=" + Build.VERSION.SDK_INT + ": monitor/injector hooks not needed")
        }
        return true
    }

    /** HANDLE 通道：ColorOS 原生"轻触手柄返回"。 */
    private fun hookHandle(handleClass: Class<*>) {
        // 手柄挂到窗口时缓存实例，供导航栏窗口通道做命中判定
        ObHook.hookMethod(
            "mback.handle.onAttachedToWindow",
            handleClass,
            "onAttachedToWindow"
        ) { call ->
            (call.thisObject as? View)?.let { MBackViews.rememberHandle(it) }
            call.proceed()
        }

        ObHook.hookMethod(
            "mback.handle.handleValidTouchEvent",
            handleClass,
            "handleValidTouchEvent",
            MotionEvent::class.java
        ) { call ->
            val handle = call.thisObject as? View
            val event = call.arg(0) as? MotionEvent
            if (handle == null || event == null) {
                call.proceed()
            } else if (MBackEngine.onHandleTouch(handle, event)) {
                // 模块接管：跳过 ColorOS 原生实现
                null
            } else {
                call.proceed()
            }
        }
    }

    /** WINDOW 通道：导航栏窗口的原始触摸流（模块接管时消费事件）。 */
    private fun hookFrame(classLoader: ClassLoader) {
        val frameClass = ObReflect.findClass(FRAME_CLASS_VIEWS, classLoader)
            ?: ObReflect.findClass(FRAME_CLASS_LEGACY, classLoader)
        if (frameClass == null) {
            ObLog.w("NavigationBarFrame not found, window channel disabled")
            return
        }
        ObHook.hookMethod(
            "mback.window.dispatchTouchEvent",
            frameClass,
            "dispatchTouchEvent",
            MotionEvent::class.java
        ) { call ->
            val root = call.thisObject as? View
            val event = call.arg(0) as? MotionEvent
            if (root != null && event != null) {
                try {
                    if (MBackEngine.onFrameTouch(root, event)) {
                        // 模块接管这条手势：消费事件，阻止原生处理与下层窗口误触。
                        // dispatchTouchEvent 返回 boolean，必须给出 true 而不是 null。
                        return@hookMethod true
                    }
                } catch (t: Throwable) {
                    ObLog.e("window touch failed", t)
                }
            }
            call.proceed()
        }
    }

    /** 导航栏可见性跟踪。 */
    private fun hookNavBarVisibility(classLoader: ClassLoader) {
        val navBarViewClass = ObReflect.findClass(NAV_BAR_VIEW_CLASS, classLoader) ?: return
        ObHook.hookMethod(
            "mback.nav.setWindowVisible",
            navBarViewClass,
            "setWindowVisible",
            Boolean::class.javaPrimitiveType as Class<*>
        ) { call ->
            val visible = call.arg(0) as? Boolean
            if (visible != null) {
                MBackEngine.onNavWindowVisibilityChanged(visible)
            }
            call.proceed()
        }
    }

    /** MONITOR 通道（Android 17+）：输入监听器里的原始事件。 */
    private fun hookMonitor(classLoader: ClassLoader) {
        val detectorClass = ObReflect.findClass(DETECTOR_CLASS, classLoader) ?: return
        ObHook.hookAllMethods("mback.monitor.onMotionEventImpl", detectorClass, "onMotionEventImpl") { call ->
            val event = call.arg(0) as? MotionEvent
            val detector = call.thisObject
            if (event != null && detector != null && (event.edgeFlags and EDGE_FLAG_SIDE) == 0) {
                try {
                    if (isInBottomArea(detector, event)) {
                        val handle = monitorHandle(detector)
                        if (handle != null) {
                            MBackEngine.onMonitorTouch(handle, event)
                        }
                    }
                } catch (t: Throwable) {
                    ObLog.e("monitor touch failed", t)
                }
            }
            call.proceed()
        }
    }

    /** INJECT 通道（Android 17+）：丢弃已被模块消费的原生注入。 */
    private fun hookInjector(classLoader: ClassLoader) {
        val injectorClass = ObReflect.findClass(INJECTOR_CLASS, classLoader) ?: return
        ObHook.hookMethod(
            "mback.injector.injectMotionEvent",
            injectorClass,
            "injectMotionEvent",
            MotionEvent::class.java
        ) { call ->
            val event = call.arg(0) as? MotionEvent
            if (event != null && MBackClaims.isConsumed(event.downTime)) {
                ObLog.v("drop native injection (consumed by OBack)")
                null
            } else {
                call.proceed()
            }
        }
    }

    /** 从监听器中取出手柄 View（mSideGestureHomeHandleAnimation.mHome）。 */
    private fun monitorHandle(detector: Any): View? = try {
        val animation = ObReflect.getObjectField(detector, "mSideGestureHomeHandleAnimation")
        if (animation == null) null else ObReflect.getObjectField(animation, "mHome") as? View
    } catch (t: Throwable) {
        null
    }

    /** 事件是否落在底部手势区域。 */
    private fun isInBottomArea(detector: Any, event: MotionEvent): Boolean = try {
        val size = ObReflect.getObjectField(detector, "mDisplaySize")
        val config = ObReflect.getObjectField(detector, "mSideGestureConfiguration")
        if (size == null || config == null) {
            false
        } else {
            val y = ObReflect.getIntField(size, "y") ?: return false
            val area = ObReflect.callMethod(config, "getBottomGestureAreaHeight") as? Int ?: return false
            event.rawY >= y - area
        }
    } catch (t: Throwable) {
        false
    }
}
