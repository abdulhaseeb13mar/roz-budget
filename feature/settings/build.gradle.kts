plugins {
    alias(libs.plugins.rozbudget.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.rozbudget.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
