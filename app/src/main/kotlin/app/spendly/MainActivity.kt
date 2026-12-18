package app.spendly

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.domain.di.ApplicationScope
import app.spendly.core.model.StartScreen
import app.spendly.core.ui.AppMessages
import app.spendly.ui.SpendlyAppUi
import app.spendly.ui.SystemBarsFor
import app.spendly.ui.isDark
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var messages: AppMessages

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Held only until settings (theme, onboarding) are read: typically a few ms.
        installSplashScreen().setKeepOnScreenCondition { viewModel.state.value is MainState.Loading }
        super.onCreate(savedInstanceState)
        // "Open the app on Add expense" applies to a fresh launch from the launcher only.
        val launcherStart = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? MainState.Ready
            if (ready != null) {
                val dark = ready.settings.themeMode.isDark()
                SystemBarsFor(dark)
                SpendlyTheme(darkTheme = dark) {
                    SpendlyAppUi(
                        onboarded = ready.settings.onboardingCompleted,
                        startOnAdd = launcherStart && ready.settings.openAppOn == StartScreen.ADD_EXPENSE,
                        messages = messages,
                        appScope = appScope,
                    )
                }
            }
        }
    }
}
