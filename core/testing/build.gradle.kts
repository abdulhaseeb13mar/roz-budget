plugins {
    alias(libs.plugins.rozbudget.android.library)
}

android {
    namespace = "app.rozbudget.core.testing"
}

dependencies {
    api(projects.core.domain)
    api(libs.kotlinx.coroutines.test)
    api(libs.junit4)
    api(libs.truth)
    api(libs.turbine)
}
