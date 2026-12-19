enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "rozbudget"

include(":app")
include(":core:model")
include(":core:domain")
include(":core:database")
include(":core:datastore")
include(":core:data")
include(":core:backup")
include(":core:testing")
include(":core:designsystem")
include(":core:ui")
include(":feature:onboarding")
include(":feature:settings")
include(":feature:entry")
include(":feature:home")
include(":feature:categories")
include(":feature:explore")
include(":feature:insights")
include(":widget")
include(":sync:gdrive")
include(":benchmark")
