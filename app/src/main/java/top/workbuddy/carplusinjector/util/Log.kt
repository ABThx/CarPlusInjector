package top.workbuddy.carplusinjector.util

import io.github.libxposed.api.XposedModule

/**
 * Xposed log wrapper — writes into the framework log via the attached XposedModule.
 */
object Log {

    private const val TAG = "CarPlusInjector"

    @Volatile
    private var module: XposedModule? = null

    fun attach(m: XposedModule) {
        module = m
    }

    fun XposedInfo(process: String, format: String, vararg args: Any?) {
        val m = module ?: return
        val msg = if (args.isEmpty()) format else String.format(format, *args)
        m.log(android.util.Log.INFO, TAG, "[$process]$msg")
    }

    fun exception(t: Throwable) {
        module?.log(android.util.Log.ERROR, TAG, "exception", t)
    }
}
