package io.github.haperwu.oback.core

import android.content.Context
import android.content.SharedPreferences

/**
 * 配置项定义。
 *
 * 命名与语义尽量贴近参考工程 coloros-mod（`mback_enabled` 等），
 * 但在 mBack 之上补充了「单击 / 双击 / 按压 / 长按」四类动作与
 * 「震动 / 防误触 / 日志」开关。
 */
object ObConfig {

    /** SharedPreferences 文件名（与 coloros-mod 一致使用 "settings"）。 */
    const val PREF_NAME = "settings"

    /** 设置 Provider 授权名，SystemUI / system_server 通过它读取配置。 */
    const val AUTHORITY = "io.github.haperwu.oback.settings"

    /** Provider 中代表"全部配置"的 key。 */
    const val KEY_ALL = "__all__"

    /**
     * 框架远端配置（libxposed RemotePreferences）的分组名。
     *
     * 模块 App 通过 XposedService.getRemotePreferences(REMOTE_GROUP) 写入，
     * 被 Hook 的进程通过 XposedInterface.getRemotePreferences(REMOTE_GROUP) 读取。
     * 这条通道不依赖模块 App 进程存活，可以绕开 ColorOS 对后台拉起 App 的限制。
     */
    const val REMOTE_GROUP = "oback_settings"

    /** 模块 App 主动把配置推送给被 Hook 进程时使用的广播 action。 */
    const val ACTION_CONFIG_CHANGED = "io.github.haperwu.oback.action.CONFIG_CHANGED"

    /** 广播里携带配置值的 extra key（Bundle&lt;String, Int&gt;）。 */
    const val EXTRA_KEYS = "io.github.haperwu.oback.extra.KEYS"

    /** 广播里携带字符串型配置（自定义 shell 命令）的 extra key（Bundle&lt;String, String&gt;）。 */
    const val EXTRA_TEXT = "io.github.haperwu.oback.extra.TEXT"

    /** 推送配置的目标进程（ColorOS SystemUI）。 */
    const val TARGET_SYSTEMUI = "com.android.systemui"

    // ---------------- 配置项 key ----------------

    /** 总开关。 */
    const val KEY_ENABLED = "mback_enabled"

    /** 轻触/单击动作。 */
    const val KEY_ACTION_TAP = "mback_action_tap"

    /** 双击动作。 */
    const val KEY_ACTION_DOUBLE_TAP = "mback_action_double_tap"

    /** 按压（短按保持后松开）动作。 */
    const val KEY_ACTION_PRESS = "mback_action_press"

    /** 长按动作。 */
    const val KEY_ACTION_LONG_PRESS = "mback_action_long_press"

    /** 双击判定窗口（毫秒），0 表示不做双击检测、单击立即生效。 */
    const val KEY_DOUBLE_TAP_INTERVAL = "mback_double_tap_interval_ms"

    /** 按压动作的最小持续时间（毫秒）。 */
    const val KEY_PRESS_THRESHOLD = "mback_press_threshold_ms"

    /** 手势条命中区域在手柄左右两侧的额外容差（dp）。 */
    const val KEY_BAND_PADDING = "mback_band_padding_dp"

    /** 震动 / 触感反馈。 */
    const val KEY_VIBRATE = "mback_vibrate"

    /** 防误触（严格命中区域 + 多点触控取消）。 */
    const val KEY_ANTI_MISFIRE = "mback_anti_misfire"

    /**
     * 避免手势条触摸穿透到下层界面。
     *
     * 对应 coloros-mod 的 `gesture_touch_through_enabled`（那边是「允许穿透」，
     * 默认 false；这里语义取反为「阻止穿透」，默认 true）。
     */
    const val KEY_PREVENT_TOUCH_THROUGH = "mback_prevent_touch_through"

    /**
     * 手势条触摸反馈（涟漪光晕）。
     *
     * 对应 coloros-mod 的 `GestureHooks.MBackSurface`：在手柄位置画一圈白色光晕，
     * 让用户知道手势条已被按住。
     */
    const val KEY_RIPPLE = "mback_ripple_enabled"

    /** 详细日志。 */
    const val KEY_LOG = "mback_log"

