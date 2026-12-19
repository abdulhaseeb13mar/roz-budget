package app.rozbudget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.di.ApplicationScope
import app.rozbudget.core.model.StartScreen
import app.rozbudget.core.ui.AppMessages
import app.rozbudget.sync.gdrive.BackupNotifications
import app.rozbudget.ui.RozBudgetAppUi
import app.rozbudget.ui.SystemBarsFor
import app.rozbudget.ui.isDark
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var messages: AppMessages

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    private val viewModel: MainViewModel by viewModels()

    /** The month widget was tapped while the app was open: go back to Home. */
    private val showHome = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A backup notification was tapped: open Backup & restore. Kept until the UI collects it. */
    private val openBackup = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Held only until settings (theme, onboarding) are read: typically a few ms.
        installSplashScreen().setKeepOnScreenCondition { viewModel.state.value is MainState.Loading }
        super.onCreate(savedInstanceState)
        // "Open the app on Add expense" applies to a fresh launch from the launcher only.
        val launcherStart = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN
        if (savedInstanceState == null) handleOpen(intent)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? MainState.Ready
            if (ready != null) {
                val dark = ready.settings.themeMode.isDark()
                SystemBarsFor(dark)
                RozBudgetTheme(darkTheme = dark) {
                    RozBudgetAppUi(
                        onboarded = ready.settings.onboardingCompleted,
                        startOnAdd = launcherStart && ready.settings.openAppOn == StartScreen.ADD_EXPENSE,
                        messages = messages,
                        appScope = appScope,
                        showHomeRequests = showHome,
                        openBackupRequests = openBackup.receiveAsFlow(),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOW_HOME, false)) showHome.tryEmit(Unit)
        handleOpen(intent)
    }

    private fun handleOpen(intent: Intent?) {
        if (intent?.getStringExtra(BackupNotifications.EXTRA_OPEN) == BackupNotifications.OPEN_BACKUP) openBackup.trySend(Unit)
    }

    companion object {
        const val EXTRA_SHOW_HOME = "show_home"
    }
}
