package io.github.haperwu.oback.hook

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObReflect
import io.github.haperwu.oback.core.ObSettingsClient

/**
 * 「避免手势区域点击穿透」——导航栏窗口触摸目标改造（coloros-mod 机制的 ColorOS 16 适配）。
 *
 * coloros-mod 的做法（hooks/GestureHooks.java）：
 *  1. 摘掉导航栏窗口的 `FLAG_SLIPPERY`（:287）；
 *  2. 在导航栏 FrameLayout 里插一层 `GestureBlockSurface` 拦截手势带（:1623-1658）；
 *  3. 裁剪 `touchableRegion`（:651-693，定位 `NavigationBar.mOnComputeInternalInsetsListener`）。
 *
 * ColorOS 16（SDK 36）实测差异：
 * - 机制 1 生效（flags 里确实少了 SLIPPERY），但**挡不住穿透**；
 * - 根因是 ColorOS 手势模式下导航栏窗口带 `FLAG_NOT_TOUCHABLE`，且导航栏窗口的
 *   touchable region 为空（InsetsFrameProvider 的 tappableElement 为空），
 *   窗口根本不是触摸目标，触摸直接落到下层应用；
 * - `WindowManager.LayoutParams` 在现代 framework 里已经没有 touchableRegion 字段，
 *   只能通过 `WindowInsets.Builder.setTouchableRegion()`（隐藏 API）来设置；
 * - 机制 2 因此收不到事件（插进去的 View 不会被派发触摸）；
 * - 机制 3 在 ColorOS 16 上可行：`com.android.systemui.navigationbar.views.NavigationBar`
 *   仍然存在，并持有 `mOnComputeInternalInsetsListener` 字段。
 *
 * 因此本模块按 coloros-mod 的思路做 ColorOS 16 适配：
 *  - 摘掉 `FLAG_NOT_TOUCHABLE` + `FLAG_SLIPPERY`，让导航栏窗口可以成为触摸目标；
 *  - Hook 导航栏的 OnComputeInternalInsetsListener，把 touchableRegion 改成「手势条那一小条」；
 *  - 触摸于是先落到导航栏窗口，被 MBackHooks 的 dispatchTouchEvent 通道接管消费，
 *    下层应用不再收到点按；全程不注入任何事件，系统自己的上滑手势与模块自身的动作都不受影响。
 *
 * 开关关闭时恢复原始 flags 与 touchableRegion。
 */
internal object NavWindowTouchTargetHooks {

    /** WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE。 */
    private const val FLAG_NOT_TOUCHABLE = 0x00000020

    /** WindowManager.LayoutParams.FLAG_SLIPPERY（隐藏常量，实测值 536870912）。 */
    private const val FLAG_SLIPPERY = 0x20000000

    /** WindowInsets.Type 里的 TOUCHABLE_INSETS_REGION（隐藏常量）。 */
    private const val TOUCHABLE_INSETS_REGION = 3

    private const val NAV_BAR_CLASS = "com.android.systemui.navigationbar.views.NavigationBar"
    private const val LISTENER_FIELD = "mOnComputeInternalInsetsListener"

    private val lock = Any()
    private var installed = false
    private var insetsHookInstalled = false

    /** 当前是否已经把导航栏窗口改造成触摸目标。 */
    @Volatile
    var applied = false
        private set

    /** 记录原始 flags，关闭开关时原样恢复。 */
    private val originalFlags = HashMap<View, Int>()

    /** 导航栏根视图（用于计算手势条区域）。 */
    @Volatile
    private var navRoot: View? = null

    /** 最近一次写入的触摸区域，用于避免重复日志。 */
    private var lastRegion: IntArray? = null

    private var regionBuilder: RegionBuilder? = null

    fun hook(classLoader: ClassLoader) {
        synchronized(lock) {
            if (installed) return
            installed = true
        }

        // 1) 窗口加入/更新时改 flags
        hookWindowLayout(classLoader, "android.view.WindowManagerImpl", "addView")
        hookWindowLayout(classLoader, "android.view.WindowManagerGlobal", "updateViewLayout")
        hookWindowLayout(classLoader, "android.view.WindowManagerImpl", "updateViewLayout")

        // 2) 系统自己更新导航栏窗口参数后重新修正
        hookSetSlippery(classLoader)
        hookOplusUpdateSlippery(classLoader)

        // 3) 触摸区域：Hook 导航栏的 OnComputeInternalInsetsListener（coloros-mod 机制 3）
        hookInsetsListener(classLoader)
        hookAddInsetsListener()

        ObLog.i("nav window touch-target hooks installed")
    }

