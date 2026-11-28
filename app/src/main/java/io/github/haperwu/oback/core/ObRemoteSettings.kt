package io.github.haperwu.oback.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

/**
 * 配置下发通道（模块 App 侧）。
 *
 * ColorOS 的 OplusAppStartupManager 会阻止被 Hook 进程在后台拉起模块 App
 * （典型报错 "prevent start io.github.haperwu.oback ... by contentprovider
 * com.android.systemui"），因此只靠 ContentProvider 读配置在 ColorOS 16 上不可靠。
 *
 * OBack 同时使用三条互不依赖的通道，任何一条可用即可：
 *
 * 1. [publishToRemote] —— libxposed 框架远端配置（RemotePreferences）。
 *    数据由框架托管，模块 App 进程被杀也不影响被 Hook 进程读取。
 * 2. [broadcast] —— 模块 App 主动向 SystemUI 发送带配置值的显式广播，
 *    被 Hook 进程里的运行时 Receiver 立即接收。
 * 3. [io.github.haperwu.oback.core.ObSettingsProvider] —— 与 coloros-mod 一致的
 *    ContentProvider 通道（模块 App 进程存活时可用）。
 */
object ObRemoteSettings {

    private var service: XposedService? = null
    private var registered = false

    /**
     * 注册框架服务监听。
     *
     * 框架会在模块 App 的 XposedProvider 被创建时下发 binder，
     * 收到后立刻把本地配置写入框架远端存储。
     */
    fun register(context: Context) {
        if (registered) return
        registered = true
        try {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(bound: XposedService) {
                    service = bound
                    ObLog.i("xposed service bound, publishing settings")
                    publishToRemote(context)
                }

                override fun onServiceDied(dead: XposedService) {
                    if (service === dead) service = null
                }
            })
        } catch (t: Throwable) {
            // 框架没有下发服务（或运行在不完整实现的框架上）：退回 Provider + 广播通道。
            ObLog.w("xposed service listener unavailable: " + t)
        }
    }

    /** 把本地配置发布到所有通道（远端存储 + 广播）。 */
    fun publishCurrent(context: Context) {
        publishToRemote(context)
        broadcast(context)
    }

    /** 写入框架托管的远端配置。 */
    fun publishToRemote(context: Context) {
        val bound = service ?: return
        try {
            val local = ObConfig.prefs(context)
            val remote = bound.getRemotePreferences(ObConfig.REMOTE_GROUP)
            val editor = remote.edit()
            // 清掉远端里已经不存在的旧配置项（改名 / 删除功能后留下的残留），
            // 否则远端与本地键集合不一致，会让配置通道反复判定为「有变化」。
            val localKeys = local.all.keys
            for (key in remote.all.keys) {
                if (key !in localKeys) {
                    editor.remove(key)
                }
            }
            for ((key, value) in local.all) {
                when (value) {
                    is Int -> editor.putInt(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Long -> editor.putLong(key, value)
                    is String -> editor.putString(key, value)
                    else -> Unit
                }
            }
            editor.apply()
            ObLog.i("remote settings published: " + local.all.size + " keys")
        } catch (t: Throwable) {
            ObLog.w("remote publish failed: " + t)
        }
    }

    /**
     * 向 ColorOS SystemUI 推送一份配置。
     *
     * 广播是显式的（限定包名），不会唤醒其它应用；
     * 被 Hook 进程用运行时 Receiver 接收，收到后立即生效。
     */
    fun broadcast(context: Context) {
        try {
            val local = ObConfig.prefs(context)
            val payload = Bundle()
            val text = Bundle()
            var count = 0
            for ((key, value) in local.all) {
                if (value is String) {
                    // 字符串型配置（自定义 shell 命令）单独走一个 Bundle。
                    text.putString(key, value)
                } else {
                    payload.putInt(key, ObConfig.toInt(value))
                }
                count++
            }
            val intent = Intent(ObConfig.ACTION_CONFIG_CHANGED)
            intent.setPackage(ObConfig.TARGET_SYSTEMUI)
            intent.putExtra(ObConfig.EXTRA_KEYS, payload)
            intent.putExtra(ObConfig.EXTRA_TEXT, text)
            context.sendBroadcast(intent)
            ObLog.i("settings broadcast sent: " + count + " keys")
        } catch (t: Throwable) {
            ObLog.w("settings broadcast failed: " + t)
        }
    }
}
