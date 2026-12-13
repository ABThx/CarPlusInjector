package top.workbuddy.carplusinjector.model

/** Hook-side app metadata. */
class MyApplicationInfo(
    var appName: String,
    var packageName: String,
    var systemApp: Boolean,
    var versionCode: Long,
    var versionName: String?
) {
    override fun toString(): String =
        "MyApplicationInfo{appName='$appName', packageName='$packageName', systemApp=$systemApp, versionCode=$versionCode, versionName='$versionName'}"
}
