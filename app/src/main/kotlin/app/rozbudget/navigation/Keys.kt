package app.rozbudget.navigation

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

/**
 * Import of a Roz Budget backup file; [fromOnboarding] decides where "Open Roz Budget" leads. [uri]: a file
 * already chosen (a Google Drive backup). [undo]: put back the data from before the last Replace.
 */
@Serializable data class ImportKey(val fromOnboarding: Boolean, val uri: String? = null, val undo: Boolean = false) : NavKey

@Serializable data object DeleteDataKey : NavKey

@Serializable data object LicencesKey : NavKey

/** Backup & restore: Google Drive, backup files. */
@Serializable data class BackupKey(val fromOnboarding: Boolean = false) : NavKey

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
