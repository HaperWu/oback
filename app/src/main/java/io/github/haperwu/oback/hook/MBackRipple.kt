package io.github.haperwu.oback.hook

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObReflect

/**
 * 手势条触摸反馈（涟漪覆盖层）。
 *
 * 对应参考工程 coloros-mod 的 `GestureHooks.MBackSurface`：
 * 在手柄所在的 FrameLayout 里插入一个透明的自绘 View，用 `RippleDrawable`
 * 在手势条位置画出一圈白色光晕，按下时显示、松手后等涟漪淡出再隐藏。
 *
 * 与 coloros-mod 的差异：
 * - coloros-mod 通过 `XposedHelpers.setAdditionalInstanceField` 存 Surface，
 *   这里用 `View.setTag(int, Object)`（app 私有 id），不依赖 Xposed 辅助 API；
 * - coloros-mod 在 `onAttachedToWindow` / `onLayout` 里预创建 Surface，
 *   ColorOS 16 的 `OplusNavigationHandle` 没有这两个方法，
 *   这里改为首次按下时惰性创建（效果一致，开销更低）；
 * - coloros-mod 的平板分支（TaskbarGestureHooks.getHandleBounds）不移植。
 *
 * 所有操作都有异常保护，失败只记日志，不影响系统。
 */
internal object MBackRipple {

    /** coloros-mod 的 `MBACK_RIPPLE_HIDE_DELAY_MS`：等涟漪淡出再隐藏覆盖层。 */
    private const val HIDE_DELAY_MS = 280L

    /** 按下时显示涟漪。 */
    fun show(handle: View) {
        try {
            val surface = ensureSurface(handle) ?: return
            surface.update()
            surface.showAnimated()
            ObLog.v(
                "ripple shown host=${surface.hostName()} size=${surface.layoutWidth()}x${surface.layoutHeight()} " +
                    "at (${surface.x.toInt()},${surface.y.toInt()})"
            )
        } catch (t: Throwable) {
            ObLog.v("ripple show failed: $t")
        }
    }

    /** 松手 / 取消时隐藏（延迟一帧以上让涟漪淡出）。 */
    fun hide(handle: View) {
        try {
            surfaceOf(handle)?.hideAnimated()
        } catch (t: Throwable) {
            ObLog.v("ripple hide failed: $t")
        }
    }

    /** 模块关闭或视图销毁时彻底移除覆盖层。 */
    fun remove(handle: View) {
        try {
            val surface = surfaceOf(handle) ?: return
            surface.removeCallbacks(surface.hideRunnable)
            (surface.parent as? ViewGroup)?.removeView(surface)
            handle.setTag(R.id.oback_ripple_surface, null)
        } catch (t: Throwable) {
            ObLog.v("ripple remove failed: $t")
        }
    }

    private fun surfaceOf(handle: View): RippleSurface? =
        handle.getTag(R.id.oback_ripple_surface) as? RippleSurface

    private fun ensureSurface(handle: View): RippleSurface? {
        surfaceOf(handle)?.let { return it }
        val host = findHost(handle) ?: run {
            ObLog.v("ripple skipped: no FrameLayout host for handle")
            return null
        }
        val surface = RippleSurface(handle, host)
        surface.visibility = View.INVISIBLE
        val lp = FrameLayout.LayoutParams(1, 1)
        // index 0：盖在手柄下面，只做背景光晕，不遮挡手柄本身。
        host.addView(surface, 0, lp)
        handle.setTag(R.id.oback_ripple_surface, surface)
        return surface
    }

    /**
     * 找到覆盖层要插入的宿主：手柄向上最近的 FrameLayout，
     * 优先选择类名包含 `NavigationBarFrame` 的那个（与 coloros-mod 一致）。
     */
    private fun findHost(view: View): FrameLayout? {
        var parent = view.parent
        var fallback: FrameLayout? = null
        var depth = 0
        while (parent is View && depth < 16) {
            if (parent is FrameLayout) {
                if (fallback == null) fallback = parent
                if (parent.javaClass.name.contains("NavigationBarFrame")) return parent
            }
            parent = parent.parent
            depth++
        }
        return fallback
    }

    /**
     * 涟漪覆盖层。
     *
     * 背景是 `RippleDrawable`（content 为空，只有涟漪层），
     * 遮罩是白色圆角矩形（圆角 1000px ≈ 胶囊形）。
     */
    private class RippleSurface(
        private val source: View,
        private val host: FrameLayout
    ) : View(source.context) {

        val hideRunnable = Runnable { visibility = INVISIBLE }

        init {
            val mask = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 1000f
            }
            background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(64, 255, 255, 255)),
                null,
                mask
            )
            alpha = 1f
            setWillNotDraw(true)
        }

        fun showAnimated() {
            removeCallbacks(hideRunnable)
            alpha = 1f
            visibility = VISIBLE
            (background as? RippleDrawable)?.setHotspot(width / 2f, height / 2f)
            isPressed = true
        }

        fun hideAnimated() {
            isPressed = false
            removeCallbacks(hideRunnable)
            postDelayed(hideRunnable, HIDE_DELAY_MS)
        }

        /** 宿主 View 的类名（日志用）。 */
        fun hostName(): String = host.javaClass.simpleName

        /** 按手柄实际位置与尺寸摆放覆盖层（与 coloros-mod 的 update() 一致）。 */
        /** 覆盖层实际布局的宽高（视图本身要等 layout 才有 size，这里用计算值）。 */
        fun layoutWidth(): Int = layoutParams?.width ?: width

        fun layoutHeight(): Int = layoutParams?.height ?: height

        fun update() {
            if (parent !== host) return
            val padding = MBackViews.bandPaddingPx()
            val barHeight = ObReflect.getIntField(source, "mHeight") ?: source.height
            val handleBottom = ObReflect.getIntField(source, "mHandleBottom") ?: 0
            val width = source.width + padding * 2
            val height = barHeight + padding * 2
            val lp = layoutParams as? FrameLayout.LayoutParams ?: return
            if (lp.width != width || lp.height != height) {
                lp.width = width
                lp.height = height
                layoutParams = lp
            }
            val sourceLocation = IntArray(2)
            val hostLocation = IntArray(2)
            source.getLocationInWindow(sourceLocation)
            host.getLocationInWindow(hostLocation)
            val centerX = (sourceLocation[0] - hostLocation[0]) + source.width / 2
            val centerY = (sourceLocation[1] - hostLocation[1]) +
                source.height - handleBottom - barHeight / 2
            x = centerX - width / 2f
            y = centerY - height / 2f
            invalidate()
        }
    }
}
