package top.workbuddy.carplusinjector.util

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule

/**
 * Hook-side settings reader.
 *
 * Reads Remote Preferences stored in the LSPosed database: the module app writes through
 * libxposed/service (see SPUtils), the hooked process reads them here via
 * XposedModule.getRemotePreferences — read-only.
 */
object XSPUtils {

    /** Must be byte-identical to the module-app side — single source of truth: SPUtils. */
    private const val PREFS_GROUP = SPUtils.PREFS_GROUP

    @Volatile
    private var prefs: SharedPreferences? = null

    val available: Boolean
        get() = prefs != null

    fun init(module: XposedModule) {
        prefs = try {
            module.getRemotePreferences(PREFS_GROUP)
        } catch (t: Throwable) {
            // framework without remote-prefs support (embedded API, very old LSPosed, ...)
            null
        }
    }

    fun getBoolean(key: String, def: Boolean): Boolean = prefs?.getBoolean(key, def) ?: def
}
