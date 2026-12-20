package app.rozbudget.feature.settings

import app.rozbudget.core.domain.AppInfo

/**
 * Settings › About › Send feedback (P5-06): an email to the app's own address, with the app and
 * Android versions filled in and nothing else, so a report says which build it is about.
 */
object Feedback {
    const val ADDRESS = "hello@rozbudget.download"

    fun subject(app: AppInfo): String = "Roz Budget ${app.versionName} feedback"

    fun body(app: AppInfo, androidRelease: String, sdk: Int): String =
        "\n\n--\nRoz Budget ${app.versionName} (${app.versionCode})\nAndroid $androidRelease (API $sdk)\n"
}