    /** 配置变化后重新下发。 */
    fun startWatcher() {
        ObSettingsClient.addChangeListener {
            applyToKnownWindows(desiredEnabled())
            // 指示框只在设置页拖动滑块时出现：拖动时标志为 true，松手后为 false，
            // false 就立刻隐藏，避免平时用机时莫名其妙冒出红框。
            if (overlayVisible()) {
                refreshTouchRegionOverlay()
            } else {
                MBackTouchRegionOverlay.hide()
            }
        }
    }

    // ------------------------------------------------------------------ hooks

    private fun hookWindowLayout(classLoader: ClassLoader, className: String, methodName: String) {
        val clazz = ObReflect.findClass(className, classLoader) ?: return
        if (ObReflect.findMethodExact(clazz, methodName, View::class.java, ViewGroup.LayoutParams::class.java) == null) return
        ObHook.hookMethod(
            "mback.navwindow.$methodName",
            clazz,
            methodName,
            View::class.java,
            ViewGroup.LayoutParams::class.java
        ) { call ->
            val view = call.arg(0) as? View ?: return@hookMethod call.proceed()
            val params = call.arg(1) as? WindowManager.LayoutParams ?: return@hookMethod call.proceed()
            if (!isNavigationBarView(view)) return@hookMethod call.proceed()
            rememberNavRoot(view)
            val before = params.flags
            mutateFlags(view, params, desiredEnabled())
            if (before != params.flags) {
                ObLog.v(
                    "nav window flags adjusted view=${view.javaClass.simpleName} " +
                        "0x${Integer.toHexString(before)}->0x${Integer.toHexString(params.flags)}"
                )
            }
            call.proceed()
        }
    }

    private fun hookSetSlippery(classLoader: ClassLoader) {
        val clazz = ObReflect.findClass("com.android.systemui.navigationbar.views.NavigationBarView", classLoader) ?: return
        ObHook.hookMethod(
            "mback.navwindow.setSlippery",
            clazz,
            "setSlippery",
            Boolean::class.javaPrimitiveType as Class<*>
        ) { call ->
            val result = call.proceed()
            val view = call.thisObject as? View ?: return@hookMethod result
            rememberNavRoot(view)
            installInsetsHookFromViewTree(view)
            reapply(view)
            result
        }
    }

    private fun hookOplusUpdateSlippery(classLoader: ClassLoader) {
        val clazz = ObReflect.findClass("com.oplusos.systemui.navigationbar.OplusNavigationBarView", classLoader) ?: return
        ObHook.hookAllMethods("mback.navwindow.oplusUpdateSlippery", clazz, "updateSlippery") { call ->
            val result = call.proceed()
            val view = call.thisObject as? View ?: return@hookAllMethods result
            rememberNavRoot(view)
            reapply(view)
            result
        }
    }

    /**
     * 兜底：Hook ViewTreeObserver.addOnComputeInternalInsetsListener，
     * 系统注册 listener 时直接拿到实例（coloros-mod 的同一手法）。
     *
     * `OnComputeInternalInsetsListener` 是隐藏接口，android.jar 里没有，
     * 因此这里用类名反射拿到接口 Class。
     */
    private fun hookAddInsetsListener() {
        val listenerInterface = ObReflect.findClass("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener", null) ?: return
        val clazz = ObReflect.findClass("android.view.ViewTreeObserver", null) ?: return
        if (ObReflect.findMethodExact(clazz, "addOnComputeInternalInsetsListener", listenerInterface) == null) return
        ObHook.hookMethod(
            "mback.navwindow.addInsetsListener",
            clazz,
            "addOnComputeInternalInsetsListener",
            listenerInterface
        ) { call ->
            val listener = call.arg(0)
            if (listener != null) installInsetsHook(listener.javaClass)
            call.proceed()
        }
    }

