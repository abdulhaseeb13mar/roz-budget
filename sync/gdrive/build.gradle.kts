plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.spendly.sync.gdrive"
}

// Google Drive transport (auth + REST). Isolated: the app works fully without it.
dependencies {
    api(libs.okhttp)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.okhttp.mockwebserver)
}
