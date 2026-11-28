package io.github.haperwu.oback.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.github.haperwu.oback.core.ObApp
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObExec
import io.github.haperwu.oback.core.ObLog
import io.github.haperwu.oback.core.ObWakeReceiver

/**
 * 自定义 shell 命令执行器。
 *
 * 「自定义 Shell」动作把用户在设置页填写的命令交给这里执行，支持三种**执行身份**：
 *
 * | 身份 | 执行位置 | 实际 uid | 依赖 |
 * |------|----------|----------|------|
 * | [ObConfig.IDENTITY_SYSTEMUI] | SystemUI 进程内就地执行 | ColorOS 16 上 SystemUI 是 `u0_aXXX` | 无 |
 * | [ObConfig.IDENTITY_USER] | 委派到模块 App 进程执行 | 模块 App 的 `u0_aXXX` | 模块 App 需在运行/可被拉起 |
 * | [ObConfig.IDENTITY_ROOT] | 委派到模块 App 进程执行，经 `su -c` | `root` | 需给 OBack 授予 root |
 *
 * ⚠️ 重要：
 * - 命令**绝不在主线程**执行，全部交给独立后台线程；
 * - 单条命令最多运行 [ObExec.TIMEOUT_SECONDS] 秒，超时强制结束；
 * - 只截取前若干字符的输出写进日志，避免刷屏；
 * - 任何异常都只记日志，不影响模块其它功能；
 * - root 身份请只填写自己完全信任的命令。
 */
internal object ShellRunner {

    /** 唤醒模块 App 后等待其进程起来的时间（毫秒）。 */
    private const val WAKE_WAIT_MS = 600L

    /** 委派执行时使用的 Provider 地址。 */
    private val PROVIDER_URI: Uri = Uri.parse("content://${ObConfig.AUTHORITY}")