    /**
     * Hook 导航栏的 OnComputeInternalInsetsListener，把 touchableRegion 改成手势条区域。
     *
     * 走 coloros-mod 的同一手法：反射 `NavigationBar.mOnComputeInternalInsetsListener`
     * 字段拿到 listener 的类型（ColorOS 16 上是 `NavigationBar$$ExternalSyntheticLambda10`），
     * 再 Hook 它的 `onComputeInternalInsets` 方法。
     *
     * 该方法有两个历史形态：
     * - `onComputeInternalInsets(ViewTreeObserver.InternalInsetsInfo)`（老 API，用 Rect 设置区域）
     * - `onComputeInternalInsets(WindowInsets)`（新 API，用 WindowInsets.Builder 设置区域）
     * 两种都支持。
     */
    private fun hookInsetsListener(classLoader: ClassLoader) {
        val navBarClass = ObReflect.findClass(NAV_BAR_CLASS, classLoader) ?: return
        val field = ObReflect.getDeclaredField(navBarClass, LISTENER_FIELD) ?: return
        val listenerClass = field.type ?: return
        if (installInsetsHook(listenerClass)) return
        ObLog.w("nav bar insets listener hook failed: " + listenerClass.name)
    }

    /**
     * 从导航栏 View 树里找到 NavigationBar 实例，读取它的
     * `mOnComputeInternalInsetsListener` 字段，再 Hook listener 实例所在类。
     */
    private fun installInsetsHookFromViewTree(view: View) {
        synchronized(lock) {
            if (insetsHookInstalled) return
        }
        val chain = StringBuilder()
        var current: Any? = view
        var depth = 0
        while (current is View && depth < 16) {
            chain.append(current.javaClass.name).append(" < ")
            if (current.javaClass.name == NAV_BAR_CLASS) {
                val listener = ObReflect.getObjectField(current, LISTENER_FIELD)
                ObLog.v("nav bar instance found, listener=" + (listener?.javaClass?.name ?: "null"))
                if (listener != null && installInsetsHook(listener.javaClass)) return
                break
            }
            current = current.parent
            depth++
        }
        ObLog.v("nav bar instance not found, chain=" + chain)
    }

