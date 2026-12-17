plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.android.compose)
}

android {
    namespace = "app.spendly.core.designsystem"
}

dependencies {
    testImplementation(projects.core.domain)
}
