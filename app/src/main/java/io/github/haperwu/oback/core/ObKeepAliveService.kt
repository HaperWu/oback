package io.github.haperwu.oback.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import io.github.haperwu.oback.R

/**
 * 保活前台服务。
 *
 * ## 为什么需要它
 *
 * 「用户身份 / root 身份」的自定义命令必须委派到**模块 App 进程**执行
 * （ColorOS 上只有被 KernelSU/Magisk 授权的应用才能在自己的挂载命名空间里看到 `su`，
 * SystemUI 进程里没有）。委派走的是模块自己的 ContentProvider。
 *
 * 但 ColorOS 的 `OplusAppStartupManager` 会拦截「从后台拉起模块 App」：
 *
 * ```
 * W OplusAppStartupManager: prevent start io.github.haperwu.oback,
 *   cmp ComponentInfo{io.github.haperwu.oback/io.github.haperwu.oback.core.ObSettingsProvider}
 *   by contentprovider com.android.systemui callingUid 10235, scenePriority = 0
 * W OBack : custom shell action failed (kind=0): java.lang.IllegalArgumentException:
 *   Unknown authority io.github.haperwu.oback.settings
 * ```
 *
 * 于是「模块 App 不在后台 → Provider 起不来 → 命令根本不执行」。
 *
 * 这个前台服务把模块 App 进程常驻（前台服务优先级最高，不会被后台清理干掉），
 * Provider 就一直在，命令随时可以委派过去。
 *
 * ## 行为
 *
 * - 只有当**至少有一个手势槽位**的「执行身份」不是「系统 UI 进程」时才会启动；
 * - 全部改回「系统 UI 进程」后自动停止；
 * - 用户可以在设置页关掉这个开关（关掉后 root / 用户身份命令在模块 App 被杀时可能失败，
 *   此时模块会退回到 SystemUI 进程执行并在日志里说明）。
 */
class ObKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        ObLog.i("keep-alive service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        // START_STICKY：进程被回收后系统会重新拉起它，保活更稳。
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        ObLog.i("keep-alive service destroyed")
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        try {
            createChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            ObLog.w("keep-alive startForeground failed: " + t)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.keepalive_channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = getString(R.string.keepalive_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.keepalive_notification_title))
            .setContentText(getString(R.string.keepalive_notification_text))
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "oback_keepalive"
        private const val NOTIFICATION_ID = 0x0BACC

        /** 本进程内该服务是否在运行（用于设置页显示状态）。 */
        @Volatile
        var running: Boolean = false
            private set

        /** 是否已经发起过启动请求（避免重复 startForegroundService）。 */
        @Volatile
        private var requested: Boolean = false

        /** 启动保活服务（幂等）。 */
        fun start(context: Context) {
            if (running || requested) return
            requested = true
            try {
                val intent = Intent(context, ObKeepAliveService::class.java)
                if (Build.VERSION.SDK_INT >= 26) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                ObLog.i("keep-alive service requested")
            } catch (t: Throwable) {
                requested = false
                ObLog.w("cannot start keep-alive service: " + t)
            }
        }

        /** 停止保活服务（幂等）。 */
        fun stop(context: Context) {
            requested = false
            if (!running) return
            try {
                context.stopService(Intent(context, ObKeepAliveService::class.java))
                ObLog.i("keep-alive service stopped")
            } catch (t: Throwable) {
                ObLog.w("cannot stop keep-alive service: " + t)
            }
        }
    }
}
