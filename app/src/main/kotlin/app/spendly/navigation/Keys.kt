package app.spendly.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Top-level destinations shown in the bottom bar. */
sealed interface TabKey : NavKey

@Serializable data object HomeKey : TabKey

@Serializable data object ExploreKey : TabKey

@Serializable data object InsightsKey : TabKey

@Serializable data object SettingsKey : NavKey

/** Add (editId == null) or edit an expense. [source] is a TransactionSource name. */
@Serializable data class EntryKey(val editId: String? = null, val source: String = "APP") : NavKey

@Serializable data object WelcomeKey : NavKey

/** Import of a Spendly backup file; [fromOnboarding] decides where "Open Spendly" leads. */
@Serializable data class ImportKey(val fromOnboarding: Boolean) : NavKey

@Serializable data object CategoriesKey : NavKey

/** Create (id == null, optionally inside [parentId]) or edit a category. */
@Serializable data class CategoryEditKey(val id: String? = null, val parentId: String? = null) : NavKey

/** Order the groups ([parentId] null) or the categories of one group. */
@Serializable data class CategoryReorderKey(val parentId: String? = null) : NavKey

@Serializable data object RecentlyDeletedKey : NavKey

/** Insights for one category or group over the shared period. */
@Serializable data class CategoryInsightKey(val id: String) : NavKey

@Serializable data object CompareKey : NavKey

@Serializable data object YearTableKey : NavKey
