package io.github.haperwu.oback.hook

import io.github.haperwu.oback.core.ObLog
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 自定义 shell 命令执行器。
 *
 * 「自定义 Shell」动作把用户在设置页填写的命令交给这里执行。
 *
 * ⚠️ 重要：命令是在**被 Hook 的进程**里执行的 —— ColorOS SystemUI 以
 * `system` 用户运行，因此这条命令等价于以 system 权限运行。只应填写自己
 * 完全信任的命令。
 *
 * 为了不影响手势识别与 SystemUI 稳定性：
 * - 命令在**独立的后台线程**执行，绝不在主线程阻塞；
 * - 单条命令最多运行 [TIMEOUT_SECONDS] 秒，超时强制结束；
 * - 只截取前若干字符的输出写进日志，避免刷屏；
 * - 任何异常都只记日志，不影响模块其它功能。
 */
internal object ShellRunner {

    /** 单条命令的最长执行时间（秒）。 */
    private const val TIMEOUT_SECONDS = 10L

    /** 最多保留的输出字符数。 */
    private const val MAX_OUTPUT_CHARS = 256

    /** 单线程串行执行，避免同时拉起多个命令。 */
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "OBack-Shell").apply { isDaemon = true }
    }

    /**
     * 异步执行一条命令。
     *
     * @param command 用户填写的命令（以 `sh -c` 执行）
     * @param label 日志标签，一般是 "kind=2" 这样的手势槽位
     */
    fun run(command: String, label: String) {
        val cmd = command.trim()
        if (cmd.isEmpty()) {
            ObLog.w("custom shell action skipped: empty command ($label)")
            return
        }
        ObLog.i("custom shell action ($label): $cmd")
        try {
            executor.execute { execute(cmd, label) }
        } catch (t: Throwable) {
            ObLog.w("custom shell action rejected ($label): " + t)
        }
    }

    private fun execute(cmd: String, label: String) {
        var process: Process? = null
        try {
            process = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()

            val output = StringBuilder()
            val reader = Thread {
                try {
                    BufferedReader(InputStreamReader(process!!.inputStream)).use { reader ->
                        val buffer = CharArray(128)
                        while (output.length < MAX_OUTPUT_CHARS) {
                            val read = reader.read(buffer)
                            if (read <= 0) break
                            output.append(buffer, 0, read)
                        }
                    }
                } catch (t: Throwable) {
                    // 进程被强制结束时读取会失败，属正常现象。
                }
            }
            reader.isDaemon = true
            reader.start()

            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                ObLog.w("custom shell action timed out after ${TIMEOUT_SECONDS}s ($label)")
                return
            }
            val exit = process.exitValue()
            val text = output.toString().trim().take(160)
            ObLog.i("custom shell action finished ($label) exit=$exit" + if (text.isEmpty()) "" else " out=$text")
        } catch (t: Throwable) {
            ObLog.w("custom shell action failed ($label): " + t)
        } finally {
            try {
                process?.destroy()
            } catch (ignored: Throwable) {
                // ignore
            }
        }
    }
}