    /**
     * 全部配置键（备份 / 还原用）。
     *
     * 导出 JSON 时按这个清单取值；导入时也只接受清单里的键，
     * 避免把未知键写进 SharedPreferences。
     */
    /**
     * 全部配置项的默认值。
     *
     * 同时用作「备份 / 还原」的清单：导出时按这里的键取值，
     * 导入时按这里的值类型（Boolean / Int / String）写回 SharedPreferences。
     */
    val DEFAULTS: Map<String, Any> = mapOf(
        KEY_ENABLED to DEFAULT_ENABLED,
        KEY_ACTION_TAP to DEFAULT_ACTION_TAP,
        KEY_ACTION_DOUBLE_TAP to DEFAULT_ACTION_DOUBLE_TAP,
        KEY_ACTION_PRESS to DEFAULT_ACTION_PRESS,
        KEY_ACTION_LONG_PRESS to DEFAULT_ACTION_LONG_PRESS,
        KEY_DOUBLE_TAP_INTERVAL to DEFAULT_DOUBLE_TAP_INTERVAL,
        KEY_PRESS_THRESHOLD to DEFAULT_PRESS_THRESHOLD,
        KEY_BAND_PADDING to DEFAULT_BAND_PADDING,
        KEY_VIBRATE to DEFAULT_VIBRATE,
        KEY_ANTI_MISFIRE to DEFAULT_ANTI_MISFIRE,
        KEY_PREVENT_TOUCH_THROUGH to DEFAULT_PREVENT_TOUCH_THROUGH,
        KEY_RIPPLE to DEFAULT_RIPPLE,
        KEY_LOG to DEFAULT_LOG,
        KEY_OVERLAY_SHOW to DEFAULT_OVERLAY_SHOW,
        KEY_TOUCH_REGION_WIDTH_PX to DEFAULT_TOUCH_REGION_WIDTH_PX,
        KEY_TOUCH_REGION_HEIGHT_PX to DEFAULT_TOUCH_REGION_HEIGHT_PX,
        KEY_KEEP_ALIVE to DEFAULT_KEEP_ALIVE,
        KEY_HIDE_ICON to DEFAULT_HIDE_ICON,
        KEY_CMD_TAP to "",
        KEY_CMD_DOUBLE_TAP to "",
        KEY_CMD_PRESS to "",
        KEY_CMD_LONG_PRESS to "",
        KEY_CMD_IDENTITY_TAP to DEFAULT_CMD_IDENTITY,
        KEY_CMD_IDENTITY_DOUBLE_TAP to DEFAULT_CMD_IDENTITY,
        KEY_CMD_IDENTITY_PRESS to DEFAULT_CMD_IDENTITY,
        KEY_CMD_IDENTITY_LONG_PRESS to DEFAULT_CMD_IDENTITY,
        KEY_LAUNCH_TAP to "",
        KEY_LAUNCH_DOUBLE_TAP to "",
        KEY_LAUNCH_PRESS to "",
        KEY_LAUNCH_LONG_PRESS to ""
    )

    /** 全部配置键（备份 / 还原用）。 */
    val ALL_KEYS: List<String> = DEFAULTS.keys.toList()

    // ---------------- 触摸区大小 ----------------

    /**
     * 「避免触摸穿透」的触摸区宽度（px）。
     *
     * 0 = 自动：跟随手势条手柄的宽度 + 两侧容差。
     * 非 0 时，触摸区是以手柄为中心、宽度为该值的矩形。
     */
    /**
     * 触摸区指示框是否处于「显示中」。
     *
     * 设置页拖动滑块时置 true（系统里实时显示红框），松手时置 false（立刻隐藏）。
     * 这个开关只用于显示控制，不影响触摸区本身的尺寸与位置。
     */
    const val KEY_OVERLAY_SHOW = "mback_overlay_show"

    const val KEY_TOUCH_REGION_WIDTH_PX = "mback_touch_region_width_px"

    /**
     * 「避免触摸穿透」的触摸区高度（px）。
     *
     * 0 = 自动：跟随导航栏窗口高度。
     */
    const val KEY_TOUCH_REGION_HEIGHT_PX = "mback_touch_region_height_px"

    /** 是否常驻显示触摸区指示框（调整大小时也会临时显示）。 */

    // ---------------- 保活服务 ----------------

    /**
     * 「保活服务」开关。
     *
     * 「用户身份 / root 身份」的自定义命令要委派到模块 App 进程执行，而 ColorOS 会
     * 拦截后台拉起模块 App（`OplusAppStartupManager: prevent start …`），导致
     * 「模块 App 不在后台 → 命令不执行」。打开本开关后，模块会启动一个前台服务
     * 让 App 进程常驻，命令随时都能委派过去。
     */
    const val KEY_KEEP_ALIVE = "mback_keep_alive_enabled"

