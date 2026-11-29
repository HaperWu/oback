package io.github.haperwu.oback.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 被 Hook 进程侧的设置读取器。
 *
 * 三条互为兜底的通道（任意一条可用即可生效）：
 *
 * 1. **框架远端配置**：XposedInterface.getRemotePreferences(REMOTE_GROUP)。
 *    数据由框架托管，不依赖模块 App 进程存活 —— 这是 ColorOS 上最可靠的一条。
 * 2. **主动广播**：模块 App 保存配置后向 SystemUI 发送显式广播，
 *    这里的运行时 Receiver 收到后立即刷新。
 * 3. **ContentProvider**：与参考工程 coloros-mod 一致的中转方式，
 *    但 ColorOS 会阻止后台拉起模块 App 进程，模块 App 未运行时不可用。
 *
 * 三条通道都拿不到时使用内置默认值（与配置界面里的默认值完全一致）。
 */
internal object ObSettingsClient {

    /**
     * 配置快照。
     *
     * 数值型配置（开关 / 动作 / 参数）存 Int，字符串型配置（自定义 shell 命令）
     * 存 String。
     */
    private val values = ConcurrentHashMap<String, Any>()
    private val started = AtomicBoolean(false)
    private val remoteListenerRegistered = AtomicBoolean(false)

    /** 设置变化回调（Hook 层用它把新配置重新下发到系统窗口）。 */
    private val changeListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var loaded = false

    val allUri: Uri = Uri.parse("content://${ObConfig.AUTHORITY}/${ObConfig.KEY_ALL}")

    fun start() {
        if (!started.compareAndSet(false, true)) return
        val thread = HandlerThread("OBack-Settings").apply { start() }
        val handler = Handler(thread.looper)
        handler.post {
            // 先走框架远端配置：不依赖模块 App 进程，ColorOS 上最稳。
            refreshRemote()
            bootstrap(handler)
        }
    }

    // ------------------------------------------------------------ 通道一：远端配置

    private fun refreshRemote(): Boolean {
        val fx = ObLog.framework() ?: return false
        val prefs = try {
            fx.getRemotePreferences(ObConfig.REMOTE_GROUP)
        } catch (t: Throwable) {
            ObLog.v("remote prefs unavailable: " + t)
            return false
        } ?: return false

        try {
            // 只注册一次：重复注册会让每次远端变更触发 N 次回调。
            if (remoteListenerRegistered.compareAndSet(false, true)) {
                prefs.registerOnSharedPreferenceChangeListener { _, _ -> refreshRemote() }
            }
        } catch (t: Throwable) {
            ObLog.v("remote prefs listener unsupported: " + t)
        }

        val all = try {
            prefs.all
        } catch (t: Throwable) {
            ObLog.v("remote prefs read failed: " + t)
            return false
        }
        if (all.isEmpty()) {
            ObLog.v("remote prefs empty")
            return false
        }
        val map = HashMap<String, Any>(all.size)
        for ((key, value) in all) {
            map[key] = if (value is String) value else ObConfig.toInt(value)
        }
        applyValues(map, "remote")
        return true
    }

    // ------------------------------------------------------------ 通道二：广播

    private fun registerBroadcastReceiver(ctx: Context) {
        try {
            ContextCompat.registerReceiver(
                ctx,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        val payload: Bundle? = intent?.getBundleExtra(ObConfig.EXTRA_KEYS)
                        val text: Bundle? = intent?.getBundleExtra(ObConfig.EXTRA_TEXT)
                        if (payload == null && text == null) return
                        val map = HashMap<String, Any>()
                        payload?.keySet()?.forEach { key -> map[key] = payload.getInt(key) }
                        text?.keySet()?.forEach { key ->
                            text.getString(key)?.let { map[key] = it }
                        }
                        applyValues(map, "broadcast")
                    }
                },
                IntentFilter(ObConfig.ACTION_CONFIG_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            ObLog.v("config broadcast receiver registered")
        } catch (t: Throwable) {
            ObLog.w("config broadcast receiver failed: " + t)
        }
    }

    // ------------------------------------------------------------ 通道三：Provider

