package io.github.haperwu.oback.core

import android.content.Context

/**
 * 获取被 Hook 进程内的 Application 上下文。
 *
 * libxposed API 102 的 PackageReadyParam 只提供 ClassLoader，
 * 这里沿用 coloros-mod 的做法：通过 ActivityThread.currentApplication()
 * 反射拿到当前进程的 Application。
 */
object ObApp {

    @Volatile
    private var cached: Context? = null

    fun currentApplication(): Context? {
        cached?.let { return it }
        return try {
            val clazz = Class.forName("android.app.ActivityThread")
            val app = clazz.getMethod("currentApplication").invoke(null) as? Context
            if (app != null) cached = app
            app
        } catch (t: Throwable) {
            null
        }
    }
}
