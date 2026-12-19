import com.android.build.api.dsl.TestExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** com.android.test modules (macrobenchmarks, baseline profile generator). */
class AndroidTestConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.test")
        extensions.configure<TestExtension> {
            configureAndroidCommon(this)
            // Baseline Profile generation needs API 28+; macrobenchmark runs on the emulator (API 37).
            defaultConfig.minSdk = 28
            defaultConfig.targetSdk = RozBudgetSdk.TARGET
        }
    }
}
