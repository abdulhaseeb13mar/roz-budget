plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.hilt)
}

android {
    namespace = "app.spendly.core.datastore"
}

dependencies {
    api(projects.core.domain)
    api(libs.androidx.datastore.preferences)
}