    private fun bootstrap(handler: Handler) {
        val ctx = ObApp.currentApplication()
        if (ctx == null) {
            handler.postDelayed({ bootstrap(handler) }, 500L)
            return
        }
        registerBroadcastReceiver(ctx)

        var observerReady = true
        try {
            ctx.contentResolver.registerContentObserver(
                allUri,
                true,
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        refresh(ctx)
                    }
                }
            )
        } catch (t: Throwable) {
            // 开机早期 Provider 可能还没就绪，属于正常情况，稍后重试即可。
            ObLog.v("settings observer not ready: " + t)
            observerReady = false
        }
        refresh(ctx)
        if (observerReady) {
            handler.postDelayed({ poll(ctx, handler) }, 5000L)
        } else {
            handler.postDelayed({ bootstrap(handler) }, 5000L)
        }
    }

    private fun poll(ctx: Context, handler: Handler) {
        refreshRemote()
        refresh(ctx)
        handler.postDelayed({ poll(ctx, handler) }, 5000L)
    }

    private fun refresh(ctx: Context) {
        try {
            ctx.contentResolver.query(allUri, null, null, null, null)?.use { cursor ->
                val map = HashMap<String, Any>(cursor.count)
                while (cursor.moveToNext()) {
                    val key = cursor.getString(0) ?: continue
                    val number = if (cursor.isNull(1)) 0 else cursor.getInt(1)
                    val text = if (cursor.columnCount > 2 && !cursor.isNull(2)) {
                        cursor.getString(2)
                    } else {
                        null
                    }
                    // 按配置项的声明类型取值：字符串项即使为空也要保留成字符串，
                    // 否则会与「框架远端偏好」通道的 Boolean / 0-1 Int 混型，
                    // 导致每 5 秒轮询都被误判成「配置变了」。
                    val expectString = ObConfig.DEFAULTS[key] is String
                    map[key] = if (expectString) (text ?: "") else number
                }
                applyValues(map, "provider")
            }
        } catch (t: Throwable) {
            // 开机初期/未解锁时 Provider 可能不可达，保持使用默认值即可。
            ObLog.v("settings refresh failed: " + t)
        }
    }

    // ------------------------------------------------------------ 公共

    private fun applyValues(map: Map<String, Any>, source: String) {
        if (map.isEmpty()) return
        val changed = hasChanged(map)
        values.clear()
        values.putAll(map)
        loaded = true
        ObLog.verbose = bool(ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
        if (changed) {
            ObLog.i("settings refreshed from $source: " + map.size + " keys")
            // 只有内容真的变了才通知监听者，避免 5 秒轮询把回调刷爆。
            for (listener in changeListeners) {
                try {
                    listener()
                } catch (t: Throwable) {
                    ObLog.w("settings change listener failed", t)
                }
            }
        } else {
            ObLog.v("settings reloaded from $source: " + map.size + " keys")
        }
    }

    /**
     * 判断配置是否真的变了。
     *
     * 不同通道返回的类型不一样：框架远端偏好给的是 Boolean，ContentProvider 给的是 0/1 的 Int。
     * 直接用 `!=` 比较会让两种类型来回顶替，导致每 5 秒轮询都被当成「配置变了」，
     * 连带把监听者（触摸区指示框等）反复唤醒。这里做一次语义归一化再比较。
     */
    private fun hasChanged(map: Map<String, Any>): Boolean {
        if (values.size != map.size) return true
        for ((key, value) in map) {
            if (!sameValue(values[key], value)) return true
        }
        return false
    }

    private fun sameValue(old: Any?, new: Any?): Boolean {
        if (old == null || new == null) return old == new
        if (old is Boolean && new is Number) return (if (old) 1 else 0) == new.toInt()
        if (new is Boolean && old is Number) return (if (new) 1 else 0) == old.toInt()
        return old == new
    }

    /** 注册设置变化回调。 */
    fun addChangeListener(listener: () -> Unit) {
        changeListeners.add(listener)
    }

    fun isLoaded(): Boolean = loaded

    fun int(key: String, default: Int): Int {
        val v = values[key] ?: return default
        return when (v) {
            is Number -> v.toInt()
            is Boolean -> if (v) 1 else 0
            is String -> v.toIntOrNull() ?: default
            else -> default
        }
    }

    fun bool(key: String, default: Boolean): Boolean {
        val v = values[key] ?: return default
        return when (v) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.toIntOrNull()?.let { it != 0 } ?: default
            else -> default
        }
    }

    /** 读取字符串型配置（自定义 shell 命令）。 */
    fun string(key: String, default: String = ""): String {
        val v = values[key] ?: return default
        return v as? String ?: default
    }

    /** 供日志使用。 */
    fun dump(): String = values.entries.joinToString(",") { "${it.key}=${it.value}" }
}
