package io.github.haperwu.oback.hook

import android.view.View
import android.view.ViewGroup
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObReflect
import io.github.haperwu.oback.core.ObSettingsClient

/**
 * SystemUI 视图树辅助方法。
 *
 * 目标类名与 coloros-mod 保持一致：
 * - `com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle`（手势条手柄）
 * - `com.android.systemui.navigationbar.views.NavigationBarView`（导航栏 View）
 */
internal object MBackViews {

    const val HANDLE_CLASS = "com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle"
    const val NAV_BAR_VIEW_CLASS = "com.android.systemui.navigationbar.views.NavigationBarView"

    /**
     * 缓存的手柄 View。
     *
     * 手柄不会在运行期更换，缓存后可以避免每次触摸都遍历整棵视图树
     * （NavigationBarFrame.dispatchTouchEvent 会收到导航栏窗口内的每一个事件）。
     */
    @Volatile
    private var cachedHandle: View? = null

    /** 在视图树中递归查找手势条手柄。 */
    fun findHandle(root: View?): View? {
        if (root == null) return null
        cachedHandle?.let { cached ->
            if (cached.isAttachedToWindow) return cached
            cachedHandle = null
        }
        val direct = searchHandle(root)
        if (direct != null) {
            cachedHandle = direct
            return direct
        }
        // 手柄不一定挂在 NavigationBarFrame 下，退回到窗口根视图再找一次
        val rootView = try {
            root.rootView
        } catch (t: Throwable) {
            null
        }
        if (rootView != null && rootView !== root) {
            val found = searchHandle(rootView)
            if (found != null) {
                cachedHandle = found
                return found
            }
        }
        return null
    }

    /** 记住手柄（手柄通道拿到时调用）。 */
    fun rememberHandle(handle: View) {
        cachedHandle = handle
    }

    private fun searchHandle(v: View): View? {
        if (v.javaClass.name == HANDLE_CLASS) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                searchHandle(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /** 向上查找导航栏 View（NavigationBarView）。 */
    fun findNavBarView(view: View?): Any? {
        var current: Any? = view
        var depth = 0
        while (current != null && depth < 16) {
            if (current is View && current.javaClass.name == NAV_BAR_VIEW_CLASS) return current
            current = if (current is View) current.parent else null
            depth++
        }
        return null
    }

    /** 通知栏/控制中心是否已展开（展开时不处理手势，避免误触）。 */
    fun isShadeExpanded(navBarView: Any?): Boolean {
        if (navBarView == null) return false
        return try {
            val interactor = ObReflect.getObjectField(navBarView, "mPanelExpansionInteractor") ?: return false
            val expanded = ObReflect.callBooleanMethod(interactor, "isFullyExpanded")
            val partial = ObReflect.callBooleanMethod(interactor, "isPanelExpanded")
            expanded == true || partial == true
        } catch (t: Throwable) {
            false
        }
    }

    /** 手柄是否在导航栏中可见。 */
    fun isHandleVisible(handle: View): Boolean = try {
        handle.isAttachedToWindow && handle.isShown && handle.windowVisibility == View.VISIBLE
    } catch (t: Throwable) {
        false
    }

    /** 手势命中区域在左右两侧的额外容差（px）。 */
    fun bandPaddingPx(): Int {
        val dp = ObSettingsClient.int(ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
        val density = try {
            cachedHandle?.resources?.displayMetrics?.density ?: 3f
        } catch (t: Throwable) {
            3f
        }
        return kotlin.math.round(dp * density).toInt()
    }

    /** 手柄在屏幕上的位置与尺寸（x, y, w, h）；取不到时返回 null。 */
    fun handleScreenRect(): IntArray? {
        val handle = cachedHandle?.takeIf { it.isAttachedToWindow } ?: return null
        return try {
            val pos = IntArray(2)
            handle.getLocationOnScreen(pos)
            intArrayOf(pos[0], pos[1], handle.width, handle.height)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * 「手势条 + 命中区域容差」在 [root] 坐标系里的矩形。
     *
     * 与触摸反馈覆盖层（`MBackRipple`）用的是同一套几何：
     * 宽 = 手柄宽 + 2×容差，高 = 手柄条高（`mHeight`）+ 2×容差，
     * 中心点按手柄在窗口内的位置计算。
     *
     * @return intArrayOf(left, top, right, bottom)，取不到时返回 null
     */
    /**
     * 手势条「本体 + 命中区域容差」的尺寸（px）：[宽, 高]。
     *
     * 手柄在运行期不会换，尺寸量一次就固定下来（缓存），不再反复测量；
     * 只有手柄实例被换掉或命中区域容差变化时才重新测量。
     */
    fun handleBandSizePx(): IntArray? {
        val handle = cachedHandle?.takeIf { it.isAttachedToWindow } ?: return null
        val padding = bandPaddingPx()
        return try {
            // 只有真正的手势条手柄才有 mHeight（导航栏容器没有），
            // 拿不到就说明还没轮到真手柄，这次不测量、也不缓存，下次再测。
            val barHeight = ObReflect.getIntField(handle, "mHeight")?.takeIf { it > 0 } ?: return null
            val handleWidth = handle.width
            if (handleWidth <= 0) return null
            // 键里带上实测尺寸：手柄尺寸变了才重新测量，否则一直沿用同一份结果。
            val key = "${System.identityHashCode(handle)}:$padding:$handleWidth:$barHeight"
            cachedBandSize?.let { (cached, cachedKey) ->
                if (cachedKey == key) return cached
            }
            val size = intArrayOf(handleWidth + padding * 2, barHeight + padding * 2)
            cachedBandSize = size to key
            size
        } catch (t: Throwable) {
            null
        }
    }

    @Volatile
    private var cachedBandSize: Pair<IntArray, String>? = null

    /** 手柄宽度（px）；取不到时返回 0。 */
    fun handleWidthPx(): Int {
        val handle = cachedHandle?.takeIf { it.isAttachedToWindow } ?: return 0
        return try {
            handle.width
        } catch (t: Throwable) {
            0
        }
    }

    /**
     * 手柄中心点相对 [root] 的坐标（px）。
     *
     * 手柄（`OplusNavigationHandle`）并不在导航栏窗口里 —— 它是另一个窗口里的自绘 View，
     * 所以这里用「屏幕坐标相减」把它的位置换算到 [root]（导航栏窗口）的坐标系里。
     *
     * @return intArrayOf(centerX, centerY)，取不到时返回 null
     */
    fun handleCenterRelativeTo(root: View): IntArray? {
        val handle = cachedHandle?.takeIf { it.isAttachedToWindow } ?: return null
        return try {
            val handlePos = IntArray(2)
            val rootPos = IntArray(2)
            handle.getLocationOnScreen(handlePos)
            root.getLocationOnScreen(rootPos)
            intArrayOf(
                handlePos[0] + handle.width / 2 - rootPos[0],
                handlePos[1] + handle.height / 2 - rootPos[1]
            )
        } catch (t: Throwable) {
            null
        }
    }
}
