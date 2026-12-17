package app.spendly.core.domain

/** Build facts the UI shows (About) and uses (dev-only tools). Provided by the app module. */
data class AppInfo(
    val versionName: String,
    val versionCode: Long,
    val isDebug: Boolean,
    val applicationId: String,
)
