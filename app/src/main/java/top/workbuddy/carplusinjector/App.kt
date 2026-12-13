package top.workbuddy.carplusinjector

import android.app.Application
import android.content.Context
import top.workbuddy.carplusinjector.util.SPUtils
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

/**
 * Registers the libxposed service listener exactly once, as early as possible.
 * XposedServiceHelper replays already-received bindings if the framework binder arrives
 * before registration. All callbacks run on the binder dispatch thread (NOT the main thread);
 * SPUtils only touches memory + a background write there, so no UI post is needed.
 */
class App : Application(), XposedServiceHelper.OnServiceListener {

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        XposedServiceHelper.registerListener(this)
    }

    override fun onCreate() {
        super.onCreate()
        SPUtils.init(this)
    }

    override fun onServiceBind(service: XposedService) {
        if ((service.frameworkProperties and XposedService.PROP_CAP_REMOTE) == 0L) return
        val remote = runCatching { service.getRemotePreferences(SPUtils.PREFS_GROUP) }.getOrNull()
            ?: return
        SPUtils.onRemoteReady(remote)
    }

    override fun onServiceDied(service: XposedService) {
        SPUtils.onRemoteDied()
    }
}
