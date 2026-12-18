plugins {
    alias(libs.plugins.spendly.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.spendly.feature.categories"
}

dependencies {
    implementation(libs.reorderable)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
