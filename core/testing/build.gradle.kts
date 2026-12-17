plugins {
    alias(libs.plugins.spendly.android.library)
}

android {
    namespace = "app.spendly.core.testing"
}

dependencies {
    api(projects.core.domain)
    api(libs.kotlinx.coroutines.test)
    api(libs.junit4)
    api(libs.truth)
    api(libs.turbine)
}
