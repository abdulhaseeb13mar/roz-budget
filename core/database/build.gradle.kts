plugins {
    alias(libs.plugins.rozbudget.android.library)
    alias(libs.plugins.rozbudget.room)
    alias(libs.plugins.rozbudget.hilt)
}

android {
    namespace = "app.rozbudget.core.database"
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.room3.runtime)
    implementation(libs.kotlinx.coroutines.core)
}

// SummaryPerformanceTest runs only when asked (-Prozbudget.perf=true), alone, so other suites don't skew timings.
val perfRun = providers.gradleProperty("rozbudget.perf").orElse("false")
tasks.withType<Test>().configureEach {
    systemProperty("rozbudget.perf", perfRun.get())
}
