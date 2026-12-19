package app.rozbudget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.feature.entry.EntryRoute
import app.rozbudget.ui.SystemBarsFor
import app.rozbudget.ui.isDark
import dagger.hilt.android.AndroidEntryPoint

/**
 * Add expense straight from the launcher shortcut, the widget or `rozbudget://add` (`rozbudget-dev://` in the dev build): its own
 * task, no Home behind it, and it finishes as soon as the expense is saved.
 */
@AndroidEntryPoint
class QuickAddActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent.getStringExtra(EXTRA_SOURCE)
            ?.let { runCatching { TransactionSource.valueOf(it) }.getOrNull() }
            ?: TransactionSource.QUICK_ADD
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val ready = state as? MainState.Ready ?: return@setContent
            if (!ready.settings.onboardingCompleted) {
                LaunchedEffect(Unit) {
                    startActivity(Intent(this@QuickAddActivity, MainActivity::class.java))
                    finish()
                }
                return@setContent
            }
            val dark = ready.settings.themeMode.isDark()
            SystemBarsFor(dark)
            RozBudgetTheme(darkTheme = dark) {
                EntryRoute(editId = null, source = source, onClose = ::finish)
            }
        }
    }

    companion object {
        const val EXTRA_SOURCE = "source"
    }
}
