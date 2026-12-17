plugins {
    alias(libs.plugins.spendly.android.application)
    alias(libs.plugins.spendly.android.compose)
    alias(libs.plugins.spendly.hilt)
}

android {
    namespace = "app.spendly"
    defaultConfig {
        applicationId = "app.spendly"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
