plugins {
    alias(libs.plugins.rozbudget.android.library)
    alias(libs.plugins.rozbudget.android.compose)
}

android {
    namespace = "app.rozbudget.core.designsystem"
}

dependencies {
    testImplementation(projects.core.domain)
}
