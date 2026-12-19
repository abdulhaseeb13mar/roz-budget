plugins {
    alias(libs.plugins.rozbudget.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.rozbudget.feature.categories"
}

dependencies {
    implementation(libs.reorderable)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
