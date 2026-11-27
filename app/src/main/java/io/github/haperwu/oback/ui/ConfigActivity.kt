package io.github.haperwu.oback.ui

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import io.github.haperwu.oback.core.ObConfig

/**
 * OBack 配置界面（Compose 承载，支持 MD3 / Miuix 双主题即时切换）。
 *
 * - 配置存放在设备保护存储（direct boot）的 SharedPreferences("settings")，
 *   并通过导出的 [io.github.haperwu.oback.core.ObSettingsProvider] 供被 Hook 的进程读取；
 *   每次修改后发出 notifyChange，被 Hook 进程中的 ContentObserver 会立即刷新。
 * - 界面本身由 [ObThemeRoot] 渲染：MD3 与 Miuix 两套实现共用 [ObSettingsState]，
 *   切换设计风格只改变重组分支，**无需重启 Activity，也无需重启 SystemUI**。
 */
class ConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            // remember 保证旋转屏幕 / 重建时配置状态不丢（配置本身早已落盘）
            val state = remember { ObSettingsState(this) }
            ObThemeRoot(state)
        }
    }

    /**
     * 诊断用：记录本 Activity 收到的所有触摸事件（仅在开启"日志"时输出）。
     * 用途：确认真机上 ColorOS 手势区触摸是否会穿透到下层应用。
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ObConfig.readBool(
                ObConfig.prefs(this),
                ObConfig.KEY_LOG,
                ObConfig.DEFAULT_LOG
            )
        ) {
            android.util.Log.i("OBack", "app touch action=${ev.actionMasked} x=${ev.rawX} y=${ev.rawY}")
        }
        return super.dispatchTouchEvent(ev)
    }
}
