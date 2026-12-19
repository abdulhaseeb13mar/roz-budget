package app.rozbudget.core.backup

import app.rozbudget.core.domain.backup.BackupException
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCodecTest {
    private val at = Instant.parse("2026-12-18T04:30:00Z")

    private fun encode(data: BackupData = Samples.data) = BackupCodec.encode(data, 1, "0.1.0", at)

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (n, b) ->
                z.putNextEntry(ZipEntry(n))
                z.write(b)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun entries(bytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        java.util.zip.ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                map[e.name] = z.readBytes()
            }
        }
        return map
    }

    private fun reject(bytes: ByteArray): String = assertThrows(BackupException::class.java) { BackupCodec.decode(bytes) }.message!!

    @Test fun roundTripIsLossless() {
        val decoded = BackupCodec.decode(encode())
        assertThat(decoded.data).isEqualTo(Samples.data.canonical())
        assertThat(decoded.manifest.counts).isEqualTo(BackupCounts(4, 3, 1, 1))
        assertThat(decoded.manifest.createdAt).isEqualTo("2026-12-18T04:30:00Z")
        assertThat(decoded.summary.transactions).isEqualTo(2) // tombstones are not counted for people
    }

    @Test fun dataBytesAreCanonical() {
        val shuffled = Samples.data.copy(
            categories = Samples.data.categories.reversed(),
            transactions = Samples.data.transactions.reversed(),
        )
        assertThat(BackupCodec.dataBytes(shuffled)).isEqualTo(BackupCodec.dataBytes(Samples.data))
        assertThat(BackupCodec.readManifest(encode(shuffled)).dataSha256).isEqualTo(BackupCodec.readManifest(encode()).dataSha256)
    }

    @Test fun tamperedDataIsRejected() {
        val e = entries(encode())
        val data = e.getValue("data.json").decodeToString().replace("\"amountMinor\":45000", "\"amountMinor\":46000").encodeToByteArray()
        assertThat(reject(zip("manifest.json" to e.getValue("manifest.json"), "data.json" to data))).contains("checksum")
    }

    @Test fun countsMustMatch() {
        val e = entries(encode())
        val manifest = e.getValue("manifest.json").decodeToString().replace("\"transactions\":3", "\"transactions\":4").encodeToByteArray()
        assertThat(reject(zip("manifest.json" to manifest, "data.json" to e.getValue("data.json")))).contains("counts")
    }

    @Test fun newerFormatAsksForUpdate() {
        val e = entries(encode())
        val manifest = e.getValue("manifest.json").decodeToString().replace("\"formatVersion\":1", "\"formatVersion\":2").encodeToByteArray()
        assertThat(reject(zip("manifest.json" to manifest, "data.json" to e.getValue("data.json")))).contains("newer Roz Budget")
    }

    @Test fun foreignFilesAreRejected() {
        assertThat(reject("account;category;amount\n".encodeToByteArray())).contains("isn't a Roz Budget backup")
        assertThat(reject(zip("readme.txt" to "hi".encodeToByteArray()))).contains("isn't a Roz Budget backup")
        assertThat(reject(zip("manifest.json" to "{\"format\":\"other\"}".encodeToByteArray()))).contains("isn't a Roz Budget backup")
        assertThat(reject(ByteArray(0))).contains("isn't a Roz Budget backup")
    }

    @Test fun missingDataIsRejected() {
        val e = entries(encode())
        assertThat(reject(zip("manifest.json" to e.getValue("manifest.json")))).contains("incomplete")
    }

    @Test fun unknownExtraEntriesAndFieldsAreIgnored() {
        val e = entries(encode())
        val manifest = e.getValue("manifest.json").decodeToString().replace("{", "{\"futureField\":42,").encodeToByteArray()
        val decoded = BackupCodec.decode(zip("manifest.json" to manifest, "data.json" to e.getValue("data.json"), "attachments/x.jpg" to byteArrayOf(1)))
        assertThat(decoded.data.transactions).hasSize(3)
    }

    @Test fun referentialProblemsAreRejected() {
        val d = Samples.data
        fun bad(data: BackupData) = assertThrows(BackupException::class.java) { BackupCodec.validate(data) }.message!!
        assertThat(bad(d.copy(transactions = d.transactions + d.transactions[0].copy(id = "t9", categoryId = "nope")))).contains("unknown category")
        assertThat(bad(d.copy(transactions = d.transactions + d.transactions[0]))).contains("duplicate record")
        assertThat(bad(d.copy(transactions = listOf(d.transactions[0].copy(amountMinor = 0))))).contains("amount")
        assertThat(bad(d.copy(transactions = listOf(d.transactions[0].copy(type = "TRANSFER"))))).contains("type")
        assertThat(bad(d.copy(transactions = listOf(d.transactions[0].copy(importBatchId = "zzz"))))).contains("import")
        assertThat(bad(d.copy(categories = d.categories + Samples.category("deep", parent = "c-lunch")))).contains("too deep")
        assertThat(bad(d.copy(categories = d.categories + Samples.category("orphan", parent = "missing")))).contains("parent")
        assertThat(bad(d.copy(categories = d.categories.map { if (it.id == "c-old") it.copy(mergedIntoId = "c-old") else it }))).contains("merge")
    }

    @Test fun settingsRoundTripAndTolerateUnknownValues() {
        val base = app.rozbudget.core.model.UserSettings()
        val record =
            SettingsRecord(themeMode = "DARK", currencySymbol = "₨", weekendDays = listOf("FRIDAY", "BLURSDAY"), monthStartDay = 99, keypadLayout = "HOLOGRAM")
        val applied = record.applyTo(base)
        assertThat(applied.themeMode).isEqualTo(app.rozbudget.core.model.ThemeMode.DARK)
        assertThat(applied.moneyFormat.symbol).isEqualTo("₨")
        assertThat(applied.periodConfig.weekendDays).containsExactly(java.time.DayOfWeek.FRIDAY)
        assertThat(applied.periodConfig.monthStartDay).isEqualTo(base.periodConfig.monthStartDay)
        assertThat(applied.keypadLayout).isEqualTo(base.keypadLayout)
        assertThat(applied.onboardingCompleted).isEqualTo(base.onboardingCompleted)
        assertThat(base.toRecord().applyTo(base)).isEqualTo(base)
    }
}

