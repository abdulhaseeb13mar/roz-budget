package app.rozbudget.core.backup

import app.rozbudget.core.domain.category.StarterCategories
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * Writes `build/synthetic/demo.rozbudget`: two years of made-up expenses on the starter categories,
 * for end-to-end checks on the emulator (Explore, widgets). Deterministic; contains no real data.
 */
class SyntheticBackupTest {
    private val offset = ZoneOffset.ofHours(5)
    private val end = LocalDate.of(2026, 12, 18)

    /** Category name → (typical amount range in rupees, chance per day). */
    private val habits = mapOf(
        "Restaurants" to Triple(600, 4_000, 0.35),
        "Office lunch" to Triple(350, 900, 0.55),
        "Supermarkets" to Triple(1_500, 12_000, 0.25),
        "Fuel" to Triple(2_000, 7_000, 0.2),
        "Online" to Triple(800, 15_000, 0.08),
        "Pharmacy" to Triple(300, 3_500, 0.06),
        "Clothes & shoes" to Triple(2_500, 18_000, 0.03),
        "Gifts, joy" to Triple(1_000, 9_000, 0.03),
    )
    private val notes = listOf("Biryani", "with friends", "weekly shop", "full tank", "birthday", null, null, null, null)

    fun build(): BackupData {
        val starters = StarterCategories.all()
        val categories = starters.map {
            CategoryRecord(it.id, it.parentId, it.name, it.iconKey, it.colorKey, it.sortOrder, origin = "USER", createdAt = 0, updatedAt = 0)
        }
        val byName = starters.associateBy { it.name }
        val rnd = Random(42)
        val txs = ArrayList<TransactionRecord>()
        var day = end.minusYears(2).withDayOfYear(1)
        var n = 0
        while (!day.isAfter(end)) {
            for ((name, habit) in habits) {
                val cat = byName[name] ?: continue
                val weekend = day.dayOfWeek.value >= 6
                val chance = if (name == "Office lunch" && weekend) {
                    0.0
                } else if (name == "Restaurants" && weekend) {
                    habit.third * 1.8
                } else {
                    habit.third
                }
                if (rnd.nextDouble() >= chance) continue
                val rupees = rnd.nextInt(habit.first, habit.second + 1) / 10 * 10
                val time = LocalTime.of(rnd.nextInt(8, 23), rnd.nextInt(0, 60))
                val at = day.atTime(time).toInstant(offset).toEpochMilli()
                val deleted = n % 97 == 0 && day.isAfter(end.minusDays(20))
                txs += TransactionRecord(
                    id = "demo-%06d".format(n++),
                    type = "EXPENSE",
                    amountMinor = rupees * 100L,
                    currency = "PKR",
                    categoryId = cat.id,
                    occurredAt = at,
                    utcOffsetMin = 300,
                    localDate = day.toEpochDay(),
                    note = notes[rnd.nextInt(notes.size)],
                    source = if (rnd.nextInt(5) == 0) "QUICK_ADD" else "APP",
                    createdAt = at,
                    updatedAt = if (deleted) at + 60_000 else at,
                    deletedAt = if (deleted) at + 60_000 else null,
                )
            }
            day = day.plusDays(1)
        }
        return BackupData(categories, txs, settings = SettingsRecord(currencySymbol = "Rs", weekendDays = listOf("SATURDAY", "SUNDAY")))
    }

    @Test fun writesAValidDemoBackup() {
        val data = build()
        BackupCodec.validate(data)
        val bytes = BackupCodec.encode(data, 1, "0.0.0-demo", Instant.parse("2026-12-18T10:00:00Z"))
        assertThat(BackupCodec.decode(bytes).data.transactions).hasSize(data.transactions.size)
        assertThat(data.transactions.size).isGreaterThan(1_500)
        File("build/synthetic").apply { mkdirs() }.resolve("demo.rozbudget").writeBytes(bytes)
    }
}
