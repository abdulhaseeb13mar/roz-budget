package app.rozbudget.core.domain.explore

import app.rozbudget.core.domain.time.RangePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** The range Explore and Insights look at: choosing or stepping it on either screen moves both. */
@Singleton
class PeriodSelection @Inject constructor() {
    private val spec = MutableStateFlow<RangeSpec>(RangeSpec.Preset(RangePreset.THIS_MONTH))

    val range: StateFlow<RangeSpec> = spec.asStateFlow()

    fun set(value: RangeSpec) {
        spec.value = value
    }

    fun update(transform: (RangeSpec) -> RangeSpec) = spec.update(transform)
}
