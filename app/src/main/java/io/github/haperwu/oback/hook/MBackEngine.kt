package io.github.haperwu.oback.hook

import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObSettingsClient
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * mBack 手势状态机。
 *
 * 复刻 coloros-mod 的 GestureHooks.handleMBackTouch 语义：
 * - DOWN 记录起点并挂起长按回调（长按阈值与系统一致）；
 * - MOVE 超过阈值（横向 20dp / 向上 20dp）判定为划动，取消本次手势；
 * - UP 时按按住时长分流到「单击 / 按压 / 长按」三种动作。
 *
 * 与 coloros-mod 的差异（有意为之）：
 * 1. 增加了双击识别（单击动作会延迟一个双击窗口再执行）；
 * 2. 不绘制手势条波纹覆盖层，避免向 SystemUI 插入自定义 View；
 * 3. 动作全部可配置，且新增「最近任务」动作。
 */
internal object MBackEngine {

    /** 动作来源通道。 */
    enum class Source { WINDOW, MONITOR, HANDLE }

    /** 动作类型。 */
    private const val ACTION_TAP = 0
    private const val ACTION_DOUBLE_TAP = 1
    private const val ACTION_PRESS = 2
    private const val ACTION_LONG_PRESS = 3

    /** 划动取消阈值（dp），与 coloros-mod 一致。 */
    private const val SWIPE_DP = 20f

    /** 防误触：屏幕左右边缘的保留宽度（dp），ColorOS 侧滑手势区。 */
    private const val EDGE_GUARD_DP = 24f

    /** 最近一次登记的手势 downTime，用于跨通道去重。 */
    private var lastGestureDownTime = 0L

    /** 两条通道（HANDLE 输入监听 / WINDOW 视图派发）去重的时间窗。 */
    private const val DUPLICATE_DOWN_WINDOW_MS = 80L

    private class Gesture(
        val downTime: Long,
        val handle: View,
        val source: Source,
        val downX: Float,
        val downY: Float
    ) {
        var cancelled = false
        var longPressed = false
        var longPressRunnable: Runnable? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private val gestures = HashMap<Long, Gesture>()

    private var pendingTap: Runnable? = null
    private var pendingTapTime = 0L

    /** 导航栏窗口是否可见（由 NavigationBarView.setWindowVisible 维护）。 */
    @Volatile
    var navWindowVisible: Boolean = true

    // ------------------------------------------------------------------ 入口

    /**
     * 导航栏窗口通道（NavigationBarFrame.dispatchTouchEvent）。
     *
     * 与 coloros-mod 的 hookGestureTouchWindow 一致：**模块接管这条流时直接把事件吃掉**
     * （coloros-mod 里对应 `param.setResult(true)`）。
     *
     * 这一点很关键：如果只跳过原生手柄逻辑而不消费事件，触摸会继续派发到下层应用窗口，
     * 导致下层界面误触（实测会误改配置页的 SeekBar）。
     *
     * @return true 表示模块接管了这条流，调用方应当消费事件、不再走原生派发。
     */
    fun onFrameTouch(root: View?, event: MotionEvent): Boolean {
        val handle = MBackViews.findHandle(root)
        if (handle == null) {
            ObLog.v("frame: handle not found in " + (root?.javaClass?.simpleName ?: "null"))
            return false
        }
        val downTime = event.downTime
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            process(handle, event, Source.WINDOW)
            // process() 内部命中手势条并登记后才会有 claim
            val owned = MBackClaims.owns(downTime)
            if (owned) {
                ObLog.v("frame claimed stream downTime=$downTime")
            }
            return owned
        }
        if (!MBackClaims.owns(downTime)) return false
        process(handle, event, Source.WINDOW)
        return true
    }

