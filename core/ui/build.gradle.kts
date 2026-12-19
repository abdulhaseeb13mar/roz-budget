plugins {
    alias(libs.plugins.rozbudget.android.library)
    alias(libs.plugins.rozbudget.android.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.rozbudget.core.ui"
}

dependencies {
    api(projects.core.designsystem)
    api(projects.core.domain)
    api(libs.kotlinx.collections.immutable)
    implementation(libs.javax.inject)
    testImplementation(projects.core.testing)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
