package top.workbuddy.carplusinjector

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import top.workbuddy.carplusinjector.model.MyApplicationInfo
import top.workbuddy.carplusinjector.util.Log
import top.workbuddy.carplusinjector.util.ReflectionUtils
import top.workbuddy.carplusinjector.util.XSPUtils
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Car+ 应用解锁 Xposed entry — libxposed API 102 module entry.
 *
 * Behavior:
 *   Hook 1  android.app.Application.onCreate (after)
 *           -> killBackgroundProcesses(com.oplus.ocar) + lazy scan of enabled apps
 *   Hook 2  com.oplus.ocar.carcontrol.response.CertifiedApps.getList (after)
 *           -> unmark experimentalApp, special-case com.luna.music, inject enabled apps
 *             as CertifiedAppInfo("media"-typed) into the returning list.
 */
class MainHook : XposedModule() {

    private val process = "CarPlusInjector"

    private var appList: List<MyApplicationInfo>? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        Log.attach(this)
        Log.XposedInfo(
            process,
            "module loaded, framework: %s (%s), API %d",
            frameworkName, frameworkVersionCode, apiVersion
        )
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.packageName != TARGET_PACKAGE) return
        Log.XposedInfo(process, "Car+ 应用解锁 hooking %s", param.packageName)
        installHooks(param.defaultClassLoader)
    }

    private fun installHooks(classLoader: ClassLoader) {
        // Hook 1: kill background processes + lazy scan (hooked on Application.onCreate, after)
        runCatching {
            val appClass = ReflectionUtils.findClass("android.app.Application", classLoader)
            val onCreate = appClass.getDeclaredMethod("onCreate")
            hook(onCreate).intercept { chain ->
                chain.proceed()
                killOppoCarStore(chain.thisObject as? Context, classLoader)
                null
            }
        }.onFailure { Log.exception(it) }

        // Hook 2: rewrite the certified app list (after)
        // Car+ 更新后类名/签名可能变化；失败只影响本 hook，不让整个模块加载崩溃。
        runCatching {
            val certifiedAppsClass =
                ReflectionUtils.findClass("com.oplus.ocar.carcontrol.response.CertifiedApps", classLoader)
            val getList = certifiedAppsClass.getDeclaredMethod("getList")
            hook(getList).intercept { chain ->
                val originalList = chain.proceed() as? List<*> ?: emptyList<Any>()
                runCatching { processCertifiedList(originalList, classLoader) }
                    .getOrDefault(originalList)
            }
        }.onFailure { Log.exception(it) }
    }

    // ---- Hook 1 logic: kill background processes + lazy scan ----

    private fun killOppoCarStore(context: Context?, classLoader: ClassLoader) {
        if (context == null) return
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.killBackgroundProcesses(TARGET_PACKAGE)
        Log.XposedInfo(process, "结束进程：%s", TARGET_PACKAGE)

        if (appList == null) {
            XSPUtils.init(this)
            if (!XSPUtils.available) {
                Log.XposedInfo(process, "XSPUtils 未就绪（remote prefs 不可用）", TARGET_PACKAGE)
            } else {
                try {
                    val pm = context.packageManager
                    val newAppList = ArrayList<MyApplicationInfo>()
                    val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    for (appInfo in apps) {
                        val pkgInfo = pm.getPackageInfo(appInfo.packageName, 0)
                        val myApplicationInfo = MyApplicationInfo(
                            appName = appInfo.loadLabel(pm).toString(),
                            packageName = appInfo.packageName,
                            systemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                            versionCode = pkgInfo.longVersionCode,
                            versionName = pkgInfo.versionName
                        )
                        if (XSPUtils.getBoolean(myApplicationInfo.packageName, false)) {
                            newAppList.add(myApplicationInfo)
                        }
                    }
                    appList = newAppList
                } catch (e: Exception) {
                    Log.exception(e)
                }
            }
        }
    }

    // ---- Hook 2 logic: rewrite the certified app list ----

    @Suppress("UNCHECKED_CAST")
    private fun processCertifiedList(list: List<*>, classLoader: ClassLoader): List<*> {
        val originalPackageInfo = HashMap<String, Any>()
        for (o in list) {
            if (o == null) continue
            runCatching {
                val pkgName = ReflectionUtils.getObjectField(o, "appPackageName").toString()
                ReflectionUtils.setBooleanField(o, "experimentalApp", false)
                originalPackageInfo[pkgName] = o
                if ("com.luna.music" == pkgName) {
                    ReflectionUtils.setBooleanField(o, "supportCarFusion", true)
                }
            }.onFailure { Log.exception(it) }
        }

        val newList = ArrayList<Any?>(list)
        val apps = appList
        if (apps != null) {
            val infoClass = runCatching {
                ReflectionUtils.findClass("com.oplus.ocar.carcontrol.CertifiedAppInfo", classLoader)
            }.getOrNull()
            if (infoClass == null) {
                Log.XposedInfo(process, "CertifiedAppInfo 未找到，跳过注入（Car+ 版本可能已变更）")
                return newList
            }
            for (myApplicationInfo in apps) {
                if (!originalPackageInfo.containsKey(myApplicationInfo.packageName)) {
                    runCatching {
                        val newItem = ReflectionUtils.newInstance(
                            infoClass,
                            myApplicationInfo.appName, myApplicationInfo.packageName, "2600", 4, 0, "", ""
                        )
                        ReflectionUtils.setObjectField(newItem, "appType", "media")
                        ReflectionUtils.setObjectField(newItem, "secondaryAppType", "media")
                        ReflectionUtils.setObjectField(newItem, "appName", myApplicationInfo.appName)
                        ReflectionUtils.setObjectField(newItem, "appVersion", myApplicationInfo.versionCode.toString())
                        ReflectionUtils.setObjectField(newItem, "verName", myApplicationInfo.versionName)
                        ReflectionUtils.setObjectField(newItem, "doubleOpenMinVersion", "")
                        ReflectionUtils.setObjectField(
                            newItem, "displayParams",
                            "{\"supportPortrait\": true,\"supportLandscape\": true}"
                        )
                        ReflectionUtils.setObjectField(
                            newItem, "launchParams",
                            "{\"actionName\":\"android.intent.action.MAIN\", \"categoryName\": \"android.intent.category.LAUNCHER\",\"continuable\":true}"
                        )
                        ReflectionUtils.setBooleanField(newItem, "supportCarFusion", true)
                        ReflectionUtils.setBooleanField(newItem, "supportCarPlusMode", true)
                        ReflectionUtils.setBooleanField(newItem, "supportDoubleOpen", true)
                        ReflectionUtils.setBooleanField(newItem, "experimentalApp", false)
                        newList.add(newItem)
                    }.onFailure {
                        Log.XposedInfo(process, "注入 %s 失败：%s", myApplicationInfo.packageName, it.message)
                        Log.exception(it)
                    }
                }
            }
        }
        Log.XposedInfo(process, "newList")
        Log.XposedInfo(process, newList.toString())
        return newList
    }

    private companion object {
        const val TARGET_PACKAGE = "com.oplus.ocar"
    }
}
