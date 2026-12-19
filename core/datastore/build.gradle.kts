plugins {
    alias(libs.plugins.rozbudget.android.library)
    alias(libs.plugins.rozbudget.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.rozbudget.core.datastore"
}

dependencies {
    api(projects.core.domain)
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
}
