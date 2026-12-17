package app.spendly.core.domain.wallet

import app.spendly.core.model.TransactionType
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Synthetic rows only; the golden test on real data lives in the git-ignored realdata/ folder. */
class WalletImportPlannerTest {
    private val karachi = ZoneId.of("Asia/Karachi")
    private val header =
        "account;category;currency;amount;ref_currency_amount;type;payment_type;payment_type_local;note;date;" +
            "gps_latitude;gps_longitude;gps_accuracy_in_meters;warranty_in_month;transfer;payee;labels;envelope_id;custom_category"

    private fun row(
        category: String,
        amount: String,
        date: String,
        envelope: String,
        type: String = "Expenses",
        currency: String = "PKR",
        transfer: String = "false",
        note: String = "",
        custom: String = "false",
        payee: String = "",
    ) = "Cash;$category;$currency;$amount;$amount;$type;CASH;Cash;$note;$date;;;;0;$transfer;$payee;;$envelope;$custom"

    private fun plan(vararg rows: String) = WalletImportPlanner.plan((listOf(header) + rows).joinToString("\n"), karachi)

    @Test fun expensesBecomePositiveMinorUnitsWithLocalStamps() {
        val p = plan(row("Pharmacy", "-140.00", "2026-12-16 20:35:57", "2011"))
        val tx = p.transactions.single()
        assertThat(tx.type).isEqualTo(TransactionType.EXPENSE)
        assertThat(tx.amountMinor).isEqualTo(14_000)
        assertThat(tx.localDate).isEqualTo(LocalDate.of(2026, 12, 16))
        assertThat(tx.utcOffsetMinutes).isEqualTo(300)
        assertThat(tx.occurredAt).isEqualTo(Instant.parse("2026-12-16T15:35:57Z"))
        assertThat(tx.originRef).isEqualTo("wallet:2011:Pharmacy")
    }

    @Test fun categoriesNestUnderEnvelopeGroups() {
        val p = plan(
            row("Pharmacy", "-140.00", "2026-12-16 20:35:57", "2011"),
            row("Shopping", "-500.00", "2026-12-15 10:00:00", "2010"),
            row("food delivery", "-900.00", "2026-12-14 21:00:00", "1002", custom = "true"),
            row("Home food", "-660.00", "2026-12-14 20:00:00", "1002"),
        )
        val byName = p.categories.associateBy { it.name }
        assertThat(p.groupCount).isEqualTo(2)
        assertThat(byName.getValue("Pharmacy").parentId).isEqualTo(byName.getValue("Shopping").id)
        assertThat(byName.getValue("Shopping").parentId).isNull() // group-level entry attaches to the group
        assertThat(byName.getValue("food delivery").parentId).isEqualTo(byName.getValue("Food & Drinks").id)
        assertThat(byName.getValue("food delivery").iconKey).isEqualTo("moped")
        assertThat(byName.getValue("Home food").id).isNotEqualTo(byName.getValue("food delivery").id)
        assertThat(p.transactions[1].categoryId).isEqualTo(byName.getValue("Shopping").id)
        // Groups come first so parents are inserted before children.
        assertThat(p.categories.take(2).all { it.parentId == null }).isTrue()
    }

    @Test fun incomeIsKeptButMarked() {
        val p = plan(row("Income", "25000.00", "2026-12-01 09:00:00", "10011", type = "Income"))
        assertThat(p.transactions.single().type).isEqualTo(TransactionType.INCOME)
        assertThat(p.incomeCount).isEqualTo(1)
        assertThat(p.expenses).isEmpty()
    }

    @Test fun idsAreDeterministicAndDuplicatesGetOccurrenceNumbers() {
        val r = row("Parking", "-30.00", "2026-12-10 10:00:00", "5001")
        val a = plan(r, r)
        val b = plan(r, r)
        assertThat(a.transactions.map { it.id }).isEqualTo(b.transactions.map { it.id })
        assertThat(a.transactions[0].id).isNotEqualTo(a.transactions[1].id)
        assertThat(a.categories.map { it.id }).isEqualTo(b.categories.map { it.id })
    }

    @Test fun badRowsAreReportedNotDropped() {
        val p = plan(
            row("Fuel", "-500.00", "2026-12-10 10:00:00", "5000"),
            row("Fuel", "-500.00", "2026-12-10 10:00:00", "5000", transfer = "true"),
            row("Fuel", "-500.00", "2026-12-10 10:00:00", "5000", currency = "USD"),
            row("Fuel", "0.00", "2026-12-10 10:00:00", "5000"),
            row("Fuel", "abc", "2026-12-10 10:00:00", "5000"),
            row("Fuel", "-500.00", "10/12/2026", "5000"),
            row("Fuel", "500.00", "2026-12-10 10:00:00", "5000"),
            row("Fuel", "-500.123", "2026-12-10 10:00:00", "5000"),
            row("Fuel", "-500.00", "2026-12-10 10:00:00", "5000", type = "Transfer"),
            "Cash;Fuel;PKR",
        )
        assertThat(p.transactions).hasSize(1)
        assertThat(p.issues.map { it.line }).containsExactly(3, 4, 5, 6, 7, 8, 9, 10, 11).inOrder()
        assertThat(p.rowsRead).isEqualTo(10)
    }

    @Test fun unknownEnvelopeGoesToOther() {
        val p = plan(row("Mystery", "-10.00", "2026-12-10 10:00:00", ""))
        assertThat(p.categories.map { it.name }).containsExactly("Other", "Mystery").inOrder()
        assertThat(p.categories.last().iconKey).isEqualTo(WalletCatalog.DEFAULT_ICON)
    }

    @Test fun payeeAndNoteAreCombined() {
        val p = plan(row("Taxi", "-300.00", "2026-12-10 10:00:00", "4001", note = "to office", payee = "Careem"))
        assertThat(p.transactions.single().note).isEqualTo("Careem · to office")
    }

    @Test fun columnsAreMatchedByName() {
        val text = "date;amount;category;type;currency;envelope_id\n2026-12-10 10:00:00;-45.50;Taxi;Expenses;PKR;4001"
        val p = WalletImportPlanner.plan(text, karachi)
        assertThat(p.transactions.single().amountMinor).isEqualTo(4_550)
    }

    @Test fun rejectsFilesThatAreNotWalletExports() {
        assertThrows(WalletImportPlanner.NotAWalletExport::class.java) { WalletImportPlanner.plan("", karachi) }
        assertThrows(WalletImportPlanner.NotAWalletExport::class.java) { WalletImportPlanner.plan("name,age\nbob,3", karachi) }
    }
}
