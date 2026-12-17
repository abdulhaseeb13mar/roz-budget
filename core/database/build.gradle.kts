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
    implementation(libs.kotlinx.coroutines.core)
}
