package io.github.haperwu.oback.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObRemoteSettings
import io.github.haperwu.oback.core.ObTheme

/**
 * 配置界面的共享状态模型。
 *
 * MD3 与 Miuix 两套界面渲染的是同一份状态，因此：
 * - 切换主题只是换掉渲染层，配置值、开关状态完全一致；
 * - 主题切换是纯 Compose 状态变化（[themeStyle]），重组即生效，**不需要重启 Activity**。
 *
 * 所有写操作都会同步落到设备保护存储的 SharedPreferences，并通过
 * [ObConfig.notifyChanged] + [ObRemoteSettings.publishCurrent] 推送给被 Hook 的进程。
 */
class ObSettingsState(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = ObConfig.prefs(appContext)

    // --------------------------------------------------------------- 主题

    /** 当前设计风格（MD3 / Miuix）。改变它会立刻触发重组。 */
    var themeStyle by mutableIntStateOf(ObTheme.readStyle(prefs))
        private set

    // --------------------------------------------------------------- 开关

    var enabled by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
    )
        private set

    var vibrate by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
    )
        private set

    var antiMisfire by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
    )
        private set

    var preventTouchThrough by mutableStateOf(
        ObConfig.readBool(
            prefs,
            ObConfig.KEY_PREVENT_TOUCH_THROUGH,
            ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
        )
    )
        private set

    var logEnabled by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
    )
        private set

    /** 手势条触摸反馈（涟漪光晕）。 */
    var rippleEnabled by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_RIPPLE, ObConfig.DEFAULT_RIPPLE)
    )
        private set

    // --------------------------------------------------------------- 动作

    var actionTap by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
    )
        private set

    var actionDoubleTap by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
    )
        private set

    var actionPress by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
    )
        private set

    var actionLongPress by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
    )
        private set

    // --------------------------------------------------------------- 参数

    var doubleTapInterval by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL)
    )
        private set

    var pressThreshold by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD)
    )
        private set

    var bandPadding by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
    )
        private set

    // --------------------------------------------------------------- 写操作

    /** 切换设计风格：立即生效（重组）+ 持久化。 */
    fun updateThemeStyle(style: Int) {
        val normalized = if (style == ObTheme.STYLE_MIUIX) ObTheme.STYLE_MIUIX else ObTheme.STYLE_MD3
        if (normalized == themeStyle) return
        themeStyle = normalized
        save { putInt(ObTheme.KEY_THEME_STYLE, normalized) }
    }

    fun updateEnabled(value: Boolean) {
        enabled = value
        save { putBoolean(ObConfig.KEY_ENABLED, value) }
    }

    fun updateVibrate(value: Boolean) {
        vibrate = value
        save { putBoolean(ObConfig.KEY_VIBRATE, value) }
    }

    fun updateAntiMisfire(value: Boolean) {
        antiMisfire = value
        save { putBoolean(ObConfig.KEY_ANTI_MISFIRE, value) }
    }

    fun updatePreventTouchThrough(value: Boolean) {
        preventTouchThrough = value
        save { putBoolean(ObConfig.KEY_PREVENT_TOUCH_THROUGH, value) }
    }

    fun updateLogEnabled(value: Boolean) {
        logEnabled = value
        save { putBoolean(ObConfig.KEY_LOG, value) }
    }

    fun updateRippleEnabled(value: Boolean) {
        rippleEnabled = value
        save { putBoolean(ObConfig.KEY_RIPPLE, value) }
    }

    fun updateActionTap(value: Int) {
        actionTap = value
        save { putInt(ObConfig.KEY_ACTION_TAP, value) }
    }

    fun updateActionDoubleTap(value: Int) {
        actionDoubleTap = value
        save { putInt(ObConfig.KEY_ACTION_DOUBLE_TAP, value) }
    }

    fun updateActionPress(value: Int) {
        actionPress = value
        save { putInt(ObConfig.KEY_ACTION_PRESS, value) }
    }

    fun updateActionLongPress(value: Int) {
        actionLongPress = value
        save { putInt(ObConfig.KEY_ACTION_LONG_PRESS, value) }
    }

    /**
     * 拖动滑块时只更新界面，松手（onValueChangeFinished）才落盘，
     * 避免每移动 1dp 就写一次 SharedPreferences 并广播。
     */
    fun previewDoubleTapInterval(value: Int) {
        doubleTapInterval = value
    }

    fun previewPressThreshold(value: Int) {
        pressThreshold = value
    }

    fun previewBandPadding(value: Int) {
        bandPadding = value
    }

    fun commitDoubleTapInterval(value: Int) {
        doubleTapInterval = value
        save { putInt(ObConfig.KEY_DOUBLE_TAP_INTERVAL, value) }
    }

    fun commitPressThreshold(value: Int) {
        pressThreshold = value
        save { putInt(ObConfig.KEY_PRESS_THRESHOLD, value) }
    }

    fun commitBandPadding(value: Int) {
        bandPadding = value
        save { putInt(ObConfig.KEY_BAND_PADDING, value) }
    }

    /** 恢复全部默认值（包括主题风格）。 */
    fun resetDefaults() {
        prefs.edit()
            .putBoolean(ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
            .putInt(ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
            .putInt(ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
            .putInt(ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
            .putInt(ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
            .putInt(ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL)
            .putInt(ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD)
            .putInt(ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
            .putBoolean(ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
            .putBoolean(ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
            .putBoolean(
                ObConfig.KEY_PREVENT_TOUCH_THROUGH,
                ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
            )
            .putBoolean(ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
            .putBoolean(ObConfig.KEY_RIPPLE, ObConfig.DEFAULT_RIPPLE)
            .putInt(ObTheme.KEY_THEME_STYLE, ObTheme.DEFAULT_THEME_STYLE)
            .apply()

        // 重新读回，保证界面与磁盘一致
        themeStyle = ObTheme.readStyle(prefs)
        enabled = ObConfig.readBool(prefs, ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
        actionTap = ObConfig.readInt(prefs, ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
        actionDoubleTap =
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
        actionPress =
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
        actionLongPress =
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
        doubleTapInterval =
            ObConfig.readInt(prefs, ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL)
        pressThreshold =
            ObConfig.readInt(prefs, ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD)
        bandPadding =
            ObConfig.readInt(prefs, ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
        vibrate = ObConfig.readBool(prefs, ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
        antiMisfire = ObConfig.readBool(prefs, ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
        preventTouchThrough = ObConfig.readBool(
            prefs,
            ObConfig.KEY_PREVENT_TOUCH_THROUGH,
            ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
        )
        logEnabled = ObConfig.readBool(prefs, ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
        rippleEnabled = ObConfig.readBool(prefs, ObConfig.KEY_RIPPLE, ObConfig.DEFAULT_RIPPLE)

        publish()
    }

    // --------------------------------------------------------------- 内部

    private inline fun save(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        publish()
    }

    /**
     * 把最新配置推送给被 Hook 的进程。
     *
     * 三条通道一起用：框架远端配置（不依赖 App 进程）、显式广播（即时生效）、
     * ContentProvider notifyChange（与 coloros-mod 一致）。
     */
    private fun publish() {
        ObConfig.notifyChanged(appContext)
        ObRemoteSettings.publishCurrent(appContext)
    }
}
