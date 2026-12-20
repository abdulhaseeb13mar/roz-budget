plugins {
    alias(libs.plugins.rozbudget.android.application)
    alias(libs.plugins.rozbudget.android.compose)
    alias(libs.plugins.rozbudget.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.aboutlibraries)
}

// Release builds are signed with the Play upload key (T80), from ~/.gradle/gradle.properties (never the
// repo). The app signing key never signs a build: Play holds a copy and signs what it delivers, so a
// local build can't overwrite Play's copy on a phone. Without the upload key, release builds are
// unsigned, which is fine for CI and tests.
val uploadStoreFile: String? = providers.gradleProperty("rozbudget.upload.storeFile").orNull

android {
    namespace = "app.rozbudget"
    defaultConfig {
        applicationId = "app.rozbudget"
        versionCode = 5
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        buildConfig = true
        resValues = true
    }
    signingConfigs {
        if (uploadStoreFile != null) {
            create("upload") {
                storeFile = file(uploadStoreFile)
                storePassword = providers.gradleProperty("rozbudget.upload.storePassword").get()
                keyAlias = providers.gradleProperty("rozbudget.upload.keyAlias").get()
                keyPassword = providers.gradleProperty("rozbudget.upload.keyPassword").get()
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Roz Budget Dev")
            manifestPlaceholders["quickAddScheme"] = "rozbudget-dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            resValue("string", "app_name", "Roz Budget")
            manifestPlaceholders["quickAddScheme"] = "rozbudget"
            signingConfig = signingConfigs.findByName("upload")
        }
        // Used by :benchmark. Declared here (the baselineprofile plugin would otherwise create them
        // with the release id) so a benchmark install can never replace the real app on a phone.
        create("benchmarkRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".bench"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            resValue("string", "app_name", "Roz Budget Bench")
            manifestPlaceholders["quickAddScheme"] = "rozbudget-bench"
        }
        create("nonMinifiedRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".bench"
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            resValue("string", "app_name", "Roz Budget Bench")
            manifestPlaceholders["quickAddScheme"] = "rozbudget-bench"
        }
    }
}

// Benchmark builds get a seeding screen (src/benchmarkRelease) that the real app never contains.
// Added through the variant API: build-type source folders aren't picked up for these two.
androidComponents {
    onVariants { variant ->
        if (variant.buildType == "benchmarkRelease" || variant.buildType == "nonMinifiedRelease") {
            variant.sources.kotlin?.addStaticSourceDirectory("src/benchmarkRelease/kotlin")
            variant.sources.manifests.addStaticManifestFile("src/benchmarkRelease/AndroidManifest.xml")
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

// The accessibility framework brings full Guava, which already holds ListenableFuture; the separate
// artifact (pinned to the app's 1.0) would clash on the test classpath only.
configurations.matching { it.name.contains("AndroidTest") }.configureEach {
    exclude(group = "com.google.guava", module = "listenablefuture")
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
    implementation(projects.sync.gdrive)
    implementation(libs.androidx.hilt.work)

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

    constraints {
        implementation(libs.androidx.concurrent.futures)
        implementation(libs.androidx.concurrent.futures.ktx)
    }

    // scripts/a11y-check.sh: the accessibility walk, on the emulator only.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