/** Small synthetic ledger: a group, a child, a merged (archived) category, one import batch. */
object Samples {
    fun category(id: String, parent: String? = null, name: String = id) = CategoryRecord(
        id = id, parentId = parent, name = name, iconKey = "category", colorKey = "cat_slate", sortOrder = 0,
        origin = "USER", createdAt = 1_000, updatedAt = 1_000,
    )

    val data = BackupData(
        categories = listOf(
            category("c-food", name = "Food & Drinks"),
            category("c-lunch", "c-food", "Office lunch"),
            category("c-old", "c-food", "Old lunch").copy(archivedAt = 5_000, mergedIntoId = "c-lunch", updatedAt = 5_000),
            category("c-fuel", name = "Fuel"),
        ),
        transactions = listOf(
            TransactionRecord(
                "t1", "EXPENSE", 45_000, "PKR", "c-lunch", 1_766_000_000_000, 300, 20_440, "biryani", "APP", null, null, 10, 10,
            ),
            TransactionRecord(
                "t2", "EXPENSE", 500_000, "PKR", "c-fuel", 1_766_100_000_000, 300, 20_441, null, "IMPORT", "b1",
                "{\"payee\":\"Shell\"}", 20, 20,
            ),
            TransactionRecord(
                "t3", "EXPENSE", 1_000, "PKR", "c-old", 1_766_200_000_000, 300, 20_442, null, "APP", null, null, 30, 40, deletedAt = 40,
            ),
        ),
        importBatches = listOf(
            ImportBatchRecord("b1", "CSV", "expenses.csv", "abc", 15, 16, 1, 1, 0, 0, 0, "DONE", null),
        ),
        settings = SettingsRecord(themeMode = "DARK", currencySymbol = "Rs", weekendDays = listOf("SATURDAY", "SUNDAY")),
    )
}