    private fun installInsetsHook(listenerClass: Class<*>): Boolean {
        synchronized(lock) {
            if (insetsHookInstalled) return true
        }
        // 老 API：InternalInsetsInfo
        val infoClass = ObReflect.findClass("android.view.ViewTreeObserver\$InternalInsetsInfo", null)
        if (infoClass != null) {
            val method = ObReflect.findMethodExact(listenerClass, "onComputeInternalInsets", infoClass)
            if (method != null) {
                val ok = ObHook.hookMethod(
                    "mback.navbar.onComputeInternalInsets",
                    listenerClass,
                    "onComputeInternalInsets",
                    infoClass
                ) { call ->
                    val result = call.proceed()
                    patchTouchableRegionInfo(call.arg(0))
                    result
                }
                if (ok) {
                    synchronized(lock) { insetsHookInstalled = true }
                    ObLog.i("nav bar touchable-region hook installed on " + listenerClass.name + " (InternalInsetsInfo)")
                    return true
                }
            }
        }
        // 新 API：WindowInsets
        val method = ObReflect.findMethodExact(listenerClass, "onComputeInternalInsets", WindowInsets::class.java)
        if (method != null) {
            val ok = ObHook.hookMethod(
                "mback.navbar.onComputeInternalInsets",
                listenerClass,
                "onComputeInternalInsets",
                WindowInsets::class.java
            ) { call ->
                val original = call.proceed()
                patchTouchableRegionInsets(original) ?: original
            }
            if (ok) {
                synchronized(lock) { insetsHookInstalled = true }
                ObLog.i("nav bar touchable-region hook installed on " + listenerClass.name + " (WindowInsets)")
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------ 触摸区域

    /**
     * 老 API 形态：把 InternalInsetsInfo 的 touchableRegion 改成手势条区域。
     */
    private fun patchTouchableRegionInfo(info: Any?): Boolean {
        if (!desiredEnabled()) return false
        val target = info ?: return false
        val band = gestureBand() ?: return false
        return try {
            // Android 16 移除了 setTouchableRegion(...)，只保留 public final Region 字段 touchableRegion
            // 与包级字段 mTouchableInsets；直接改写 Region 内容 + 触摸类型（等价 coloros-mod 机制 3）。
            val regionField = target.javaClass.getField("touchableRegion")
            val region = regionField.get(target) ?: return false
            region.javaClass.getMethod(
                "set",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
            ).invoke(region, band[0], band[1], band[2], band[3])
            try {
                target.javaClass.getMethod("setTouchableInsets", Int::class.javaPrimitiveType)
                    .invoke(target, TOUCHABLE_INSETS_REGION)
            } catch (t: Throwable) {
                val insetsField = target.javaClass.getDeclaredField("mTouchableInsets")
                insetsField.isAccessible = true
                insetsField.setInt(target, TOUCHABLE_INSETS_REGION)
            }
            if (lastRegion == null || !lastRegion.contentEquals(band)) {
                lastRegion = band.clone()
                ObLog.v("touchable region set to " + band.joinToString(","))
            }
            true
        } catch (t: Throwable) {
            ObLog.v("touchable region patch failed: " + t)
            false
        }
    }

    /**
     * 新 API 形态：把 WindowInsets 的 touchableRegion 改成手势条区域。
     *
     * @return 新的 WindowInsets；无法处理时返回 null（保持原值）。
     */
    private fun patchTouchableRegionInsets(insets: Any?): WindowInsets? {
        if (!desiredEnabled()) return null
        val source = insets as? WindowInsets ?: return null
        if (Build.VERSION.SDK_INT < 30) return null
        val band = gestureBand() ?: return null
        val builder = regionBuilder ?: run {
            val b = createRegionBuilder(source) ?: return null
            regionBuilder = b
            b
        }
        return try {
            builder.setTouchableRegion(band[0], band[1], band[2], band[3])
            builder.setTouchableInsets(TOUCHABLE_INSETS_REGION)
            builder.build()
        } catch (t: Throwable) {
            ObLog.v("touchable region patch failed: " + t)
            null
        }
    }

    /**
     * 手势条触摸区（导航栏窗口坐标）。
     *
     * 尺寸：
     * - 宽度 = `mback_touch_region_width_px`（0 = 自动：手柄宽度 + 两侧容差）；
     * - 高度 = `mback_touch_region_height_px`（0 = 自动：导航栏窗口高度）。
     *
     * 位置：以手势条手柄为中心，超出窗口时夹回窗口内。
     *
     * 注意 ColorOS 的手势条手柄并不在导航栏窗口里（它是另一个窗口的自绘 View），
     * 所以手柄中心需要用屏幕坐标相减换算到导航栏窗口坐标系。
     */
    private fun gestureBand(): IntArray? {
        val root = navRoot ?: return null
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) return null
        val cfgWidth = ObSettingsClient.int(
            ObConfig.KEY_TOUCH_REGION_WIDTH_PX, ObConfig.DEFAULT_TOUCH_REGION_WIDTH_PX
        )
        val cfgHeight = ObSettingsClient.int(
            ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, ObConfig.DEFAULT_TOUCH_REGION_HEIGHT_PX
        )
        val padding = MBackViews.bandPaddingPx()
        // 「自动」= 手势条本身 + 两侧命中区域容差（与触摸反馈覆盖层同一套几何）。
        val auto = MBackViews.handleBandSizePx()
        val autoWidth = auto?.get(0)
            ?: (MBackViews.handleWidthPx().takeIf { it > 0 }?.plus(padding * 2) ?: (w / 3))
        val autoHeight = auto?.get(1) ?: (padding * 2 + 12)
        val regionWidth = (if (cfgWidth > 0) cfgWidth else autoWidth).coerceIn(1, w)
        val regionHeight = (if (cfgHeight > 0) cfgHeight else autoHeight).coerceIn(1, h)
        // 位置固定：始终贴在导航栏窗口的底部中间，滑块只改尺寸、不挪位置。
        val left = (w / 2 - regionWidth / 2).coerceIn(0, (w - regionWidth).coerceAtLeast(0))
        val top = (h - regionHeight).coerceIn(0, (h - regionHeight).coerceAtLeast(0))
        return intArrayOf(left, top, left + regionWidth, top + regionHeight)
    }

    /** 设置页是否正在拖动触摸区大小（决定指示框显不显示）。 */
    private fun overlayVisible(): Boolean {
        return ObSettingsClient.bool(ObConfig.KEY_OVERLAY_SHOW, ObConfig.DEFAULT_OVERLAY_SHOW)
    }

    /**
     * 刷新触摸区指示框（设置页调整大小时用来可视化）。
     *
     * @param transient true = 临时显示几秒；false = 按配置决定是否常驻
     */
    fun refreshTouchRegionOverlay() {
        try {
            val root = navRoot ?: return
            val band = gestureBand() ?: return
            // View 只能在主线程操作，这里切回主线程。
            root.post {
                MBackTouchRegionOverlay.show(root, band, describeBand(band))
            }
            val rootPos = IntArray(2)
            root.getLocationOnScreen(rootPos)
            val handleRect = MBackViews.handleScreenRect()
            ObLog.v(
                "touch region overlay refreshed: " + describeBand(band) +
                    " rootScreen=(" + rootPos[0] + "," + rootPos[1] + ")" +
                    " rootSize=" + root.width + "x" + root.height +
                    " handleScreen=" + (handleRect?.joinToString(",") ?: "null")
            )
        } catch (t: Throwable) {
            ObLog.w("touch region overlay refresh failed: " + t)
        }
    }

    private fun describeBand(band: IntArray): String {
        val width = band[2] - band[0]
        val height = band[3] - band[1]
        return "$width x $height px @(${band[0]},${band[1]})"
    }

    private fun createRegionBuilder(source: WindowInsets): RegionBuilder? {
        return try {
            val builderClass = Class.forName("android.view.WindowInsets\$Builder")
            val ctor = builderClass.getConstructor(WindowInsets::class.java)
            ctor.isAccessible = true
            val builder = ctor.newInstance(source) as Any
            val setRegion = builderClass.getDeclaredMethod(
                "setTouchableRegion",
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            val setInsets = builderClass.getDeclaredMethod(
                "setTouchableInsets",
                Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            RegionBuilder(builder, setRegion, setInsets)
        } catch (t: Throwable) {
            ObLog.v("WindowInsets.Builder reflection failed: " + t)
            null
        }
    }

    /** WindowInsets.Builder 的隐藏方法封装。 */
    private class RegionBuilder(
        private val builder: Any,
        private val setTouchableRegion: java.lang.reflect.Method,
        private val setTouchableInsets: java.lang.reflect.Method
    ) {
        fun setTouchableRegion(left: Int, top: Int, right: Int, bottom: Int) {
            setTouchableRegion.invoke(builder, left, top, right, bottom)
        }

        fun setTouchableInsets(type: Int) {
            setTouchableInsets.invoke(builder, type)
        }

        fun build(): WindowInsets {
            val method = builder.javaClass.getMethod("build")
            return method.invoke(builder) as WindowInsets
        }
    }

    // ------------------------------------------------------------------ flags

    private fun desiredEnabled(): Boolean =
        ObSettingsClient.bool(ObConfig.KEY_PREVENT_TOUCH_THROUGH, ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH)

    private fun isNavigationBarView(view: View): Boolean {
        val name = view.javaClass.name
        return (name.startsWith("com.android.systemui.navigationbar") ||
            name.startsWith("com.oplus.systemui.navigationbar") ||
            name.startsWith("com.oplusos.systemui.navigationbar")) && name.contains("NavigationBar")
    }

    private fun mutateFlags(view: View, params: WindowManager.LayoutParams, enabled: Boolean): Boolean {
        synchronized(lock) {
            val original = originalFlags.getOrPut(view) { params.flags }
            val target = if (enabled) {
                original and (FLAG_NOT_TOUCHABLE.inv() and FLAG_SLIPPERY.inv())
            } else {
                original
            }
            applied = enabled
            if (params.flags == target) return false
            params.flags = target
            return true
        }
    }

    private fun reapply(view: View) {
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        if (!isNavigationBarView(view)) return
        if (!mutateFlags(view, params, desiredEnabled())) return
        try {
            val wm = view.context.getSystemService(WindowManager::class.java)
            wm?.updateViewLayout(view, params)
            ObLog.v("nav window flags re-applied view=${view.javaClass.simpleName}")
        } catch (t: Throwable) {
            ObLog.w("nav window updateViewLayout failed", t)
        }
    }

    private fun rememberNavRoot(view: View) {
        val root = try {
            view.rootView
        } catch (t: Throwable) {
            view
        }
        synchronized(lock) {
            if (navRoot !== root) navRoot = root
        }
    }

    private fun applyToKnownWindows(enabled: Boolean) {
        val root = navRoot ?: return
        try {
            val params = root.layoutParams as? WindowManager.LayoutParams ?: return
            if (!mutateFlags(root, params, enabled)) return
            val wm = root.context.getSystemService(WindowManager::class.java)
            wm?.updateViewLayout(root, params)
            ObLog.i("nav window touch target " + (if (enabled) "enabled" else "disabled"))
        } catch (t: Throwable) {
            ObLog.w("nav window reapply failed", t)
        }
    }
}
