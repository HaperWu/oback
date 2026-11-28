package io.github.haperwu.oback.core

import android.content.Context
import android.os.Bundle
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * 「自定义 Shell」的执行身份与跨进程执行通道。
 *
 * 三种身份：
 *
 * | 身份 | 执行位置 | uid | 说明 |
 * |------|----------|-----|------|
 * | [IDENTITY_SYSTEMUI] | 被 Hook 的 SystemUI 进程 | ColorOS 上 SystemUI 以 `u0_aXXX` 运行 | 默认；不依赖模块 App 是否存活 |
 * | [IDENTITY_USER] | 模块 App 进程 | `u0_aXXX`（普通用户应用） | 走 Provider 通道委派过去执行 |
 * | [IDENTITY_ROOT] | 模块 App 进程 | `root` | 同上，但命令前加 `su -c`；需要给 OBack 授予 root |
 *
 * 委派通道：SystemUI 通过 `ContentResolver.call()` 调用模块 App 的
 * `ObSettingsProvider.call("exec", …)`，Provider 用 `Binder.getCallingUid()`
 * 校验调用方确实是 SystemUI，避免被任意应用当成命令执行器。
 */
object ObExec {

    /** Provider 的执行方法名。 */
    const val METHOD_EXEC = "exec"

    /** 请求参数：命令原文。 */
    const val EXTRA_COMMAND = "cmd"

    /** 请求参数：执行身份（[IDENTITY_SYSTEMUI] / [IDENTITY_USER] / [IDENTITY_ROOT]）。 */
    const val EXTRA_IDENTITY = "identity"

    /** 返回值：输出文本。 */
    const val RESULT_OUTPUT = "out"

    /** 返回值：退出码。 */
    const val RESULT_EXIT = "exit"

    /** 返回值：错误描述。 */
    const val RESULT_ERROR = "err"

    /** 在 SystemUI 进程内执行（默认身份）。 */
    const val IDENTITY_SYSTEMUI = 0

    /** 以普通用户应用身份（在模块 App 进程内）执行。 */
    const val IDENTITY_USER = 1

    /** 以 root 身份（在模块 App 进程内，经 `su`）执行。 */
    const val IDENTITY_ROOT = 2

    /** 单条命令的最长执行时间（秒）。 */
    const val TIMEOUT_SECONDS = 10L

    /** 最多保留的输出字符数。 */
    const val MAX_OUTPUT_CHARS = 256

    /** 一次执行的结果。 */
    data class Result(val exit: Int, val output: String, val error: String? = null)

    /** SystemUI 的包名（调用方身份校验用）。 */
    const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    /** `su` 的候选路径（按顺序尝试）。 */
    private val SU_PATHS = arrayOf("su", "/system/bin/su", "/system/xbin/su", "/debug_ramdisk/su")

    /** 取 SystemUI 的 uid；取不到返回 -1。 */
    fun systemUiUid(context: Context): Int = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageUid(SYSTEM_UI_PACKAGE, 0)
    } catch (t: Throwable) {
        ObLog.w("cannot resolve systemui uid: " + t)
        -1
    }

    /**
     * 执行一条命令（当前进程内）。
     *
     * @param command 命令原文
     * @param identity 执行身份
     */
    fun execute(command: String, identity: Int): Result {
        return when (identity) {
            IDENTITY_ROOT -> executeWithSu(command)
            else -> execProcess(listOf("sh", "-c", command))
        }
    }

    /** 用 `su -c` 以 root 身份执行；找不到 su 时给出明确提示。 */
    private fun executeWithSu(command: String): Result {
        for (path in SU_PATHS) {
            val result = try {
                execProcess(listOf(path, "-c", command))
            } catch (t: Throwable) {
                Result(-1, "", "cannot exec $path: $t")
            }
            // su 存在但被拒绝授权时，退出码非 0 且输出里通常带提示；这种情况要如实报告。
            if (result.error == null) return result
        }
        return Result(
            -1,
            "",
            "su 不可用：请确认已安装 KernelSU/Magisk，并给 OBack 授予 root 权限"
        )
    }

    /** 启动进程并收集输出（带超时与输出截断）。 */
    fun execProcess(argv: List<String>, timeoutSeconds: Long = TIMEOUT_SECONDS): Result {
        var process: Process? = null
        try {
            process = ProcessBuilder(argv)
                .redirectErrorStream(true)
                .start()

            val output = StringBuilder()
            val reader = Thread {
                try {
                    BufferedReader(InputStreamReader(process!!.inputStream)).use { r ->
                        val buffer = CharArray(128)
                        while (output.length < MAX_OUTPUT_CHARS) {
                            val read = r.read(buffer)
                            if (read <= 0) break
                            output.append(buffer, 0, read)
                        }
                    }
                } catch (t: Throwable) {
                    // 进程被强制结束时读取失败属正常现象。
                }
            }
            reader.isDaemon = true
            reader.start()

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return Result(-1, output.toString().trim(), "命令超时（${timeoutSeconds}s）")
            }
            return Result(process.exitValue(), output.toString().trim())
        } catch (t: Throwable) {
            return Result(-1, "", t.toString())
        } finally {
            try {
                process?.destroy()
            } catch (ignored: Throwable) {
                // ignore
            }
        }
    }

    /** 构造 Provider 的请求参数。 */
    fun execExtras(command: String, identity: Int): Bundle = Bundle().apply {
        putString(EXTRA_COMMAND, command)
        putInt(EXTRA_IDENTITY, identity)
    }
}
