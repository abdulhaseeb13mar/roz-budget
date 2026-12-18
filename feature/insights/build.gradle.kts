plugins {
    alias(libs.plugins.spendly.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.spendly.feature.insights"
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

dependencies {
    implementation(libs.androidx.activity.compose) // ReportDrawnWhen
}
