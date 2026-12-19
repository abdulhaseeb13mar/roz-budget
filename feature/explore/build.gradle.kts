plugins {
    alias(libs.plugins.rozbudget.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.rozbudget.feature.explore"
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
