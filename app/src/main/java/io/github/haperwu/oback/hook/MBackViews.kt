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
}
