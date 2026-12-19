package app.rozbudget.feature.onboarding

import app.rozbudget.core.domain.backup.BackupException
import app.rozbudget.core.domain.backup.BackupGroup
import app.rozbudget.core.domain.backup.BackupImportOutcome
import app.rozbudget.core.domain.backup.BackupImportPreview
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.backup.BackupSummary
import app.rozbudget.core.domain.backup.ExportedBackup
import app.rozbudget.core.domain.backup.ImportMode
import app.rozbudget.core.domain.backup.RestoreOutcome
import app.rozbudget.core.model.MoneyFormat
import app.rozbudget.core.testing.FakeSettingsRepository
import app.rozbudget.core.testing.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ImportViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val karachi = ZoneId.of("Asia/Karachi")

    private fun preview(mode: ImportMode = ImportMode.RESTORE, new: Int = 3, updated: Int = 0, unchanged: Int = 0) = BackupImportPreview(
        uri = "content://picked/1",
        fileName = "rozbudget-backup-2026-12-18T0948.rozbudget",
        fingerprint = "abc",
        summary = BackupSummary(Instant.parse("2026-12-18T04:48:00Z"), "0.1.0", categories = 12, transactions = 3_912),
        expenses = 4_013,
        expenseTotalMinor = 1_234_567_850,
        hiddenIncome = 45,
        firstDate = LocalDate.of(2022, 3, 1),
        lastDate = LocalDate.of(2026, 12, 16),
        groups = listOf(BackupGroup("Food & Drinks", listOf("Restaurants", "Office lunch")), BackupGroup("Shopping", emptyList())),
        categoryCount = 2,
        mode = mode,
        newRecords = new,
        updatedRecords = updated,
        unchangedRecords = unchanged,
        newCategories = 1,
    )

    private class FakeBackups(private val preview: BackupImportPreview?, private val importFails: Boolean = false) : BackupService {
        var imported: BackupImportPreview? = null
        var replaced: Boolean? = null
        var undone = false
        override suspend fun exportForSharing(): ExportedBackup = error("unused")
        override suspend fun createBackup(): app.rozbudget.core.domain.backup.CreatedBackup = error("unused")
        override suspend fun previousInstallSnapshot(): BackupSummary? = null
        override suspend fun restorePreviousInstall(): RestoreOutcome = error("unused")
        override suspend fun inspectFile(uri: String) = preview ?: throw BackupException("This file isn't a Roz Budget backup")
        override suspend fun importFile(preview: BackupImportPreview, replace: Boolean): BackupImportOutcome {
            if (importFails) throw BackupException("The file changed after it was checked. Choose it again.")
            imported = preview
            replaced = replace
            val mode = if (replace && preview.mode == ImportMode.MERGE) ImportMode.REPLACE else preview.mode
            return BackupImportOutcome(mode, preview.newRecords, preview.updatedRecords, preview.unchangedRecords, 1, 3_912, 3_912, true)
        }
        override suspend fun safetyCopy(): BackupSummary? = null
        override suspend fun undoReplace(): BackupImportOutcome {
            undone = true
            return BackupImportOutcome(ImportMode.REPLACE, 830, 0, 0, 40, 830, 830, true)
        }
    }

    @Test fun replaceIsOfferedOnlyWhenMergingAndUndoPutsDataBack() = runTest(main.dispatcher) {
        val backups = FakeBackups(preview(ImportMode.MERGE, new = 2, updated = 0, unchanged = 4_055))
        val vm = ImportViewModel(backups, FakeSettingsRepository())
        vm.onFilePicked("content://picked/1")
        vm.onReplaceChosen(true)
        assertThat((vm.state.value as ImportUiState.Preview).replace).isTrue()
        vm.onImport()
        assertThat(backups.replaced).isTrue()
        val done = vm.state.value as ImportUiState.Done
        assertThat(done.outcome.mode).isEqualTo(ImportMode.REPLACE)
        assertThat(done.undone).isFalse()

        vm.onUndo()
        assertThat(backups.undone).isTrue()
        assertThat((vm.state.value as ImportUiState.Done).undone).isTrue()
    }

    @Test fun aFileChosenElsewhereOpensItsPreviewOnce() = runTest(main.dispatcher) {
        val vm = ImportViewModel(FakeBackups(preview(ImportMode.MERGE, new = 2, updated = 0, unchanged = 9)), FakeSettingsRepository())
        vm.start("file:///cache/drive-downloads/rozbudget-backup-a.rozbudget", undo = false)
        assertThat(vm.state.value).isInstanceOf(ImportUiState.Preview::class.java)

        vm.onReplaceChosen(true)
        vm.start("file:///cache/drive-downloads/rozbudget-backup-a.rozbudget", undo = false) // recomposed: no restart
        assertThat((vm.state.value as ImportUiState.Preview).replace).isTrue()
    }

    @Test fun undoFromBackupSettingsPutsDataBack() = runTest(main.dispatcher) {
        val backups = FakeBackups(null)
        val vm = ImportViewModel(backups, FakeSettingsRepository())
        vm.start(uri = null, undo = true)
        assertThat(backups.undone).isTrue()
        assertThat((vm.state.value as ImportUiState.Done).undone).isTrue()
    }

    @Test fun noFileMeansThePicker() = runTest(main.dispatcher) {
        val vm = ImportViewModel(FakeBackups(null), FakeSettingsRepository())
        vm.start(uri = null, undo = false)
        assertThat(vm.state.value).isEqualTo(ImportUiState.Idle)
    }

    @Test fun replaceCannotBeChosenForAPlainRestore() = runTest(main.dispatcher) {
        val backups = FakeBackups(preview())
        val vm = ImportViewModel(backups, FakeSettingsRepository())
        vm.onFilePicked("content://picked/1")
        vm.onReplaceChosen(true)
        assertThat((vm.state.value as ImportUiState.Preview).replace).isFalse()
        vm.onImport()
        assertThat(backups.replaced).isFalse()
    }

    @Test fun previewDescribesTheFile() {
        val m = ImportViewModel.toModel(preview(), MoneyFormat(showDecimals = false), karachi)
        assertThat(m.madeOn).isEqualTo("18 Dec 2026, 9:48 am")
        assertThat(m.records).isEqualTo(3_912)
        assertThat(m.dateRange).isEqualTo("1 Mar 2022 – 16 Dec 2026")
        assertThat(m.expenseTotal).isEqualTo("Rs 12,345,679") // rounded half-up with paisa hidden
        assertThat(m.groups.map { it.children }).containsExactly("Restaurants, Office lunch", "—").inOrder()
        assertThat(m.merging).isFalse()
    }

    @Test fun mergePreviewCountsChanges() {
        val m = ImportViewModel.toModel(preview(ImportMode.MERGE, new = 2, updated = 1, unchanged = 4_055), MoneyFormat(), karachi)
        assertThat(m.merging).isTrue()
        assertThat(m.changes).isEqualTo(3)
    }

    @Test fun pickPreviewImport() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val backups = FakeBackups(preview())
        val vm = ImportViewModel(backups, settings)
        vm.onFilePicked("content://picked/1")
        assertThat(vm.state.value).isInstanceOf(ImportUiState.Preview::class.java)
        vm.onImport()
        val done = vm.state.value as ImportUiState.Done
        assertThat(done.outcome.fullyVerified).isTrue()
        assertThat(backups.imported?.uri).isEqualTo("content://picked/1")
        assertThat(settings.state.value.onboardingCompleted).isTrue()
    }

    @Test fun notABackupShowsWhy() = runTest(main.dispatcher) {
        val vm = ImportViewModel(FakeBackups(null), FakeSettingsRepository())
        vm.onFilePicked("content://picked/csv")
        assertThat((vm.state.value as ImportUiState.Failed).message).isEqualTo("This file isn't a Roz Budget backup")
    }

    @Test fun failedImportSaysNothingChanged() = runTest(main.dispatcher) {
        val settings = FakeSettingsRepository()
        val vm = ImportViewModel(FakeBackups(preview(), importFails = true), settings)
        vm.onFilePicked("content://picked/1")
        vm.onImport()
        assertThat((vm.state.value as ImportUiState.Failed).message).startsWith("Nothing was changed.")
        assertThat(settings.state.value.onboardingCompleted).isFalse()
    }

    @Test fun resetGoesBackToTheStart() = runTest(main.dispatcher) {
        val vm = ImportViewModel(FakeBackups(preview()), FakeSettingsRepository())
        vm.onFilePicked("content://picked/1")
        vm.reset()
        assertThat(vm.state.value).isEqualTo(ImportUiState.Idle)
        vm.onImport() // nothing previewed any more: ignored
        assertThat(vm.state.value).isEqualTo(ImportUiState.Idle)
    }
}
