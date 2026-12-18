plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.spendly.core.datastore"
}

dependencies {
    api(projects.core.domain)
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
}
