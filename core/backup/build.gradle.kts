plugins {
    alias(libs.plugins.rozbudget.android.library)
    alias(libs.plugins.rozbudget.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.rozbudget.core.backup"
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    testImplementation(projects.core.testing)
    testImplementation(projects.core.data)
}
