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

// SummaryPerformanceTest runs only when asked (-Pspendly.perf=true), alone, so other suites don't skew timings.
val perfRun = providers.gradleProperty("spendly.perf").orElse("false")
tasks.withType<Test>().configureEach {
    systemProperty("spendly.perf", perfRun.get())
}
