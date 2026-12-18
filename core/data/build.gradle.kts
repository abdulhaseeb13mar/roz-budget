plugins {
    alias(libs.plugins.spendly.android.library)
    alias(libs.plugins.spendly.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.spendly.core.data"
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(libs.androidx.tracing)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(projects.core.testing)
}
