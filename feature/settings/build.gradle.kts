plugins {
    alias(libs.plugins.spendly.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.spendly.feature.settings"
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
