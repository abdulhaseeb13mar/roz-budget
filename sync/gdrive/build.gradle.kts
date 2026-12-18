plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.spendly.sync.gdrive"
}

// Automatic backups to Google Drive: auth, REST transport, scheduling, alerts. The app works fully without it.
dependencies {
    api(projects.core.domain)
    api(libs.okhttp)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(projects.core.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.work.testing)
}
