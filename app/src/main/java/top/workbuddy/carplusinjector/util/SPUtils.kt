package top.workbuddy.carplusinjector.util

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Module-app settings storage.
 *
 * Writes to writable Remote Preferences kept in the LSPosed database: the app obtains them
 * from the libxposed service (listener registered in App); the hooked process reads the same
 * group read-only (see XSPUtils). A local SharedPreferences acts as the offline fallback and
 * as the source for the initial write-back once the framework connects.
 *
 * Threading notes: onServiceBind/Died run on the binder dispatch thread; remote commit() is a
 * synchronous binder transaction, so all remote writes go through a dedicated writer executor.
 */
object SPUtils {

    /** Remote Preferences group — the hook side (XSPUtils) must use the identical string. */
    const val PREFS_GROUP = "carplus_injector"

    @Volatile
    private var local: SharedPreferences? = null

    /** Writable remote preferences (libxposed service); null until the framework connects. */
    @Volatile
    var remote: SharedPreferences? = null
        private set

    private val remoteWriter: ExecutorService =
        Executors.newSingleThreadExecutor { r -> Thread(r, "SPUtils-remote-writer") }

    fun init(context: Context) {
        local = context.getSharedPreferences(PREFS_GROUP, Context.MODE_PRIVATE)
    }

    /** Called from App.onServiceBind (binder thread): adopt the remote copy and mirror local state. */
    fun onRemoteReady(remotePrefs: SharedPreferences) {
        remote = remotePrefs
        val localAll = runCatching { local?.all.orEmpty() }.getOrNull() ?: return
        if (localAll.isEmpty()) return
        val editor = remotePrefs.edit()
        for ((key, value) in localAll) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
            }
        }
        // already off the main thread (binder dispatch), synchronous IPC is acceptable here
        runCatching { editor.commit() }
    }

    /** Called from App.onServiceDied: fall back to the local copy. */
    fun onRemoteDied() {
        remote = null
    }

    // ---- read: remote is authoritative once connected, local otherwise ----

    fun getBoolean(key: String, def: Boolean): Boolean =
        remote?.getBoolean(key, def) ?: local?.getBoolean(key, def) ?: def

    fun getString(key: String, def: String): String =
        remote?.getString(key, def) ?: local?.getString(key, def) ?: def

    fun getInt(key: String, def: Int): Int =
        remote?.getInt(key, def) ?: local?.getInt(key, def) ?: def

    fun getFloat(key: String, def: Float): Float =
        remote?.getFloat(key, def) ?: local?.getFloat(key, def) ?: def

    fun getLong(key: String, def: Long): Long =
        remote?.getLong(key, def) ?: local?.getLong(key, def) ?: def

    // ---- write: local copy first (immediate UI), remote via the writer executor ----

    fun setBoolean(key: String, value: Boolean) {
        runCatching { local?.edit()?.putBoolean(key, value)?.commit() }
        val r = remote ?: return
        remoteWriter.execute { runCatching { r.edit().putBoolean(key, value).commit() } }
    }

    fun setString(key: String, value: String) {
        runCatching { local?.edit()?.putString(key, value)?.commit() }
        val r = remote ?: return
        remoteWriter.execute { runCatching { r.edit().putString(key, value).commit() } }
    }

    fun setInt(key: String, value: Int) {
        runCatching { local?.edit()?.putInt(key, value)?.commit() }
        val r = remote ?: return
        remoteWriter.execute { runCatching { r.edit().putInt(key, value).commit() } }
    }

    fun setFloat(key: String, value: Float) {
        runCatching { local?.edit()?.putFloat(key, value)?.commit() }
        val r = remote ?: return
        remoteWriter.execute { runCatching { r.edit().putFloat(key, value).commit() } }
    }

    fun setLong(key: String, value: Long) {
        runCatching { local?.edit()?.putLong(key, value)?.commit() }
        val r = remote ?: return
        remoteWriter.execute { runCatching { r.edit().putLong(key, value).commit() } }
    }
}
