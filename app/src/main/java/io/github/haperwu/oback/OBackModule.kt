package io.github.haperwu.oback

import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObSettingsClient
import io.github.haperwu.oback.hook.MBackHooks
import io.github.haperwu.oback.hook.NavWindowTouchTargetHooks
import io.github.haperwu.oback.hook.ObHook
import io.github.haperwu.oback.hook.QuickBackBypass
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam

/**
 * OBack 模块入口。
 *
 * Xposed API 102（libxposed）风格：通过 [XposedModule] 继承框架提供的接口实现，
 * 由 `META-INF/xposed/java_init.list` 声明加载。
 *
 * 生命周期：
 * - [onModuleLoaded]：模块被加载，绑定框架接口、启动配置读取线程。
 * - [onPackageReady]：目标进程准备就绪，安装 SystemUI 侧的 mBack Hook。
 * - [onSystemServerStarting]：system_server 启动，安装 QuickBack 绕过（Android 17+）。
 */
class OBackModule : XposedModule() {

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        ObLog.attach(this)
        ObHook.attach(this)
        ObLog.i(
            "OBack loaded: framework=" + frameworkName +
                " version=" + frameworkVersion +
                " api=" + apiVersion +
                " process=" + param.processName +
                " systemServer=" + param.isSystemServer
        )
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        ObLog.v("package loaded: " + param.packageName + " first=" + param.isFirstPackage)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        val classLoader = param.classLoader
        if (classLoader == null) {
            ObLog.w("class loader unavailable: " + param.packageName)
            return
        }
        when (param.packageName) {
            SYSTEM_UI_PACKAGE -> {
                MBackHooks.hookSystemUi(classLoader)
                // 配置读取只对真正需要它的进程启动（system_server 里没有 ContentProvider 客户端）。
                ObSettingsClient.start()
                // 「避免手势区域点击穿透」开关变化时，重新下发导航栏窗口的触摸区域设置。
                NavWindowTouchTargetHooks.startWatcher()
            }
        }
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        ObLog.i("system_server starting")
        val classLoader = param.classLoader
        if (classLoader == null) {
            ObLog.w("system_server class loader unavailable")
            return
        }
        QuickBackBypass.hook(classLoader)
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        // 不参与热重载，避免与已安装的 Hook 重复叠加。
        ObLog.i("hot reloading rejected")
        return false
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
