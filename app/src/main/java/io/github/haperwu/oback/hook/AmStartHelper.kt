package io.github.haperwu.oback.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.haperwu.oback.core.ObLog

/**
 * `am start` 命令的「原生」执行通道。
 *
 * ## 为什么需要它
 *
 * `am start …` 走的是 `ActivityManagerShellCommand`，它把调用方声明成
 * **com.android.shell** 这个包；而 AMS 会校验「调用包必须属于调用 uid」。
 * 于是：
 *
 * - 在模块 App（`u0_a354`）或 SystemUI（`u0_a235`）里跑 `am start` →
 *   `Permission Denial: package=com.android.shell does not belong to uid=…`；
 * - 只有以 **root** 跑（`su -c am start …`）才放行。
 *
 * 但「启动 Activity」本身**不需要 root** —— 任何应用都能启动 exported 的 Activity。
 * 这里把 `am start …` 解析成 `Intent`，然后用当前进程的 `Context.startActivity()`
 * 直接交给 AMS，调用方就是本进程（SystemUI 或模块 App），身份自洽 ✓。
 *
 * 好处：启动类命令**不再依赖模块 App 在后台、也不再需要 root**。
 *
 * ## 支持的语法
 *
 * ```
 * am start [-n <pkg>/<cls> | -a <action> [-d <data>] [-t <mime>] [-c <category>]]
 *          [-e <key> <value>] [-f <flags>] [--user <id>]
 * ```
 *
 * 解析不了或调用失败时返回 false，由调用方回退到普通 shell 执行。
 */
internal object AmStartHelper {

    /** 命中并成功执行时返回 true。 */
    fun tryStart(context: Context, command: String): Boolean {
        val parsed = parse(command) ?: return false
        return try {
            context.startActivity(parsed)
            ObLog.i("am start executed via ActivityManager: ${describe(parsed)}")
            true
        } catch (t: Throwable) {
            ObLog.w("am start via ActivityManager failed: " + t)
            false
        }
    }

    /** 是否像一条 `am start` 命令（用于决定要不要走原生通道）。 */
    fun looksLikeAmStart(command: String): Boolean {
        val tokens = tokenize(stripSuPrefix(command)) ?: return false
        val start = tokens.indexOfFirst { it == "start" }
        if (start <= 0) return false
        val head = tokens[0].substringAfterLast('/')
        return head == "am" || head == "cmd"
    }

    /**
     * 剥掉 `su` / `-c` 前缀。
     *
     * 兼容 `su -c am start …`、`su -c "am start …"`、`su -c 'am start …'` 等写法。
     */
    private fun stripSuPrefix(command: String): String {
        var text = command.trim()
        if (!text.startsWith("su ") && !text.startsWith("su\t")) return text
        text = text.removePrefix("su").trim()
        if (text.startsWith("-c ")) {
            text = text.removePrefix("-c ").trim()
        }
        if (text.length >= 2 &&
            (text.startsWith("\"") && text.endsWith("\"") ||
                text.startsWith("'") && text.endsWith("'"))
        ) {
            text = text.substring(1, text.length - 1).trim()
        }
        return text
    }

    /** 解析 `am start …`；不是这个语法时返回 null。 */
    private fun parse(command: String): Intent? {
        // 兼容 `su -c am start …` / `su -c "am start …"` 的写法：剥掉 su 前缀。
        val tokens = tokenize(stripSuPrefix(command)) ?: return null
        val startIndex = tokens.indexOfFirst { it == "start" }
        if (startIndex < 0) return null

        val intent = Intent()
        var hasTarget = false
        var flags = Intent.FLAG_ACTIVITY_NEW_TASK
        var i = startIndex + 1
        while (i < tokens.size) {
            when (val token = tokens[i]) {
                "-n", "--component" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    val component = ComponentName.unflattenFromString(value) ?: return null
                    intent.component = component
                    hasTarget = true
                    i += 2
                }
                "-a", "--action" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    intent.action = value
                    hasTarget = true
                    i += 2
                }
                "-d", "--data" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    intent.data = Uri.parse(value)
                    i += 2
                }
                "-t", "--type" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    intent.type = value
                    i += 2
                }
                "-c", "--category" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    intent.addCategory(value)
                    i += 2
                }
                "-e", "--es" -> {
                    val key = tokens.getOrNull(i + 1) ?: return null
                    val value = tokens.getOrNull(i + 2) ?: return null
                    intent.putExtra(key, value)
                    i += 3
                }
                "-f" -> {
                    val value = tokens.getOrNull(i + 1) ?: return null
                    flags = value.toIntOrNull() ?: flags
                    i += 2
                }
                "--user" -> i += 2
                "-W", "--wait", "-S", "--stop", "--activity-brought-to-front",
                "--activity-task-on-home", "--activity-single-top" -> i += 1
                else -> {
                    if (token.startsWith("-")) {
                        // 不认识的开关：跳过后面的参数（最多一个）。
                        i += 2
                    } else {
                        i += 1
                    }
                }
            }
        }
        if (!hasTarget) return null
        intent.addFlags(flags)
        return intent
    }

    /** 简单的命令词法分析（支持双引号包裹的整条命令）。 */
    private fun tokenize(command: String): List<String>? {
        val text = command.trim()
        if (text.isEmpty()) return null
        val tokens = ArrayList<String>()
        val current = StringBuilder()
        var inQuote = false
        for (ch in text) {
            when {
                ch == '"' -> inQuote = !inQuote
                ch.isWhitespace() && !inQuote -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.setLength(0)
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens.ifEmpty { null }
    }

    /** 日志里用的可读描述。 */
    private fun describe(intent: Intent): String {
        val component = intent.component
        return if (component != null) {
            component.flattenToString()
        } else {
            "action=${intent.action} data=${intent.data}"
        }
    }
}