    // ---------------- 隐藏桌面图标 ----------------

    /**
     * 「隐藏 OBack 自己的桌面图标」开关。
     *
     * 打开后模块 App 会被禁用 LAUNCHER 别名，桌面（以及应用抽屉）里
     * 就不再显示 OBack 的图标；模块本身照常工作，也仍能从
     * LSPosed 管理器里打开设置页。
     */
    const val KEY_HIDE_ICON = "mback_hide_icon_enabled"

    // ---------------- 自定义 shell 命令 ----------------

    /**
     * 「自定义 Shell」动作的命令（按手势槽位各一条）。
     *
     * 命令在**被 Hook 的进程**（ColorOS SystemUI，system 用户）中以
     * `sh -c "<命令>"` 执行，因此等价于以 system 权限运行脚本 ——
     * 只应填写自己信任的命令。
     */
    const val KEY_CMD_TAP = "mback_cmd_tap"
    const val KEY_CMD_DOUBLE_TAP = "mback_cmd_double_tap"
    const val KEY_CMD_PRESS = "mback_cmd_press"
    const val KEY_CMD_LONG_PRESS = "mback_cmd_long_press"

    // ---------------- 动作槽位 ----------------

    /** 槽位：轻触。 */
    const val SLOT_TAP = 0

    /** 槽位：双击。 */
    const val SLOT_DOUBLE_TAP = 1

    /** 槽位：按压。 */
    const val SLOT_PRESS = 2

    /** 槽位：长按。 */
    const val SLOT_LONG_PRESS = 3

    /** 槽位 → 自定义命令配置 key。 */
    val CMD_KEYS = arrayOf(KEY_CMD_TAP, KEY_CMD_DOUBLE_TAP, KEY_CMD_PRESS, KEY_CMD_LONG_PRESS)

    // ---------------- 自定义命令的执行身份（每个手势一个） ----------------

    /**
     * 「以系统 UI 进程中执行」：命令在 ColorOS SystemUI 进程内就地运行。
     *
     * ColorOS 16 上 SystemUI 以 `u0_aXXX`（普通应用 uid）运行，
     * 不是传统的 system 用户。
     */
    const val IDENTITY_SYSTEMUI = 0

    /** 「以用户身份执行」：命令在模块 App 进程内运行（普通应用权限）。 */
    const val IDENTITY_USER = 1

    /** 「以 root 权限执行」：命令在模块 App 进程内经 `su -c` 运行。 */
    const val IDENTITY_ROOT = 2

    const val KEY_CMD_IDENTITY_TAP = "mback_cmd_identity_tap"
    const val KEY_CMD_IDENTITY_DOUBLE_TAP = "mback_cmd_identity_double_tap"
    const val KEY_CMD_IDENTITY_PRESS = "mback_cmd_identity_press"
    const val KEY_CMD_IDENTITY_LONG_PRESS = "mback_cmd_identity_long_press"

    /** 与 [CMD_KEYS] 一一对应：手势槽位 → 执行身份配置 key。 */
    val CMD_IDENTITY_KEYS = arrayOf(
        KEY_CMD_IDENTITY_TAP,
        KEY_CMD_IDENTITY_DOUBLE_TAP,
        KEY_CMD_IDENTITY_PRESS,
        KEY_CMD_IDENTITY_LONG_PRESS
    )

    /** 默认执行身份：在 SystemUI 进程内执行。 */
    const val DEFAULT_CMD_IDENTITY = IDENTITY_SYSTEMUI

    // ---------------- 「启动应用」动作要拉起的包名（每个手势一个） ----------------

    const val KEY_LAUNCH_TAP = "mback_launch_tap"
    const val KEY_LAUNCH_DOUBLE_TAP = "mback_launch_double_tap"
    const val KEY_LAUNCH_PRESS = "mback_launch_press"
    const val KEY_LAUNCH_LONG_PRESS = "mback_launch_long_press"

    /** 与 [CMD_KEYS] 一一对应：手势槽位 → 要启动的应用包名。 */
    val LAUNCH_KEYS = arrayOf(KEY_LAUNCH_TAP, KEY_LAUNCH_DOUBLE_TAP, KEY_LAUNCH_PRESS, KEY_LAUNCH_LONG_PRESS)

