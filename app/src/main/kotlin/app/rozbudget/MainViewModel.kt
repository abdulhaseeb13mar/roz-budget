package app.rozbudget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MainState {
    data object Loading : MainState
    data class Ready(val settings: UserSettings) : MainState
}

@HiltViewModel
class MainViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    /** Eager so the splash screen can be released the moment settings are read. */
    val state: StateFlow<MainState> = settings.settings
        .map<UserSettings, MainState> { MainState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainState.Loading)
}
