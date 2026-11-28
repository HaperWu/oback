package io.github.haperwu.oback.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.haperwu.oback.core.ObBackup
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObKeepAliveService
import io.github.haperwu.oback.core.ObLauncherIcon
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

    /** 「隐藏 OBack 自己的桌面图标」开关。 */
    var hideIconEnabled by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_HIDE_ICON, ObConfig.DEFAULT_HIDE_ICON)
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

    // --------------------------------------------------------------- 自定义命令

    /** 自定义 shell 命令：轻触。 */
    /** 「启动应用」动作选中的应用包名（每个手势一个）。 */
    var launchTapPkg by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_TAP))
    var launchDoubleTapPkg by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_DOUBLE_TAP))
    var launchPressPkg by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_PRESS))
    var launchLongPressPkg by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_LONG_PRESS))

    var cmdTap by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_CMD_TAP))
        private set

    /** 自定义 shell 命令：双击。 */
    var cmdDoubleTap by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_CMD_DOUBLE_TAP))
        private set

    /** 自定义 shell 命令：按压。 */
    var cmdPress by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_CMD_PRESS))
        private set

    /** 自定义 shell 命令：长按。 */
    var cmdLongPress by mutableStateOf(ObConfig.readString(prefs, ObConfig.KEY_CMD_LONG_PRESS))
        private set

    /** 自定义命令的执行身份：轻触。 */
    var cmdIdentityTap by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
    )
        private set

    /** 自定义命令的执行身份：双击。 */
    var cmdIdentityDoubleTap by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_DOUBLE_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
    )
        private set

    /** 自定义命令的执行身份：按压。 */
    var cmdIdentityPress by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
    )
        private set

    /** 自定义命令的执行身份：长按。 */
    var cmdIdentityLongPress by mutableIntStateOf(
        ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_LONG_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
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

    fun updateHideIconEnabled(value: Boolean) {
        hideIconEnabled = value
        // 立刻生效：禁用 / 启用 LAUNCHER 别名。
        ObLauncherIcon.apply(appContext, value)
        save { putBoolean(ObConfig.KEY_HIDE_ICON, value) }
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

    fun updateLaunchTap(pkg: String) = updateLaunchPkg(ObConfig.KEY_LAUNCH_TAP, pkg) { launchTapPkg = it }

    fun updateLaunchDoubleTap(pkg: String) =
        updateLaunchPkg(ObConfig.KEY_LAUNCH_DOUBLE_TAP, pkg) { launchDoubleTapPkg = it }

    fun updateLaunchPress(pkg: String) = updateLaunchPkg(ObConfig.KEY_LAUNCH_PRESS, pkg) { launchPressPkg = it }

    fun updateLaunchLongPress(pkg: String) =
        updateLaunchPkg(ObConfig.KEY_LAUNCH_LONG_PRESS, pkg) { launchLongPressPkg = it }

    private inline fun updateLaunchPkg(key: String, pkg: String, apply: (String) -> Unit) {
        apply(pkg)
        save { putString(key, pkg) }
    }

    fun updateCmdTap(value: String) {
        if (value == cmdTap) return
        cmdTap = value
        save { putString(ObConfig.KEY_CMD_TAP, value) }
    }

    fun updateCmdDoubleTap(value: String) {
        if (value == cmdDoubleTap) return
        cmdDoubleTap = value
        save { putString(ObConfig.KEY_CMD_DOUBLE_TAP, value) }
    }

    fun updateCmdPress(value: String) {
        if (value == cmdPress) return
        cmdPress = value
        save { putString(ObConfig.KEY_CMD_PRESS, value) }
    }

    fun updateCmdLongPress(value: String) {
        if (value == cmdLongPress) return
        cmdLongPress = value
        save { putString(ObConfig.KEY_CMD_LONG_PRESS, value) }
    }

    /** 更新某个手势槽位的自定义命令执行身份。 */
    fun updateCmdIdentity(slot: Int, identity: Int) {
        val key = ObConfig.CMD_IDENTITY_KEYS.getOrNull(slot) ?: return
        when (slot) {
            ObConfig.SLOT_TAP -> if (cmdIdentityTap == identity) return
            ObConfig.SLOT_DOUBLE_TAP -> if (cmdIdentityDoubleTap == identity) return
            ObConfig.SLOT_PRESS -> if (cmdIdentityPress == identity) return
            ObConfig.SLOT_LONG_PRESS -> if (cmdIdentityLongPress == identity) return
        }
        when (slot) {
            ObConfig.SLOT_TAP -> cmdIdentityTap = identity
            ObConfig.SLOT_DOUBLE_TAP -> cmdIdentityDoubleTap = identity
            ObConfig.SLOT_PRESS -> cmdIdentityPress = identity
            ObConfig.SLOT_LONG_PRESS -> cmdIdentityLongPress = identity
        }
        save { putInt(key, identity) }
        syncKeepAlive()
    }

    // --------------------------------------------------------------- 保活服务

    /**
     * 「保活服务」开关。
     *
     * 「用户身份 / root 身份」的命令要委派到模块 App 进程执行，而 ColorOS 会拦截
     * 后台拉起模块 App —— 模块 App 不在前台时 Provider 起不来，命令就不执行。
     * 打开本开关后模块会启动前台服务让 App 进程常驻。
     */
    // ------------------------------------------------- 触摸区大小（避免穿透）

    /** 「避免触摸穿透」的触摸区宽度（px）。0 = 自动（手柄宽度 + 两侧容差）。 */
    var touchRegionWidthPx by mutableIntStateOf(
        ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_WIDTH_PX, ObConfig.DEFAULT_TOUCH_REGION_WIDTH_PX
        )
    )
        private set

    /** 「避免触摸穿透」的触摸区高度（px）。0 = 自动（导航栏窗口高度）。 */
    var touchRegionHeightPx by mutableIntStateOf(
        ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, ObConfig.DEFAULT_TOUCH_REGION_HEIGHT_PX
        )
    )
        private set

    /** 是否常驻显示触摸区指示框。 */
    var touchRegionOverlay by mutableStateOf(
        ObConfig.readBool(
            prefs, ObConfig.KEY_TOUCH_REGION_OVERLAY, ObConfig.DEFAULT_TOUCH_REGION_OVERLAY
        )
    )
        private set

    fun updateTouchRegionWidthPx(value: Int) {
        val clamped = value.coerceAtLeast(0)
        if (touchRegionWidthPx == clamped) return
        touchRegionWidthPx = clamped
        save { putInt(ObConfig.KEY_TOUCH_REGION_WIDTH_PX, clamped) }
    }

    fun updateTouchRegionHeightPx(value: Int) {
        val clamped = value.coerceAtLeast(0)
        if (touchRegionHeightPx == clamped) return
        touchRegionHeightPx = clamped
        save { putInt(ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, clamped) }
    }

    fun updateTouchRegionOverlay(value: Boolean) {
        if (touchRegionOverlay == value) return
        touchRegionOverlay = value
        save { putBoolean(ObConfig.KEY_TOUCH_REGION_OVERLAY, value) }
    }

    var keepAliveEnabled by mutableStateOf(
        ObConfig.readBool(prefs, ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE)
    )
        private set

    /** 保活服务当前是否在运行（用于设置页显示状态）。 */
    var keepAliveRunning by mutableStateOf(ObKeepAliveService.running)
        private set

    /** 保活服务是否「需要」（有槽位用了非 SystemUI 身份）。 */
    val keepAliveNeeded: Boolean
        get() = cmdIdentityTap != ObConfig.IDENTITY_SYSTEMUI ||
            cmdIdentityDoubleTap != ObConfig.IDENTITY_SYSTEMUI ||
            cmdIdentityPress != ObConfig.IDENTITY_SYSTEMUI ||
            cmdIdentityLongPress != ObConfig.IDENTITY_SYSTEMUI

    fun updateKeepAliveEnabled(value: Boolean) {
        if (keepAliveEnabled == value) return
        keepAliveEnabled = value
        save { putBoolean(ObConfig.KEY_KEEP_ALIVE, value) }
        syncKeepAlive()
    }

    /**
     * 按当前配置启停保活服务。
     *
     * 只有「开关打开」且「至少有一个槽位用非 SystemUI 身份」时才需要保活。
     */
    fun syncKeepAlive() {
        val needed = keepAliveNeeded
        if (keepAliveEnabled && needed) {
            ObKeepAliveService.start(appContext)
        } else {
            ObKeepAliveService.stop(appContext)
        }
        keepAliveRunning = ObKeepAliveService.running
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
    // --------------------------------------------------------------- 备份 / 还原

    /** 把当前配置导出成 JSON 文件（写到 SAF 返回的 uri）。true = 成功。 */
    fun exportBackup(uri: android.net.Uri): Boolean = ObBackup.exportTo(appContext, uri, prefs)

    /** 从 JSON 文件还原配置，返回实际写入的项数（0 = 失败）。 */
    fun importBackup(uri: android.net.Uri): Int {
        val count = ObBackup.importFrom(appContext, uri, prefs)
        if (count > 0) {
            reloadFromPrefs()
            publish()
        }
        return count
    }

    /** 从磁盘重新读取全部配置（还原后刷新界面）。 */
    fun reloadFromPrefs() {
        themeStyle = ObTheme.readStyle(prefs)
        enabled = ObConfig.readBool(prefs, ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
        vibrate = ObConfig.readBool(prefs, ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
        antiMisfire =
            ObConfig.readBool(prefs, ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
        preventTouchThrough = ObConfig.readBool(
            prefs, ObConfig.KEY_PREVENT_TOUCH_THROUGH, ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
        )
        logEnabled = ObConfig.readBool(prefs, ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
        rippleEnabled = ObConfig.readBool(prefs, ObConfig.KEY_RIPPLE, ObConfig.DEFAULT_RIPPLE)
        hideIconEnabled =
            ObConfig.readBool(prefs, ObConfig.KEY_HIDE_ICON, ObConfig.DEFAULT_HIDE_ICON)
        touchRegionWidthPx = ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_WIDTH_PX, ObConfig.DEFAULT_TOUCH_REGION_WIDTH_PX
        )
        touchRegionHeightPx = ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, ObConfig.DEFAULT_TOUCH_REGION_HEIGHT_PX
        )
        touchRegionOverlay = ObConfig.readBool(
            prefs, ObConfig.KEY_TOUCH_REGION_OVERLAY, ObConfig.DEFAULT_TOUCH_REGION_OVERLAY
        )
        cmdTap = ObConfig.readString(prefs, ObConfig.KEY_CMD_TAP)
        cmdDoubleTap = ObConfig.readString(prefs, ObConfig.KEY_CMD_DOUBLE_TAP)
        cmdPress = ObConfig.readString(prefs, ObConfig.KEY_CMD_PRESS)
        cmdLongPress = ObConfig.readString(prefs, ObConfig.KEY_CMD_LONG_PRESS)
        cmdIdentityTap =
            ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
        cmdIdentityDoubleTap = ObConfig.readInt(
            prefs, ObConfig.KEY_CMD_IDENTITY_DOUBLE_TAP, ObConfig.DEFAULT_CMD_IDENTITY
        )
        cmdIdentityPress =
            ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
        cmdIdentityLongPress = ObConfig.readInt(
            prefs, ObConfig.KEY_CMD_IDENTITY_LONG_PRESS, ObConfig.DEFAULT_CMD_IDENTITY
        )
        launchTapPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_TAP)
        launchDoubleTapPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_DOUBLE_TAP)
        launchPressPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_PRESS)
        launchLongPressPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_LONG_PRESS)
        keepAliveEnabled =
            ObConfig.readBool(prefs, ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE)
        ObLauncherIcon.apply(appContext, hideIconEnabled)
        syncKeepAlive()
    }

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
            .putBoolean(ObConfig.KEY_HIDE_ICON, ObConfig.DEFAULT_HIDE_ICON)
            .putInt(ObTheme.KEY_THEME_STYLE, ObTheme.DEFAULT_THEME_STYLE)
            .putString(ObConfig.KEY_CMD_TAP, "")
            .putString(ObConfig.KEY_CMD_DOUBLE_TAP, "")
            .putString(ObConfig.KEY_CMD_PRESS, "")
            .putString(ObConfig.KEY_CMD_LONG_PRESS, "")
            .putInt(ObConfig.KEY_CMD_IDENTITY_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
            .putInt(ObConfig.KEY_CMD_IDENTITY_DOUBLE_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
            .putInt(ObConfig.KEY_CMD_IDENTITY_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
            .putInt(ObConfig.KEY_CMD_IDENTITY_LONG_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
            .putString(ObConfig.KEY_LAUNCH_TAP, "")
            .putString(ObConfig.KEY_LAUNCH_DOUBLE_TAP, "")
            .putString(ObConfig.KEY_LAUNCH_PRESS, "")
            .putString(ObConfig.KEY_LAUNCH_LONG_PRESS, "")
            .putBoolean(ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE)
            .putInt(ObConfig.KEY_TOUCH_REGION_WIDTH_PX, ObConfig.DEFAULT_TOUCH_REGION_WIDTH_PX)
            .putInt(ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, ObConfig.DEFAULT_TOUCH_REGION_HEIGHT_PX)
            .putBoolean(
                ObConfig.KEY_TOUCH_REGION_OVERLAY, ObConfig.DEFAULT_TOUCH_REGION_OVERLAY
            )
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
        hideIconEnabled =
            ObConfig.readBool(prefs, ObConfig.KEY_HIDE_ICON, ObConfig.DEFAULT_HIDE_ICON)
        cmdTap = ObConfig.readString(prefs, ObConfig.KEY_CMD_TAP)
        cmdDoubleTap = ObConfig.readString(prefs, ObConfig.KEY_CMD_DOUBLE_TAP)
        cmdPress = ObConfig.readString(prefs, ObConfig.KEY_CMD_PRESS)
        cmdLongPress = ObConfig.readString(prefs, ObConfig.KEY_CMD_LONG_PRESS)
        cmdIdentityTap =
            ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_TAP, ObConfig.DEFAULT_CMD_IDENTITY)
        cmdIdentityDoubleTap = ObConfig.readInt(
            prefs,
            ObConfig.KEY_CMD_IDENTITY_DOUBLE_TAP,
            ObConfig.DEFAULT_CMD_IDENTITY
        )
        cmdIdentityPress =
            ObConfig.readInt(prefs, ObConfig.KEY_CMD_IDENTITY_PRESS, ObConfig.DEFAULT_CMD_IDENTITY)
        cmdIdentityLongPress = ObConfig.readInt(
            prefs,
            ObConfig.KEY_CMD_IDENTITY_LONG_PRESS,
            ObConfig.DEFAULT_CMD_IDENTITY
        )
        launchTapPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_TAP)
        launchDoubleTapPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_DOUBLE_TAP)
        launchPressPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_PRESS)
        launchLongPressPkg = ObConfig.readString(prefs, ObConfig.KEY_LAUNCH_LONG_PRESS)
        keepAliveEnabled =
            ObConfig.readBool(prefs, ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE)
        touchRegionWidthPx = ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_WIDTH_PX, ObConfig.DEFAULT_TOUCH_REGION_WIDTH_PX
        )
        touchRegionHeightPx = ObConfig.readInt(
            prefs, ObConfig.KEY_TOUCH_REGION_HEIGHT_PX, ObConfig.DEFAULT_TOUCH_REGION_HEIGHT_PX
        )
        touchRegionOverlay = ObConfig.readBool(
            prefs, ObConfig.KEY_TOUCH_REGION_OVERLAY, ObConfig.DEFAULT_TOUCH_REGION_OVERLAY
        )

        publish()
        syncKeepAlive()
    }

    init {
        // 重装 / 系统复位后，组件的启用状态可能与配置不一致，这里对齐一次。
        ObLauncherIcon.apply(appContext, hideIconEnabled)
        // 有槽位使用「用户身份 / root 身份」时，让模块 App 进程常驻，
        // 否则 ColorOS 会拦截后台拉起 Provider，导致命令不执行。
        syncKeepAlive()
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
