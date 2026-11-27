package io.github.haperwu.oback.core

import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * 精简版反射工具（对应 coloros-mod 中 XposedHelpers 的子集）。
 *
 * 所有方法都不会抛异常，失败返回 null / false，
 * 保证单个反射失败不会影响 SystemUI 的正常运行。
 */
object ObReflect {

    fun findClass(name: String, loader: ClassLoader?): Class<*>? = try {
        Class.forName(name, false, loader ?: ObReflect::class.java.classLoader)
    } catch (t: Throwable) {
        null
    }

    /** 精确匹配（含父类/接口）的成员方法。 */
    fun findMethodExact(clazz: Class<*>, name: String, vararg types: Class<*>): Method? {
        var current: Class<*>? = clazz
        while (current != null) {
            try {
                val method = current.getDeclaredMethod(name, *types)
                method.isAccessible = true
                return method
            } catch (ignored: Throwable) {
            }
            current = current.superclass
        }
        for (iface in clazz.interfaces) {
            findMethodExact(iface, name, *types)?.let { return it }
        }
        return null
    }

    fun findMethodByName(clazz: Class<*>, name: String): Method? = try {
        clazz.getDeclaredMethod(name).also { it.isAccessible = true }
    } catch (t: Throwable) {
        null
    }

    fun getDeclaredField(clazz: Class<*>, name: String): Field? {
        var current: Class<*>? = clazz
        while (current != null) {
            try {
                val field = current.getDeclaredField(name)
                field.isAccessible = true
                return field
            } catch (ignored: Throwable) {
            }
            current = current.superclass
        }
        return null
    }

    fun getObjectField(target: Any, name: String): Any? = try {
        getDeclaredField(target.javaClass, name)?.get(target)
    } catch (t: Throwable) {
        null
    }

    fun getIntField(target: Any, name: String): Int? = try {
        (getDeclaredField(target.javaClass, name)?.get(target) as? Number)?.toInt()
    } catch (t: Throwable) {
        null
    }

    fun getBooleanField(target: Any, name: String): Boolean? = try {
        getDeclaredField(target.javaClass, name)?.get(target) as? Boolean
    } catch (t: Throwable) {
        null
    }

    fun getLongField(target: Any, name: String): Long? = try {
        (getDeclaredField(target.javaClass, name)?.get(target) as? Number)?.toLong()
    } catch (t: Throwable) {
        null
    }

    fun setLongField(target: Any, name: String, value: Long): Boolean = try {
        getDeclaredField(target.javaClass, name)?.apply { isAccessible = true }?.set(target, value)
        true
    } catch (t: Throwable) {
        false
    }

    fun callMethod(target: Any, name: String, vararg args: Any?): Any? = try {
        val method = findMethodByName(target.javaClass, name) ?: return null
        method.invoke(target, *args)
    } catch (t: Throwable) {
        null
    }

    fun callStaticMethod(clazz: Class<*>, name: String, vararg types: Class<*>): Any? = try {
        val method = clazz.getDeclaredMethod(name, *types).also { it.isAccessible = true }
        method.invoke(null)
    } catch (t: Throwable) {
        null
    }

    /** 调用无参方法并返回 boolean 结果。 */
    fun callBooleanMethod(target: Any, name: String): Boolean? = try {
        callMethod(target, name) as? Boolean
    } catch (t: Throwable) {
        null
    }
}
