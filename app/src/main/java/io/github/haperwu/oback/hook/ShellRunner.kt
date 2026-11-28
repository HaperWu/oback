package io.github.haperwu.oback.hook

import android.content.Context
import android.net.Uri
import android.os.Bundle
import io.github.haperwu.oback.core.ObApp
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObExec
import io.github.haperwu.oback.core.ObLog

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
                if (identity == ObConfig.IDENTITY_SYSTEMUI) {
                    executeLocally(cmd, label)
                } else {
                    executeViaApp(cmd, label, identity)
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
        val result = ObExec.execProcess(listOf("sh", "-c", cmd))
        report(result.exit, result.output, result.error, label)
    }

    /**
     * 委派给模块 App 进程执行（用户身份 / root 身份）。
     *
     * 通过 `ContentResolver.call()` 走模块自己的 Provider，Provider 会校验
     * 调用方确实是 SystemUI 才执行。
     */
    private fun executeViaApp(cmd: String, label: String, identity: Int) {
        val context = ObApp.currentApplication()
        if (context == null) {
            ObLog.w("custom shell action failed ($label): no application context")
            return
        }
        try {
            val bundle: Bundle? = context.contentResolver.call(
                PROVIDER_URI,
                ObExec.METHOD_EXEC,
                null,
                ObExec.execExtras(cmd, identity)
            )
            if (bundle == null) {
                ObLog.w("custom shell action failed ($label): provider call returned null")
                return
            }
            val exit = bundle.getInt(ObExec.RESULT_EXIT, -1)
            val output = bundle.getString(ObExec.RESULT_OUTPUT).orEmpty()
            val error = bundle.getString(ObExec.RESULT_ERROR)
            report(exit, output, error, label)
        } catch (t: Throwable) {
            ObLog.w("custom shell action failed ($label): " + t)
        }
    }

    /** 统一打印执行结果。 */
    private fun report(exit: Int, output: String, error: String?, label: String) {
        val text = output.trim().take(160)
        val errorPart = if (error.isNullOrBlank()) "" else " err=${error.take(120)}"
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
