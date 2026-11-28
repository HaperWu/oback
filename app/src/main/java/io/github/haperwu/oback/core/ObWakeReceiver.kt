package io.github.haperwu.oback.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Binder

/**
 * 「唤醒模块 App」的广播接收器。
 *
 * ## 为什么需要它
 *
 * 「用户身份 / root 身份」的自定义命令要委派到模块 App 进程执行，通道是模块自己的
 * ContentProvider。但有两种情况 Provider 不可用：
 *
 * 1. 模块 App 被**强制停止**（`am force-stop`）→ 包进入 stopped 状态，系统不会为它
 *    启动任何组件 → `Unknown authority`；
 * 2. ColorOS 的 `OplusAppStartupManager` 拦截「从后台拉起模块 App」→
 *    `prevent start io.github.haperwu.oback … by contentprovider com.android.systemui`。
 *
 * 被 Hook 的 SystemUI 进程可以用 **显式广播 + `FLAG_INCLUDE_STOPPED_PACKAGES`** 把模块
 * App 叫醒：广播会强制启动它的进程（即使包处于 stopped 状态），进程起来后 Provider
 * 也就注册好了，随后那一次委派就能成功。
 *
 * ## 安全
 *
 * 接收器是 exported 的（SystemUI 需要能发广播），但会校验
 * `Binder.getCallingUid()` 必须是 SystemUI 的 uid，其它调用方一律忽略。
 */
class ObWakeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val caller = Binder.getCallingUid()
        val systemUiUid = ObExec.systemUiUid(context)
        if (caller != systemUiUid && caller != android.os.Process.myUid()) {
            ObLog.w("wake-up broadcast ignored, caller uid=$caller")
            return
        }
        ObLog.i("wake-up broadcast received from uid=$caller")
        try {
            val prefs = ObConfig.prefs(context)
            val needed = ObConfig.CMD_IDENTITY_KEYS.any {
                ObConfig.readInt(prefs, it, ObConfig.DEFAULT_CMD_IDENTITY) != ObConfig.IDENTITY_SYSTEMUI
            }
            if (needed && ObConfig.readBool(prefs, ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE)) {
                ObKeepAliveService.start(context.applicationContext)
            }
        } catch (t: Throwable) {
            ObLog.w("wake-up handling failed: " + t)
        }
    }

    companion object {
        /** 唤醒广播的 action（与 manifest 里注册的保持一致）。 */
        const val ACTION_WAKE = "io.github.haperwu.oback.action.WAKE"

        /** 模块 App 的包名。 */
        const val PACKAGE_NAME = "io.github.haperwu.oback"

        /** 接收器组件名。 */
        const val RECEIVER_CLASS = "io.github.haperwu.oback.core.ObWakeReceiver"
    }
}
