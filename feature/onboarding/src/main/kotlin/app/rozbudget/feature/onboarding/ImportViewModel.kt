package app.rozbudget.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.BackupImportPreview
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.domain.money.MoneyFormatter
import app.rozbudget.core.domain.repository.SettingsRepository
import app.rozbudget.core.model.MoneyFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@Immutable
data class GroupSummary(val name: String, val children: String)

@Immutable
data class PreviewModel(
    val fileName: String,
    /** "18 Dec 2026, 9:48 am" */
    val madeOn: String,
    val records: Int,
    val dateRange: String,
    val expenses: Int,
    val expenseTotal: String,
    val hiddenIncome: Int,
    val groups: ImmutableList<GroupSummary>,
    val categoryCount: Int,
    val merging: Boolean,
    val newRecords: Int,
    val updatedRecords: Int,
    val unchangedRecords: Int,
    val newCategories: Int,
    /** Expenses on this phone now, which a Replace would take away (a copy is kept). */
    val currentExpenses: Int = 0,
) {
    val changes: Int get() = newRecords + updatedRecords
}

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Reading : ImportUiState

    /** [replace]: the file goes in place of this phone's data instead of merging (only when merging applies). */
    data class Preview(val model: PreviewModel, val replace: Boolean = false) : ImportUiState
    data object Importing : ImportUiState

    /** [undone]: the outcome of putting the data from before a Replace back. */
    data class Done(val outcome: BackupImportOutcome, val undone: Boolean = false) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

/**
 * Imports a Roz Budget backup file: whole into an empty Roz Budget; into existing data merged, or, if
 * chosen, in place of it (a copy is kept, and Undo puts it back).
 */
@HiltViewModel
class ImportViewModel @Inject constructor(private val backups: BackupService, private val settings: SettingsRepository) : ViewModel() {

    private val mutable = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val state: StateFlow<ImportUiState> = mutable.asStateFlow()
    private var preview: BackupImportPreview? = null
    private var started = false

    /** Opens on a file chosen elsewhere (a Google Drive backup), or puts back the data from before the last Replace. Once per screen. */
    fun start(uri: String?, undo: Boolean) {
        if (started) return
        started = true
        when {
            undo -> onUndo()
            uri != null -> onFilePicked(uri)
        }
    }

    fun onFilePicked(uri: String) {
        mutable.value = ImportUiState.Reading
        viewModelScope.launch {
            mutable.value = try {
                val p = backups.inspectFile(uri)
                preview = p
                ImportUiState.Preview(toModel(p, settings.settings.first().moneyFormat, ZoneId.systemDefault()))
            } catch (e: BackupException) {
                ImportUiState.Failed(e.message ?: "Couldn't read the file")
            }
        }
    }

    fun onReplaceChosen(replace: Boolean) {
        val current = mutable.value as? ImportUiState.Preview ?: return
        if (current.model.merging) mutable.value = current.copy(replace = replace)
    }

    fun onImport() {
        val p = preview ?: return
        val replace = (mutable.value as? ImportUiState.Preview)?.replace == true
        mutable.value = ImportUiState.Importing
        viewModelScope.launch {
            mutable.value = try {
                val outcome = backups.importFile(p, replace)
                settings.update { it.copy(onboardingCompleted = true) }
                ImportUiState.Done(outcome)
            } catch (e: BackupException) {
                ImportUiState.Failed("Nothing was changed. ${e.message}")
            } catch (e: Exception) {
                ImportUiState.Failed("Import failed and nothing was changed: ${e.message}")
            }
        }
    }

    /** After a Replace: puts the data from before it back. */
    fun onUndo() {
        mutable.value = ImportUiState.Importing
        viewModelScope.launch {
            mutable.value = try {
                ImportUiState.Done(backups.undoReplace(), undone = true)
            } catch (e: Exception) {
                ImportUiState.Failed("Couldn't put your earlier data back: ${e.message}. It is still kept; try again from Settings › Backup & restore.")
            }
        }
    }

    fun reset() {
        preview = null
        mutable.value = ImportUiState.Idle
    }

    internal companion object {
        private val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        private val made = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

        fun toModel(p: BackupImportPreview, format: MoneyFormat, zone: ZoneId): PreviewModel {
            val first = p.firstDate
            val last = p.lastDate
            return PreviewModel(
                fileName = p.fileName ?: "Selected file",
                madeOn = p.summary.createdAt.atZone(zone).format(made).replace("AM", "am").replace("PM", "pm"),
                records = p.summary.transactions,
                dateRange = if (first != null && last != null) "${first.format(day)} – ${last.format(day)}" else "—",
                expenses = p.expenses,
                expenseTotal = MoneyFormatter.format(p.expenseTotalMinor, format),
                hiddenIncome = p.hiddenIncome,
                groups = p.groups.map { GroupSummary(it.name, it.categories.joinToString().ifEmpty { "—" }) }.toImmutableList(),
                categoryCount = p.categoryCount,
                merging = p.mode == ImportMode.MERGE,
                newRecords = p.newRecords,
                updatedRecords = p.updatedRecords,
                unchangedRecords = p.unchangedRecords,
                newCategories = p.newCategories,
                currentExpenses = p.currentExpenses,
            )
        }
    }
}
