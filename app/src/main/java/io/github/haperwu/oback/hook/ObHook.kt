package io.github.haperwu.oback.hook

import io.github.haperwu.oback.core.ObLog
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Method

/**
 * libxposed API 102 的 Hook 封装。
 *
 * 与参考工程 coloros-mod 的 XposedHelpers 相比，这里直接使用
 * `XposedInterface.hook(Executable).intercept(Hooker)`，
 * 不再依赖旧版 XposedBridge 兼容层。
 *
 * 约定：
 * - 处理器返回 `null` 且不调用 [HookCall.proceed] 时，原方法被跳过；
 * - 需要保留原行为时必须调用 [HookCall.proceed] 并返回其结果。
 */
internal class HookCall internal constructor(private val chain: XposedInterface.Chain) {

    var proceeded: Boolean = false
        private set

    /** 被 Hook 的实例（this）。 */
    val thisObject: Any?
        get() = chain.thisObject

    /** 被 Hook 方法的参数列表。 */
    val args: List<Any?>
        get() = chain.args

    fun arg(index: Int): Any? = chain.getArg(index)

    /** 调用原方法。 */
    fun proceed(): Any? {
        proceeded = true
        return chain.proceed()
    }
}

internal object ObHook {

    private var module: XposedInterface? = null

    fun attach(m: XposedInterface) {
        module = m
    }

    /**
     * Hook 一个方法。返回是否安装成功。
     *
     * @param id 日志中显示的 Hook 标识
     * @param executable 目标方法
     * @param handler Hook 逻辑，返回值即被 Hook 方法的返回值
     */
    fun hook(id: String, executable: Executable, handler: (HookCall) -> Any?): Boolean {
        val m = module ?: run {
            ObLog.e("hook skipped (no framework): $id")
            return false
        }
        return try {
            try {
                executable.isAccessible = true
            } catch (ignored: Throwable) {
                // 某些实现不允许修改访问标志，忽略
            }
            try {
                m.deoptimize(executable)
            } catch (ignored: Throwable) {
                // 部分实现无需显式 deoptimize，忽略
            }
            m.hook(executable)
                .setId(id)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(object : XposedInterface.Hooker {
                    override fun intercept(chain: XposedInterface.Chain): Any? {
                        val call = HookCall(chain)
                        return try {
                            handler(call)
                        } catch (t: Throwable) {
                            ObLog.e("hook handler failed: $id", t)
                            if (!call.proceeded) {
                                try {
                                    chain.proceed()
                                } catch (ignored: Throwable) {
                                    null
                                }
                            } else {
                                null
                            }
                        }
                    }
                })
            true
        } catch (t: Throwable) {
            ObLog.e("hook install failed: $id", t)
            false
        }
    }

    /** Hook 指定类的指定方法。 */
    fun hookMethod(
        id: String,
        clazz: Class<*>,
        name: String,
        vararg types: Class<*>,
        handler: (HookCall) -> Any?
    ): Boolean {
        val method: Method? = io.github.haperwu.oback.core.ObReflect.findMethodExact(clazz, name, *types)
        if (method == null) {
            ObLog.w("hook target missing: $id (${clazz.name}.$name)")
            return false
        }
        val ok = hook(id, method, handler)
        if (ok) ObLog.i("hook ok: $id")
        return ok
    }

    /** Hook 指定类的所有同名方法（覆盖重载）。 */
    fun hookAllMethods(
        id: String,
        clazz: Class<*>,
        name: String,
        handler: (HookCall) -> Any?
    ): Boolean {
        var any = false
        val methods = try {
            clazz.declaredMethods.filter { it.name == name }
        } catch (t: Throwable) {
            ObLog.w("hook target scan failed: $id", t)
            emptyList<Method>()
        }
        for (method in methods) {
            try {
                method.isAccessible = true
            } catch (ignored: Throwable) {
            }
            val tag = "$id#${method.name}"
            if (hook(tag, method, handler)) any = true
        }
        if (!any) ObLog.w("hook target missing: $id (${clazz.name}.$name)")
        return any
    }
}
