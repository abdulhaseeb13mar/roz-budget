plugins {
    alias(libs.plugins.spendly.android.application)
    alias(libs.plugins.spendly.android.compose)
    alias(libs.plugins.spendly.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

// Release signing comes from ~/.gradle/gradle.properties (never the repo). Without it, release
// builds are unsigned, which is fine for CI and tests.
val releaseStoreFile: String? = providers.gradleProperty("spendly.release.storeFile").orNull

android {
    namespace = "app.spendly"
    defaultConfig {
        applicationId = "app.spendly"
        versionCode = 2
        versionName = "0.2.0"
    }
    buildFeatures {
        buildConfig = true
        resValues = true
    }
    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = providers.gradleProperty("spendly.release.storePassword").get()
                keyAlias = providers.gradleProperty("spendly.release.keyAlias").get()
                keyPassword = providers.gradleProperty("spendly.release.keyPassword").get()
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Spendly Dev")
            manifestPlaceholders["quickAddScheme"] = "spendly-dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "app_name", "Spendly")
            manifestPlaceholders["quickAddScheme"] = "spendly"
            signingConfig = signingConfigs.findByName("release")
        }
        // Used by :benchmark. Declared here (the baselineprofile plugin would otherwise create them
        // with the release id) so a benchmark install can never replace the real app on a phone.
        create("benchmarkRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".bench"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            resValue("string", "app_name", "Spendly Bench")
            manifestPlaceholders["quickAddScheme"] = "spendly-bench"
        }
        create("nonMinifiedRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".bench"
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            resValue("string", "app_name", "Spendly Bench")
            manifestPlaceholders["quickAddScheme"] = "spendly-bench"
        }
    }
}

baselineProfile {
    // Generated on demand (scripts/baseline-profile.sh), kept in src/main and committed.
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true // one profile for release and the benchmark build
    dexLayoutOptimization = true
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(projects.core.backup)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
    implementation(projects.feature.home)
    implementation(projects.feature.entry)
    implementation(projects.feature.settings)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.categories)
    implementation(projects.feature.explore)
    implementation(projects.feature.insights)
    implementation(projects.widget)
    implementation(libs.androidx.work.runtime)
    debugImplementation(projects.sync.gdrive) // P2-01 spike; becomes implementation in P4-02

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.tracing)
    baselineProfile(projects.benchmark)
}
