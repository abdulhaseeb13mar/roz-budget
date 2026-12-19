package app.rozbudget.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.di.ComputeDispatcher
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.insights.CategoryLevel
import app.rozbudget.core.model.Granularity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class InsightsViewModel @Inject constructor(private val source: InsightsSource, @ComputeDispatcher private val computeDispatcher: CoroutineDispatcher) :
    ViewModel() {

    private val options = MutableStateFlow(InsightsOptions())

    @Volatile private var latest: InsightsData? = null

    val state: StateFlow<InsightsUiState> = combine(source.data(viewModelScope), options) { d, o ->
        latest = d
        InsightsPresenter.present(d, o)
    }
        .flowOn(computeDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun previous() = source.step(-1, latest)

    fun next() = source.step(1, latest)

    fun setRange(spec: RangeSpec) = source.set(spec)

    fun setLevel(level: CategoryLevel) = options.update { it.copy(level = level) }

    fun setTrend(granularity: Granularity) = options.update { it.copy(trend = granularity) }

    fun setStacked(stacked: Boolean) = options.update { it.copy(stacked = stacked) }
}