    /**
     * 异步执行一条命令。
     *
     * @param command 用户填写的命令
     * @param label 日志标签，一般是 "kind=2" 这样的手势槽位
     * @param identity 执行身份（见 [ObConfig.IDENTITY_*]）
     */
    fun run(command: String, label: String, identity: Int = ObConfig.IDENTITY_SYSTEMUI) {
        val cmd = command.trim()
        if (cmd.isEmpty()) {
            ObLog.w("custom shell action skipped: empty command ($label)")
            return
        }
        ObLog.i("custom shell action ($label identity=${identityName(identity)}): $cmd")
        try {
            executor.execute {
                when (identity) {
                    ObConfig.IDENTITY_SYSTEMUI -> executeLocally(cmd, label)
                    ObConfig.IDENTITY_ROOT -> executeAsRoot(cmd, label)
                    else -> {
                        // 用户身份：优先委派给模块 App；委派不了就先唤醒模块 App 再试一次，
                        // 仍然不行就地执行，保证命令一定会跑。
                        if (!executeViaApp(cmd, label, identity)) {
                            wakeUpModuleApp()
                            if (!executeViaApp(cmd, label, identity)) {
                                ObLog.w(
                                    "custom shell action ($label): delegation failed, " +
                                        "falling back to systemui process"
                                )
                                executeLocally(cmd, label)
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            ObLog.w("custom shell action rejected ($label): " + t)
        }
    }

    /** 身份的可读名称（写日志用）。 */
    fun identityName(identity: Int): String = when (identity) {
        ObConfig.IDENTITY_USER -> "user"
        ObConfig.IDENTITY_ROOT -> "root"
        else -> "systemui"
    }

    /** 在当前（SystemUI）进程内执行。 */
    private fun executeLocally(cmd: String, label: String) {
        // `am start …` 走原生通道：直接用当前进程的 Context 调 AMS，
        // 既不需要 root，也不需要模块 App 在后台（见 AmStartHelper 的说明）。
        if (AmStartHelper.looksLikeAmStart(cmd) && executeViaActivityManager(cmd)) return
        val result = ObExec.execProcess(listOf("sh", "-c", cmd))
        report(result.exit, result.output, result.error, label)
    }

    /** 用当前进程的 Context 直接调 AMS 启动 Activity（`am start` 原生通道）。 */
    private fun executeViaActivityManager(cmd: String): Boolean {
        val context = ObApp.currentApplication() ?: return false
        return AmStartHelper.tryStart(context, cmd)
    }

    /**
     * 以 root 身份执行。
     *
     * 优先**就地**尝试 `su`（如果用户给 SystemUI 也授了 root，就不必依赖模块 App）；
     * SystemUI 进程里通常没有 `su`（挂载命名空间 + SELinux），这时委派给模块 App 进程执行；
     * 委派也失败时退回就地执行，保证「命令一定会被执行」，只是权限降级。
     */
    private fun executeAsRoot(cmd: String, label: String) {
        val local = ObExec.execWithSuOrNull(cmd)
        if (local != null) {
            report(local.exit, local.output, local.error, label)
            return
        }
        ObLog.i("custom shell action ($label): no su in systemui, delegating to module app")
        val delegated = executeViaApp(cmd, label, ObConfig.IDENTITY_ROOT)
        if (delegated) return
        ObLog.w("custom shell action ($label): delegation failed, falling back to systemui process")
        executeLocally(cmd, label)
    }

    /**
     * 委派给模块 App 进程执行（用户身份 / root 身份）。
     *
     * 通过 `ContentResolver.call()` 走模块自己的 Provider，Provider 会校验
     * 调用方确实是 SystemUI 才执行。
     *
     * @return true 表示委派成功（结果已打印）
     */
    private fun executeViaApp(cmd: String, label: String, identity: Int): Boolean {
        val context = ObApp.currentApplication()
        if (context == null) {
            ObLog.w("custom shell action failed ($label): no application context")
            return false
        }
        return try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI,
                ObExec.METHOD_EXEC,
                null,
                ObExec.execExtras(cmd, identity)
            )
            if (bundle == null) {
                ObLog.w("custom shell action failed ($label): provider call returned null")
                false
            } else {
                val exit = bundle.getInt(ObExec.RESULT_EXIT, -1)
                val output = bundle.getString(ObExec.RESULT_OUTPUT).orEmpty()
                val error = bundle.getString(ObExec.RESULT_ERROR)
                report(exit, output, error, label)
                true
            }
        } catch (t: Throwable) {
            // ColorOS 会在模块 App 不在后台时拦截后台拉起它的 Provider：
            //   W OplusAppStartupManager: prevent start io.github.haperwu.oback …
            // 这时 Provider 根本起不来 → Unknown authority。
            ObLog.w("custom shell action failed ($label): " + t)
            ObLog.w(
                "custom shell action ($label): 模块 App 暂时无法被拉起" +
                    "（ColorOS 会拦截后台启动）。请打开一次 OBack 设置页，" +
                    "或在 ColorOS「自启动管理」里允许 OBack；本次退回 SystemUI 进程执行。"
            )
            false
        }
    }

    /**
 * 唤醒模块 App。
 *
 * 模块 App 被强制停止（包处于 stopped 状态）或被 ColorOS 的后台管控挡住时，
 * Provider 起不来，委派必然失败。这里用**显式广播 + FLAG_INCLUDE_STOPPED_PACKAGES**
 * 把它的进程叫醒（广播能启动处于 stopped 状态的包），随后那次委派就能成功。
 *
 * 唤醒后等待 [WAKE_WAIT_MS] 毫秒给系统时间拉起进程。
 */
    private fun wakeUpModuleApp() {
        val context = ObApp.currentApplication()
        if (context == null) {
            ObLog.w("cannot wake module app: no application context")
            return
        }
        try {
            val intent = Intent(ObWakeReceiver.ACTION_WAKE).apply {
                component = ComponentName(ObWakeReceiver.PACKAGE_NAME, ObWakeReceiver.RECEIVER_CLASS)
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }
            context.sendBroadcast(intent)
            ObLog.i("wake-up broadcast sent to module app")
            Thread.sleep(WAKE_WAIT_MS)
        } catch (t: Throwable) {
            ObLog.w("wake module app failed: " + t)
        }
    }

    /** 统一打印执行结果。 */
    private fun report(exit: Int, output: String, error: String?, label: String) {
        // 输出里的换行会打断 logcat 的单行格式，这里压平成一行，方便检索。
        val text = output.trim().replace("\n", " | ").take(160)
        val errorPart = if (error.isNullOrBlank()) "" else " err=${error.replace("\n", " | ").take(120)}"
        ObLog.i(
            "custom shell action finished ($label) exit=$exit" +
                (if (text.isEmpty()) "" else " out=$text") + errorPart
        )
    }

    /** 单线程串行执行，避免同时拉起多个命令。 */
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "OBack-Shell").apply { isDaemon = true }
    }
}
