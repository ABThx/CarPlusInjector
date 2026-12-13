package top.workbuddy.carplusinjector.model

import android.graphics.drawable.Drawable

/** UI list item. */
class AppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val icon: Drawable,
    val isEnabled: Boolean
)
