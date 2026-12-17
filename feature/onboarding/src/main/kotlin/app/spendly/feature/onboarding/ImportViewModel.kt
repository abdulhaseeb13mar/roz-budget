package app.spendly.feature.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.spendly.core.domain.importer.CategorySeeder
import app.spendly.core.domain.importer.ImportFileException
import app.spendly.core.domain.importer.ImportOutcome
import app.spendly.core.domain.importer.ImportPreview
import app.spendly.core.domain.importer.WalletImportService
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
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@Immutable
data class GroupSummary(val name: String, val children: String)

@Immutable
data class PreviewModel(
    val fileName: String,
    val timeZone: String,
    val rows: Int,
    val dateRange: String,
    val expenses: Int,
    val expenseTotal: String,
    val hiddenIncome: Int,
    val groups: ImmutableList<GroupSummary>,
    val categoryCount: Int,
    val warnings: ImmutableList<String>,
    val warningCount: Int,
    val alreadyPresent: Int,
    val newRows: Int,
)

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Reading : ImportUiState
    data class Preview(val model: PreviewModel) : ImportUiState
    data object Importing : ImportUiState
    data class Done(val outcome: ImportOutcome, val undone: Boolean = false) : ImportUiState
    data class Failed(val message: String) : ImportUiState
}

@HiltViewModel
class ImportViewModel @Inject constructor(
    private val service: WalletImportService,
    private val seeder: CategorySeeder,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val mutable = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val state: StateFlow<ImportUiState> = mutable.asStateFlow()
    private var preview: ImportPreview? = null

    fun onFilePicked(uri: String) {
        mutable.value = ImportUiState.Reading
        viewModelScope.launch {
            mutable.value = try {
                val p = service.preview(uri)
                preview = p
                ImportUiState.Preview(toModel(p, settings.settings.first().moneyFormat))
            } catch (e: ImportFileException) {
                ImportUiState.Failed(e.message ?: "Couldn't read the file")
            }
        }
    }

    fun onImport() {
        val p = preview ?: return
        mutable.value = ImportUiState.Importing
        viewModelScope.launch {
            mutable.value = try {
                val outcome = service.import(p)
                settings.update { it.copy(onboardingCompleted = true) }
                ImportUiState.Done(outcome)
            } catch (e: Exception) {
                ImportUiState.Failed("Import failed and nothing was changed: ${e.message}")
            }
        }
    }

    fun onUndo() {
        val done = mutable.value as? ImportUiState.Done ?: return
        viewModelScope.launch {
            service.undo(done.outcome.batchId)
            mutable.value = done.copy(undone = true)
        }
    }

    fun reset() {
        preview = null
        mutable.value = ImportUiState.Idle
    }

    /** "Start fresh": starter categories, then straight into the app. */
    fun startFresh(onDone: () -> Unit) {
        viewModelScope.launch {
            seeder.seedDefaultsIfEmpty()
            settings.update { it.copy(onboardingCompleted = true) }
            onDone()
        }
    }

    internal companion object {
        private val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

        fun toModel(p: ImportPreview, format: MoneyFormat): PreviewModel {
            val plan = p.plan
            val zone = plan.zone
            val offset = zone.rules.getOffset(java.time.Instant.now())
            val groups = plan.categories.filter { it.parentId == null }.map { g ->
                GroupSummary(g.name, plan.categories.filter { it.parentId == g.id }.joinToString { it.name }.ifEmpty { "—" })
            }
            val first = plan.firstDate
            val last = plan.lastDate
            return PreviewModel(
                fileName = p.fileName ?: "Selected file",
                timeZone = "${zone.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} (UTC${if (offset.totalSeconds == 0) "" else offset.id})",
                rows = plan.rowsRead,
                dateRange = if (first != null && last != null) "${first.format(day)} – ${last.format(day)}" else "—",
                expenses = plan.expenses.size,
                expenseTotal = MoneyFormatter.format(plan.expenseTotalMinor, format),
                hiddenIncome = plan.incomeCount,
                groups = groups.toImmutableList(),
                categoryCount = plan.childCategoryCount,
                warnings = plan.issues.take(MAX_WARNINGS).map { "Line ${it.line}: ${it.reason}" }.toImmutableList(),
                warningCount = plan.issues.size,
                alreadyPresent = p.alreadyPresent,
                newRows = p.newRows,
            )
        }

        private const val MAX_WARNINGS = 20

    }
}