    /**
     * 输入监听通道（SideGestureDetector.onMotionEventImpl，Android 17+）。
     *
     * 监听器拿不到 View 的事件派发，因此这里只观察并登记 claim，不消费事件。
     */
    fun onMonitorTouch(handle: View, event: MotionEvent) {
        val downTime = event.downTime
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!enabled()) return
            process(handle, event, Source.MONITOR)
            MBackClaims.claim(downTime, MBackClaims.SOURCE_MONITOR)
        } else {
            if (!MBackClaims.owns(downTime)) return
            process(handle, event, Source.MONITOR)
        }
    }

    /**
     * 手柄通道（OplusNavigationHandle.handleValidTouchEvent）。
     *
     * 正常情况下事件已经在 [onFrameTouch] 被消费，原生手柄根本收不到 DOWN，
     * 这里只是兜底（例如某些 ROM 上没有 NavigationBarFrame）。
     *
     * @return true 表示模块接管了这条流，ColorOS 原生实现应当被跳过。
     */
    fun onHandleTouch(handle: View, event: MotionEvent): Boolean {
        val downTime = event.downTime
        MBackViews.rememberHandle(handle)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (MBackClaims.owns(downTime)) {
                    // 其它通道（窗口/监听）已接管：只吞掉原生，不重复处理
                    process(handle, event, Source.HANDLE)
                    return true
                }
                if (!enabled()) return false
                if (!inBand(handle, event)) return false
                process(handle, event, Source.HANDLE)
                MBackClaims.claim(downTime, MBackClaims.SOURCE_HANDLE)
                return true
            }

            else -> {
                if (!MBackClaims.owns(downTime)) return false
                process(handle, event, Source.HANDLE)
                return true
            }
        }
    }

    /** 导航栏窗口可见性变化时复位状态，避免残留手势。 */
    fun onNavWindowVisibilityChanged(visible: Boolean) {
        navWindowVisible = visible
        if (!visible) {
            reset()
            ObLog.v("nav window hidden, gestures reset")
        }
    }

    fun reset() {
        for (g in gestures.values) {
            g.longPressRunnable?.let { handler.removeCallbacks(it) }
            MBackRipple.hide(g.handle)
        }
        gestures.clear()
        pendingTap?.let { handler.removeCallbacks(it) }
        pendingTap = null
        MBackClaims.clear()
    }

    // -------------------------------------------------------------- 状态机

    private fun process(handle: View, event: MotionEvent, source: Source) {
        val downTime = event.downTime
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (gestures.containsKey(downTime)) return
                // 同一笔触摸可能同时从 HANDLE（输入监听）与 WINDOW（视图派发）两条通道进来，
                // 两条通道的 downTime 可能相差 1~2ms，这里按时间窗去重，避免动作触发两次。
                if (gestures.values.any { abs(it.downTime - downTime) <= DUPLICATE_DOWN_WINDOW_MS }) return
                // 上一次手势可能已经在 UP 时被移除，这里再按 downTime 记忆一次，
                // 防止同一次触摸从另一条通道再登记一遍（否则会被当成双击）。
                if (lastGestureDownTime != 0L &&
                    abs(lastGestureDownTime - downTime) <= DUPLICATE_DOWN_WINDOW_MS
                ) return
                if (!enabled()) return
                if (!MBackViews.isHandleVisible(handle)) return
                if (!inBand(handle, event)) return
                if (!passesSafety(handle, event)) return
                val g = Gesture(downTime, handle, source, event.rawX, event.rawY)
                gestures[downTime] = g
                lastGestureDownTime = downTime
                MBackClaims.claim(downTime, MBackClaims.SOURCE_WINDOW)
                if (source == Source.HANDLE) MBackClaims.claim(downTime, MBackClaims.SOURCE_HANDLE)
                if (source == Source.MONITOR) MBackClaims.claim(downTime, MBackClaims.SOURCE_MONITOR)
                scheduleLongPress(g)
                // 触摸反馈：手势条位置的涟漪光晕（coloros-mod 的 MBackSurface）
                if (rippleEnabled()) MBackRipple.show(handle)
                ObLog.v("down source=$source handle=${handle.javaClass.simpleName}")
            }

            MotionEvent.ACTION_MOVE -> {
                val g = gestures[downTime] ?: return
                if (g.cancelled) return
                val dx = event.rawX - g.downX
                val dy = event.rawY - g.downY
                val threshold = swipeThresholdPx(handle)
                if (abs(dx) > threshold || dy < -threshold) {
                    g.cancelled = true
                    cancelLongPress(g)
                    MBackRipple.hide(handle)
                    ObLog.v("gesture cancelled by swipe dx=$dx dy=$dy")
                }
            }

            MotionEvent.ACTION_UP -> {
                val g = gestures.remove(downTime) ?: return
                cancelLongPress(g)
                ObLog.v(
                    "up source=$source duration=${event.eventTime - g.downTime} " +
                        "gestureDown=${g.downTime} eventDown=${event.downTime} " +
                        "eventTime=${event.eventTime} cancelled=${g.cancelled} long=${g.longPressed}"
                )
                if (!g.cancelled) {
                    val duration = event.eventTime - g.downTime
                    val longTimeout = ViewConfiguration.getLongPressTimeout()
                    val pressThreshold = pressThresholdMs()
                    ObLog.v(
                        "classify duration=$duration pressThreshold=$pressThreshold " +
                            "longPressTimeout=$longTimeout"
                    )
                    when {
                        g.longPressed -> Unit // 长按已在阈值处触发
                        duration >= pressThreshold && duration < longTimeout ->
                            perform(g.handle, ACTION_PRESS, downTime)
                        duration < pressThreshold -> handleTap(g, event)
                        else -> perform(g.handle, ACTION_LONG_PRESS, downTime)
                    }
                }
                MBackClaims.release(downTime)
                MBackRipple.hide(g.handle)
            }

            MotionEvent.ACTION_CANCEL -> {
                val g = gestures.remove(downTime)
                if (g != null) {
                    cancelLongPress(g)
                    MBackRipple.hide(g.handle)
                    ObLog.v("gesture cancelled by system")
                }
                MBackClaims.release(downTime)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // 多点触控：判定为误触并取消
                val g = gestures[downTime] ?: return
                if (!g.cancelled) {
                    g.cancelled = true
                    cancelLongPress(g)
                    MBackRipple.hide(g.handle)
                    ObLog.v("gesture cancelled by multi-touch")
                }
            }
        }
    }

    private fun scheduleLongPress(g: Gesture) {
        val timeout = ViewConfiguration.getLongPressTimeout()
        val runnable = Runnable {
            val current = gestures[g.downTime]
            if (current !== g || g.cancelled || g.longPressed) return@Runnable
            g.longPressed = true
            ObLog.v("long press fired")
            perform(g.handle, ACTION_LONG_PRESS, g.downTime)
        }
        g.longPressRunnable = runnable
        val delay = (g.downTime + timeout) - android.os.SystemClock.uptimeMillis()
        handler.postDelayed(runnable, if (delay > 0) delay else 0L)
    }

    private fun cancelLongPress(g: Gesture) {
        g.longPressRunnable?.let { handler.removeCallbacks(it) }
        g.longPressRunnable = null
    }

    /** 单击 / 双击分流。 */
    private fun handleTap(g: Gesture, event: MotionEvent) {
        val now = event.eventTime
        val interval = doubleTapIntervalMs()
        val pending = pendingTap
        if (pending != null && now - pendingTapTime <= interval) {
            handler.removeCallbacks(pending)
            pendingTap = null
            ObLog.v("double tap")
            perform(g.handle, ACTION_DOUBLE_TAP, g.downTime)
            return
        }
        if (interval <= 0 || doubleTapAction() == ObConfig.ACTION_NONE) {
            perform(g.handle, ACTION_TAP, g.downTime)
            return
        }
        val runnable = Runnable {
            pendingTap = null
            perform(g.handle, ACTION_TAP, g.downTime)
        }
        pendingTap = runnable
        pendingTapTime = now
        handler.postDelayed(runnable, interval.toLong())
    }

    // ------------------------------------------------------------ 动作执行

    private fun perform(handle: View, kind: Int, downTime: Long) {
        val action = when (kind) {
            ACTION_TAP -> ObSettingsClient.int(ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
            ACTION_DOUBLE_TAP ->
                ObSettingsClient.int(ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
            ACTION_PRESS ->
                ObSettingsClient.int(ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
            else -> ObSettingsClient.int(ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
        }
        if (action == ObConfig.ACTION_NONE) {
            ObLog.i("action disabled by config: kind=$kind")
            return
        }
        MBackClaims.markConsumed(downTime)
        vibrate(handle, kind)
        ObLog.i("action=${actionName(action)} kind=$kind")
        if (action == ObConfig.ACTION_CUSTOM) {
            // 自定义 shell 命令：交给后台线程执行，绝不在这里阻塞手势线程。
            val slot = slotOf(kind)
            val command = ObSettingsClient.string(ObConfig.CMD_KEYS[slot], "")
            val identity = ObSettingsClient.int(
                ObConfig.CMD_IDENTITY_KEYS[slot],
                ObConfig.DEFAULT_CMD_IDENTITY
            )
            ShellRunner.run(command, "kind=$kind", identity)
            return
        }
        if (action == ObConfig.ACTION_LAUNCH_APP) {
            // 启动应用：走 monkey 注入（am 在应用 uid 下会被系统拒绝）。
            val slot = slotOf(kind)
            val pkg = ObSettingsClient.string(ObConfig.LAUNCH_KEYS[slot], "")
            if (pkg.isBlank()) {
                ObLog.i("launch app skipped: no package selected (kind=$kind)")
                return
            }
            ShellRunner.run(ObConfig.launchCommand(pkg), "kind=$kind launch=$pkg")
            return
        }
        MBackNavigator.navigate(handle, action)
    }

    /** 手势槽位 → 命令配置下标。 */
    private fun slotOf(kind: Int): Int = when (kind) {
        ACTION_TAP -> ObConfig.SLOT_TAP
        ACTION_DOUBLE_TAP -> ObConfig.SLOT_DOUBLE_TAP
        ACTION_PRESS -> ObConfig.SLOT_PRESS
        else -> ObConfig.SLOT_LONG_PRESS
    }

    private fun actionName(action: Int): String = when (action) {
        ObConfig.ACTION_BACK -> "BACK"
        ObConfig.ACTION_HOME -> "HOME"
        ObConfig.ACTION_RECENTS -> "RECENTS"
        ObConfig.ACTION_CUSTOM -> "CUSTOM"
        ObConfig.ACTION_LAUNCH_APP -> "LAUNCH_APP"
        else -> "NONE"
    }

    private fun vibrate(handle: View, kind: Int) {
        if (!vibrateEnabled()) return
        try {
            val constant = when (kind) {
                ACTION_LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
                ACTION_DOUBLE_TAP -> HapticFeedbackConstants.CONTEXT_CLICK
                else -> HapticFeedbackConstants.KEYBOARD_TAP
            }
            handle.performHapticFeedback(constant)
        } catch (t: Throwable) {
            ObLog.v("haptic failed: $t")
        }
    }

    // -------------------------------------------------------------- 命中判定

    /**
     * 手柄命中区域：手柄在屏幕上的水平范围 ± padding。
     * 与 coloros-mod 的 isInMBackBarRange 语义一致。
     */
    private fun inBand(handle: View, event: MotionEvent): Boolean {
        return try {
            val location = IntArray(2)
            handle.getLocationOnScreen(location)
            val padding = bandPaddingPx(handle)
            val left = location[0] - padding
            val right = location[0] + handle.width + padding
            val x = event.rawX
            val inX = x >= left && x <= right
            if (!inX) {
                ObLog.v("out of band x=$x left=$left right=$right")
            }
            inX
        } catch (t: Throwable) {
            ObLog.v("band check failed: $t")
            false
        }
    }

    /** 防误触检查。 */
    private fun passesSafety(handle: View, event: MotionEvent): Boolean {
        if (!antiMisfireEnabled()) return true
        if (!navWindowVisible) {
            ObLog.v("ignored: nav window hidden")
            return false
        }
        val navBarView = MBackViews.findNavBarView(handle)
        if (MBackViews.isShadeExpanded(navBarView)) {
            ObLog.v("ignored: shade expanded")
            return false
        }
        val edge = edgeGuardPx(handle)
        val width = handle.resources.displayMetrics.widthPixels
        val x = event.rawX
        if (x <= edge || x >= width - edge) {
            ObLog.v("ignored: edge gesture area x=$x")
            return false
        }
        return true
    }

    // -------------------------------------------------------------- 配置读取

    private fun enabled(): Boolean =
        ObSettingsClient.bool(ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)

    private fun vibrateEnabled(): Boolean =
        ObSettingsClient.bool(ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)

    private fun antiMisfireEnabled(): Boolean =
        ObSettingsClient.bool(ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)

    /** 手势条触摸反馈（涟漪）开关。 */
    private fun rippleEnabled(): Boolean =
        ObSettingsClient.bool(ObConfig.KEY_RIPPLE, ObConfig.DEFAULT_RIPPLE)

    private fun doubleTapIntervalMs(): Int =
        ObSettingsClient.int(ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL)

    private fun doubleTapAction(): Int =
        ObSettingsClient.int(ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)

    private fun pressThresholdMs(): Int =
        ObSettingsClient.int(ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD)

    private fun bandPaddingPx(handle: View): Int {
        val dp = ObSettingsClient.int(ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
        return (dp * density(handle)).roundToInt()
    }

    private fun swipeThresholdPx(handle: View): Float = SWIPE_DP * density(handle)

    private fun edgeGuardPx(handle: View): Float = EDGE_GUARD_DP * density(handle)

    private fun density(handle: View): Float = try {
        handle.resources.displayMetrics.density
    } catch (t: Throwable) {
        3f
    }
}
