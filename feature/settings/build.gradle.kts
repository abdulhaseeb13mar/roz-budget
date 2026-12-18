plugins {
    alias(libs.plugins.spendly.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.spendly.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
