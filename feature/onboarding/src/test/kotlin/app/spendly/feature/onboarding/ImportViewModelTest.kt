package app.spendly.feature.onboarding

import app.spendly.core.domain.importer.CategorySeeder
import app.spendly.core.domain.importer.ImportFileException
import app.spendly.core.domain.importer.ImportOutcome
import app.spendly.core.domain.importer.ImportPreview
import app.spendly.core.domain.importer.WalletImportService
import app.spendly.core.domain.wallet.WalletImportPlanner
import app.spendly.core.model.MoneyFormat
import app.spendly.core.testing.FakeSettingsRepository
import app.spendly.core.testing.MainDispatcherRule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

class ImportViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val csv = """
        account;category;currency;amount;ref_currency_amount;type;payment_type;payment_type_local;note;date;gps_latitude;gps_longitude;gps_accuracy_in_meters;warranty_in_month;transfer;payee;labels;envelope_id;custom_category
        Cash;Fuel;PKR;-5000.00;-5000.00;Expenses;CASH;Cash;;2026-12-01 09:15:00;;;;0;false;Shell;;4001;false
        Cash;Restaurant, fast-food;PKR;-1250.50;-1250.50;Expenses;CASH;Cash;biryani;2026-12-02 13:00:00;;;;0;false;;;1002;false
        Cash;Wage, invoices;PKR;90000.00;90000.00;Income;CASH;Cash;;2026-12-01 10:00:00;;;;0;false;;;10001;false
        Cash;Fuel;PKR;oops;-1.00;Expenses;CASH;Cash;;2026-12-03 09:15:00;;;;0;false;;;4001;false
    """.trimIndent()

    private val plan = WalletImportPlanner.plan(csv, ZoneId.of("Asia/Karachi"))

    private class FakeService(private val preview: ImportPreview?) : WalletImportService {
        var imported = 0
        var undone: String? = null
        override suspend fun preview(uri: String) = preview ?: throw ImportFileException("This doesn't look like a Wallet export")
        override suspend fun import(preview: ImportPreview): ImportOutcome {
            imported++
            return ImportOutcome("b1", preview.newRows, 0, 3, preview.plan.transactions.size, preview.plan.transactions.size, emptyList())
        }
        override suspend fun undo(batchId: String) {
            undone = batchId
        }
    }

    private class FakeSeeder : CategorySeeder {
        var calls = 0
        override suspend fun seedDefaultsIfEmpty(): Int {
            calls++
            return 47
        }
    }

    private val settings = FakeSettingsRepository()

    @Test fun previewSummarisesThePlan() {
        val m = ImportViewModel.toModel(ImportPreview("wallet.csv", "abc", plan, alreadyPresent = 1), MoneyFormat())
        assertThat(m.rows).isEqualTo(4)
        assertThat(m.expenses).isEqualTo(2)
        assertThat(m.expenseTotal).isEqualTo("Rs 6,251")
        assertThat(m.hiddenIncome).isEqualTo(1)
        assertThat(m.dateRange).isEqualTo("1 Dec 2026 – 2 Dec 2026")
        assertThat(m.warningCount).isEqualTo(1)
        assertThat(m.warnings.single()).startsWith("Line 5:")
        assertThat(m.newRows).isEqualTo(2)
        assertThat(m.timeZone).contains("UTC+05:00")
        assertThat(m.groups.map { it.name }).containsExactly("Food & Drinks", "Transportation", "Income")
    }

    @Test fun pickPreviewImportUndo() = runTest(main.dispatcher) {
        val service = FakeService(ImportPreview("wallet.csv", "abc", plan, 0))
        val vm = ImportViewModel(service, FakeSeeder(), settings)
        vm.onFilePicked("content://x")
        assertThat(vm.state.value).isInstanceOf(ImportUiState.Preview::class.java)
        assertThat(settings.state.value.onboardingCompleted).isFalse()
        vm.onImport()
        val done = vm.state.value as ImportUiState.Done
        assertThat(done.outcome.fullyVerified).isTrue()
        assertThat(settings.state.value.onboardingCompleted).isTrue()
        vm.onUndo()
        assertThat(service.undone).isEqualTo("b1")
        assertThat((vm.state.value as ImportUiState.Done).undone).isTrue()
    }

    @Test fun unreadableFileFailsWithoutWriting() = runTest(main.dispatcher) {
        val service = FakeService(null)
        val vm = ImportViewModel(service, FakeSeeder(), settings)
        vm.onFilePicked("content://bad")
        assertThat((vm.state.value as ImportUiState.Failed).message).contains("Wallet export")
        vm.onImport()
        assertThat(service.imported).isEqualTo(0)
    }

    @Test fun undoNeverLeavesTheUserWithoutCategories() = runTest(main.dispatcher) {
        val seeder = FakeSeeder()
        val vm = ImportViewModel(FakeService(ImportPreview("wallet.csv", "abc", plan, 0)), seeder, settings)
        vm.onFilePicked("content://x")
        vm.onImport()
        vm.onUndo()
        assertThat(seeder.calls).isEqualTo(1)
    }
}
