plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.android.compose)
    alias(libs.plugins.spendly.hilt)
}

android {
    namespace = "app.spendly.widget"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.glance.appwidget)

    testImplementation(projects.core.testing)
    testImplementation(libs.androidx.glance.appwidget.testing)
}
