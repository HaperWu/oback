package io.github.haperwu.oback

import android.app.Application
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObKeepAliveService
import io.github.haperwu.oback.core.ObLauncherIcon
import io.github.haperwu.oback.core.ObRemoteSettings

/**
 * 模块 App 的 Application。
 *
 * 这里做两件事：
 * 1. 注册 libxposed 框架服务监听，拿到框架下发的 binder；
 * 2. 把当前配置推送到被 Hook 的进程（远端配置 + 广播）。
 *
 * 注意：模块 App 的进程可能被 ColorOS 的后台管控杀掉，因此配置一定要
 * 先落到框架托管的远端存储里，不能只存在本地 SharedPreferences。
 */
class OBackApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ObRemoteSettings.register(this)
        // 进程起来就推一次，保证 SystemUI 重启后能拿到当前配置。
        ObRemoteSettings.publishCurrent(this)
        // 「隐藏桌面图标」：每次进程启动都按配置对齐一次图标可见性。
        val prefs = ObConfig.prefs(this)
        ObLauncherIcon.apply(
            this,
            ObConfig.readBool(prefs, ObConfig.KEY_HIDE_ICON, ObConfig.DEFAULT_HIDE_ICON)
        )
        // 保活服务：只要有手势槽位用了「用户身份 / root 身份」就重新拉起前台服务，
        // 让模块 App 进程常驻（ColorOS 会拦截后台拉起模块 App，Provider 起不来命令就执行不了）。
        if (ObConfig.readBool(prefs, ObConfig.KEY_KEEP_ALIVE, ObConfig.DEFAULT_KEEP_ALIVE) &&
            ObConfig.CMD_IDENTITY_KEYS.any {
                ObConfig.readInt(prefs, it, ObConfig.DEFAULT_CMD_IDENTITY) != ObConfig.IDENTITY_SYSTEMUI
            }
        ) {
            ObKeepAliveService.start(this)
        }
    }
}
