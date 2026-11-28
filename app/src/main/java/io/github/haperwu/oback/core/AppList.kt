package io.github.haperwu.oback.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/**
 * 「启动应用」动作用的可启动应用列表。
 *
 * 可见性：模块在 AndroidManifest 里声明了
 * `<intent><action android.intent.action.MAIN /><category android.intent.category.LAUNCHER /></intent>`，
 * 因此可以查询到所有带桌面图标的第三方应用，**不需要** `QUERY_ALL_PACKAGES` 权限。
 */
object AppList {

    /** 一个可启动的应用。 */
    data class App(
        val packageName: String,
        val label: String,
        val activityName: String,
        val icon: Drawable?
    )

    /**
     * 只取「包名 → 应用名」，不加载图标（列表页展示已选应用名称用，开销小）。
     */
    fun loadLabels(context: Context): Map<String, String> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (t: Throwable) {
            emptyList()
        }
        val map = HashMap<String, String>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (map.containsKey(pkg)) continue
            val label = try {
                pm.getApplicationLabel(info.activityInfo.applicationInfo).toString()
            } catch (t: Throwable) {
                pkg
            }
            map[pkg] = label
        }
        return map
    }

    /** 查询所有带 LAUNCHER 入口的应用，按名称排序（系统应用排后面）。 */
    fun load(context: Context): List<App> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (t: Throwable) {
            ObLog.w("query launchable activities failed", t)
            emptyList()
        }
        val seen = HashSet<String>()
        val result = ArrayList<App>(resolved.size)
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            val appInfo = info.activityInfo.applicationInfo
            val label = try {
                pm.getApplicationLabel(appInfo).toString()
            } catch (t: Throwable) {
                pkg
            }
            val system = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            result.add(
                App(
                    packageName = pkg,
                    label = label,
                    activityName = info.activityInfo.name ?: "",
                    icon = try {
                        info.loadIcon(pm)
                    } catch (t: Throwable) {
                        null
                    }
                ).also {
                    ObLog.v("launchable app: $label ($pkg) system=$system")
                }
            )
        }
        return result.sortedWith(
            compareBy({ it.label.lowercase() }, { it.packageName })
        )
    }
}