    /**
     * 启动指定包名的命令。
     *
     * 模块的 shell 跑在 SystemUI 进程里，`am` / `cmd activity` 会因为
     * 「调用方不是 com.android.shell」被系统拒绝（实测 exit=255
     * `package=com.android.shell does not belong to uid=10235`），
     * 所以这里用 monkey 注入 —— 实测可以正常拉起应用。
     */
    fun launchCommand(packageName: String): String =
        "monkey -p $packageName -c android.intent.category.LAUNCHER 1"

    // ---------------- 动作编码 ----------------

    const val ACTION_NONE = 0
    const val ACTION_BACK = 1
    const val ACTION_HOME = 2
    const val ACTION_RECENTS = 3

    /** 自定义 shell 命令（由配置里的命令决定）。 */
    const val ACTION_CUSTOM = 4

    /** 「启动应用」：用设置里选好的包名拉起对应应用。 */
    const val ACTION_LAUNCH_APP = 5

    // ---------------- 默认值 ----------------

    const val DEFAULT_ENABLED = true
    const val DEFAULT_ACTION_TAP = ACTION_BACK
    const val DEFAULT_ACTION_DOUBLE_TAP = ACTION_HOME
    const val DEFAULT_ACTION_PRESS = ACTION_HOME
    const val DEFAULT_ACTION_LONG_PRESS = ACTION_HOME
    const val DEFAULT_DOUBLE_TAP_INTERVAL = 250
    const val DEFAULT_PRESS_THRESHOLD = 200
    const val DEFAULT_BAND_PADDING = 8
    const val DEFAULT_VIBRATE = true
    const val DEFAULT_ANTI_MISFIRE = true
    const val DEFAULT_PREVENT_TOUCH_THROUGH = true
    const val DEFAULT_RIPPLE = true
    const val DEFAULT_LOG = false
    const val DEFAULT_KEEP_ALIVE = true
    const val DEFAULT_OVERLAY_SHOW = false

    const val DEFAULT_TOUCH_REGION_WIDTH_PX = 0
    const val DEFAULT_TOUCH_REGION_HEIGHT_PX = 0
    const val DEFAULT_HIDE_ICON = false

    /**
     * 设备保护存储（direct boot）下的 SharedPreferences。
     * 与 coloros-mod 一致：被 Hook 的进程读取不了模块的 app_data，
     * 因此通过导出的 Provider 中转。
     */
    fun prefs(context: Context): SharedPreferences {
        val storage = try {
            context.createDeviceProtectedStorageContext()
        } catch (t: Throwable) {
            context
        }
        return storage.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    /** 把任意类型的偏好值折算成 int（供 Provider 传输）。 */
    fun toInt(value: Any?): Int = when (value) {
        null -> 0
        is Boolean -> if (value) 1 else 0
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }

    /** 读取 int 型配置，缺失时返回默认值。 */
    fun readInt(prefs: SharedPreferences, key: String, default: Int): Int {
        if (!prefs.contains(key)) return default
        return toInt(prefs.all[key])
    }

    /** 读取布尔型配置，缺失时返回默认值。 */
    fun readBool(prefs: SharedPreferences, key: String, default: Boolean): Boolean {
        if (!prefs.contains(key)) return default
        return when (val value = prefs.all[key]) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> value == "1" || value.equals("true", ignoreCase = true)
            else -> default
        }
    }

    /** 读取字符串型配置（自定义 shell 命令），缺失时返回默认值。 */
    fun readString(prefs: SharedPreferences, key: String, default: String = ""): String {
        if (!prefs.contains(key)) return default
        return prefs.all[key] as? String ?: default
    }

    /** 全部配置的通知 URI（被 Hook 的进程用它注册 ContentObserver）。 */
    fun notifyUri(): android.net.Uri =
        android.net.Uri.parse("content://$AUTHORITY/$KEY_ALL")

    /**
     * 通知被 Hook 的进程刷新配置。
     * 失败不影响功能：被 Hook 进程还有 5 秒轮询兜底。
     */
    fun notifyChanged(context: Context) {
        try {
            context.contentResolver.notifyChange(notifyUri(), null)
        } catch (t: Throwable) {
            // 忽略：轮询兜底会补上
        }
    }
}
