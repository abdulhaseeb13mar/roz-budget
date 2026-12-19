package app.rozbudget.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.rozbudget.core.domain.explore.DayFilter
import app.rozbudget.core.domain.explore.ExpenseFilter
import app.rozbudget.core.domain.explore.ExploreView
import app.rozbudget.core.domain.explore.RangeSpec
import app.rozbudget.core.domain.explore.SavedView
import app.rozbudget.core.domain.explore.SavedViewRepository
import app.rozbudget.core.domain.time.RangePreset
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.DateRange
import app.rozbudget.core.model.Granularity
import app.rozbudget.core.model.TransactionSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saved Explore views as JSON in the settings DataStore. Each entry is decoded on its own, so one
 * unreadable entry (say, from a newer app version) is skipped instead of losing every view.
 */
@Singleton
class PreferencesSavedViewRepository @Inject constructor(private val store: DataStore<Preferences>) : SavedViewRepository {

    override val views: Flow<List<SavedView>> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { decode(it[KEY]) }
        .distinctUntilChanged()

    override suspend fun save(view: SavedView) {
        store.edit { prefs ->
            val current = decode(prefs[KEY])
            val updated = if (current.any { it.id == view.id }) current.map { if (it.id == view.id) view else it } else current + view
            prefs[KEY] = encode(updated)
        }
    }

    override suspend fun delete(id: String) {
        store.edit { prefs -> prefs[KEY] = encode(decode(prefs[KEY]).filterNot { it.id == id }) }
    }

    override suspend fun upsertAll(views: List<SavedView>) {
        if (views.isEmpty()) return
        store.edit { prefs ->
            val incoming = views.associateBy { it.id }
            val current = decode(prefs[KEY])
            val kept = current.map { incoming[it.id] ?: it }
            val known = current.mapTo(HashSet()) { it.id }
            prefs[KEY] = encode(kept + views.filter { it.id !in known })
        }
    }

    internal companion object {
        val KEY = stringPreferencesKey("saved_views")

        fun encode(views: List<SavedView>): String = SavedViewsJson.encode(views)

        fun decode(raw: String?): List<SavedView> = SavedViewsJson.decode(raw)
    }
}

/**
 * The JSON form of saved views, shared by the settings store and backup files. Each entry is
 * decoded on its own: an unreadable one (say, from a newer app version) is skipped.
 */
object SavedViewsJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(views: List<SavedView>): String = json.encodeToString(views.map { it.toDto() })

    fun decode(raw: String?): List<SavedView> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element: JsonElement ->
            runCatching { json.decodeFromJsonElement(SavedViewDto.serializer(), element).toModel() }.getOrNull()
        }
    }
}

@Serializable
internal data class SavedViewDto(
    val id: String,
    val name: String,
    val range: RangeDto,
    val view: String,
    val filter: FilterDto = FilterDto(),
    val pinned: Boolean = true,
)

/** kind: period | preset | custom | all. */
@Serializable
internal data class RangeDto(
    val kind: String,
    val granularity: String? = null,
    val date: String? = null,
    val preset: String? = null,
    val start: String? = null,
    val end: String? = null,
)

@Serializable
internal data class FilterDto(
    val categories: List<String> = emptyList(),
    val min: Long? = null,
    val max: Long? = null,
    val days: String = "ALL",
    val weekdays: List<String> = emptyList(),
    val text: String = "",
    val hasNote: Boolean? = null,
    val sources: List<String> = emptyList(),
)

private inline fun <reified E : Enum<E>> String?.toEnum(): E? = this?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

internal fun SavedView.toDto() = SavedViewDto(
    id = id,
    name = name,
    range = when (val r = range) {
        is RangeSpec.Period -> RangeDto("period", granularity = r.granularity.name, date = r.anchor.toString())
        is RangeSpec.Preset -> RangeDto("preset", preset = r.preset.name)
        is RangeSpec.Custom -> RangeDto("custom", start = r.range.start.toString(), end = r.range.endInclusive.toString())
        RangeSpec.AllTime -> RangeDto("all")
    },
    view = view.name,
    filter = FilterDto(
        categories = filter.categoryIds.map { it.value }.sorted(),
        min = filter.minAmountMinor,
        max = filter.maxAmountMinor,
        days = filter.days.name,
        weekdays = filter.weekdays.map { it.name }.sorted(),
        text = filter.text,
        hasNote = filter.hasNote,
        sources = filter.sources.map { it.name }.sorted(),
    ),
    pinned = pinned,
)

internal fun SavedViewDto.toModel(): SavedView = SavedView(
    id = id,
    name = name,
    range = when (range.kind) {
        "period" -> RangeSpec.Period(requireNotNull(range.granularity.toEnum<Granularity>()), LocalDate.parse(range.date))
        "preset" -> RangeSpec.Preset(requireNotNull(range.preset.toEnum<RangePreset>()))
        "custom" -> RangeSpec.Custom(DateRange(LocalDate.parse(range.start), LocalDate.parse(range.end)))
        "all" -> RangeSpec.AllTime
        else -> error("unknown range ${range.kind}")
    },
    view = view.toEnum<ExploreView>() ?: ExploreView.LIST,
    filter = ExpenseFilter(
        categoryIds = filter.categories.map(::CategoryId).toSet(),
        minAmountMinor = filter.min,
        maxAmountMinor = filter.max,
        days = filter.days.toEnum<DayFilter>() ?: DayFilter.ALL,
        weekdays = filter.weekdays.mapNotNull { it.toEnum<DayOfWeek>() }.toSet(),
        text = filter.text,
        hasNote = filter.hasNote,
        sources = filter.sources.mapNotNull { it.toEnum<TransactionSource>() }.toSet(),
    ),
    pinned = pinned,
)
