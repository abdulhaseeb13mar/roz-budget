plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.room)
    alias(libs.plugins.spendly.hilt)
}

android {
    namespace = "app.spendly.core.database"
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.room3.runtime)
    implementation(libs.kotlinx.coroutines.core)
}
