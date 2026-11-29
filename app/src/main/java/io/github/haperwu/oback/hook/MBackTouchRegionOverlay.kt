package io.github.haperwu.oback.hook

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.haperwu.oback.core.ObLog

/**
 * 「避免触摸穿透」的触摸区指示框。
 *
 * 用户在设置页调整触摸区宽/高（px）时，系统里需要**看得见**这个区域有多大，
 * 否则只能靠猜。这里在导航栏窗口里叠一层只画边框的 View，把触摸区框出来，
 * 并标注当前尺寸。
 *
 * - 指示框只是「画」在导航栏窗口上，**不消费触摸**（`onTouchEvent` 返回 false），
 *   所以不会影响手势条本身的点按与上滑；
 * - 调整大小时临时显示几秒；也可以在设置页打开「常驻显示」一直看着。
 */
internal object MBackTouchRegionOverlay {

    /** 临时显示时长（ms）。 */
    private const val AUTO_HIDE_MS = 4000L

    /** 当前指示框（挂在导航栏窗口的根视图上）。 */
    @Volatile
    private var overlay: RegionOverlayView? = null

    private val handler = Handler(Looper.getMainLooper())

    private val hideRunnable = Runnable {
        runCatching { overlay?.visibility = View.INVISIBLE }
    }

    /**
     * 显示 / 更新指示框。
     *
     * @param root 导航栏窗口的根视图
     * @param band 触摸区（导航栏窗口坐标：left, top, right, bottom）
     * @param text 标注文字（例如 "408 × 60 px"）
     */
    fun show(root: View, band: IntArray, text: String) {
        try {
            val view = ensureOverlay(root)
            view.update(band, text)
            view.visibility = View.VISIBLE
            // 只在调整大小的几秒内显示，随后自动隐藏。
            handler.removeCallbacks(hideRunnable)
            handler.postDelayed(hideRunnable, AUTO_HIDE_MS)
        } catch (t: Throwable) {
            ObLog.w("touch region overlay failed: " + t)
        }
    }

    /**
     * 隐藏指示框。
     *
     * 可能在配置线程被调用，View 的可见性必须在主线程改，
     * 所以统一 post 到主线程执行（否则会被 ViewRootImpl 拒绝）。
     */
    fun hide() {
        handler.removeCallbacks(hideRunnable)
        handler.post(hideRunnable)
    }

    private fun ensureOverlay(root: View): RegionOverlayView {
        overlay?.let { existing ->
            if (existing.parent === root) return existing
        }
        val view = RegionOverlayView(root.context)
        val params = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        (root as? ViewGroup)?.addView(view, params)
        overlay = view
        ObLog.v("touch region overlay attached")
        return view
    }

    /** 只画边框的指示层（不消费触摸）。 */
    private class RegionOverlayView(context: Context) : View(context) {

        private val rect = Rect()
        private var label = ""

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.argb(230, 255, 96, 96)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(48, 255, 96, 96)
        }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
            textSize = 34f
        }
        private val textShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(200, 0, 0, 0)
            textSize = 34f
        }

        init {
            setWillNotDraw(false)
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun update(band: IntArray, text: String) {
            rect.set(band[0], band[1], band[2], band[3])
            label = text
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (rect.isEmpty) return
            canvas.drawRect(rect, fill)
            canvas.drawRect(rect, stroke)
            val textY = (rect.top - 10f).coerceAtLeast(text.textSize + 4f)
            canvas.drawText(label, rect.left.toFloat(), textY, textShadow)
            canvas.drawText(label, rect.left.toFloat(), textY, text)
        }

        /** 指示框不参与触摸分发。 */
        override fun onTouchEvent(event: MotionEvent): Boolean = false
    }
}
