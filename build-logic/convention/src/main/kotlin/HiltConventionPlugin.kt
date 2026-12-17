import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.google.devtools.ksp")
        pluginManager.apply("com.google.dagger.hilt.android")
        dependencies {
            add("implementation", libs.lib("hilt-android"))
            add("ksp", libs.lib("hilt-compiler"))
            // Hilt 2.61 ships a metadata reader for Kotlin <= 2.4; Kotlin 2.5 needs the newer one.
            add("ksp", libs.lib("kotlin-metadata-jvm"))
            add("kspTest", libs.lib("kotlin-metadata-jvm"))
            add("testImplementation", libs.lib("hilt-android-testing"))
            add("kspTest", libs.lib("hilt-compiler"))
        }
    }
}
