plugins {
    alias(libs.plugins.rozbudget.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.rozbudget.feature.insights"
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

dependencies {
    implementation(libs.androidx.activity.compose) // ReportDrawnWhen
}
