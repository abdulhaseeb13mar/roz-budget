package app.rozbudget.core.testing

import app.rozbudget.core.domain.ledger.ChangeReason
import app.rozbudget.core.domain.ledger.LedgerChangeListener
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state
    override suspend fun update(transform: (UserSettings) -> UserSettings) = state.update(transform)
}

class RecordingLedgerListener : LedgerChangeListener {
    val events = mutableListOf<ChangeReason>()
    override fun onLedgerChanged(reason: ChangeReason) {
        events += reason
    }
}
