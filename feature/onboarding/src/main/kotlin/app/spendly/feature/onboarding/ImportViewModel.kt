package app.spendly.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.spendly.core.domain.backup.BackupException
import app.spendly.core.domain.backup.BackupImportOutcome
import app.spendly.core.domain.backup.BackupImportPreview
import app.spendly.core.domain.backup.BackupService
import app.spendly.core.domain.backup.ImportMode
import app.spendly.core.domain.money.MoneyFormatter
import app.spendly.core.domain.repository.SettingsRepository
import app.spendly.core.model.MoneyFormat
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
) {
    val changes: Int get() = newRecords + updatedRecords
}

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Reading : ImportUiState
    data class Preview(val model: PreviewModel) : ImportUiState
    data object Importing : ImportUiState
    data class Done(val outcome: BackupImportOutcome) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

/** Imports a Spendly backup file: whole into an empty Spendly, merged into existing data otherwise. */
@HiltViewModel
class ImportViewModel @Inject constructor(private val backups: BackupService, private val settings: SettingsRepository) : ViewModel() {

    private val mutable = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val state: StateFlow<ImportUiState> = mutable.asStateFlow()
    private var preview: BackupImportPreview? = null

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

    fun onImport() {
        val p = preview ?: return
        mutable.value = ImportUiState.Importing
        viewModelScope.launch {
            mutable.value = try {
                val outcome = backups.importFile(p)
                settings.update { it.copy(onboardingCompleted = true) }
                ImportUiState.Done(outcome)
            } catch (e: BackupException) {
                ImportUiState.Failed("Nothing was changed. ${e.message}")
            } catch (e: Exception) {
                ImportUiState.Failed("Import failed and nothing was changed: ${e.message}")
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
            )
        }
    }
}
