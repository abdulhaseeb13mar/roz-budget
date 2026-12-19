package app.rozbudget.bench

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.rozbudget.core.backup.BackupCodec
import app.rozbudget.core.backup.BackupData
import app.rozbudget.core.backup.CategoryRecord
import app.rozbudget.core.backup.SettingsRecord
import app.rozbudget.core.backup.TransactionRecord
import app.rozbudget.core.domain.backup.BackupService
import app.rozbudget.core.domain.category.StarterCategories
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlin.random.Random

/**
 * Benchmark builds only: loads five years of made-up expenses through the normal import (so the
 * summaries come from the database triggers, as on a phone), then closes. Running it again adds
 * only days that weren't there. `am start -W -n app.rozbudget.bench/app.rozbudget.bench.BenchSeedActivity`
 */
@AndroidEntryPoint
class BenchSeedActivity : ComponentActivity() {
    @Inject lateinit var backups: BackupService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val file = File(cacheDir, "bench-seed.rozbudget")
            withContext(Dispatchers.Default) {
                file.writeBytes(BackupCodec.encode(BenchData.fiveYears(LocalDate.now()), 1, "bench", Instant.now()))
            }
            val preview = backups.inspectFile(Uri.fromFile(file).toString())
            val outcome = backups.importFile(preview)
            Log.i(TAG, "seeded: ${preview.mode}, ${outcome.inserted} inserted, verified ${outcome.fullyVerified}")
            file.delete()
            finish()
        }
    }

    private companion object {
        const val TAG = "BenchSeed"
    }
}

/** Five years of made-up spending on the starter categories, about four expenses a day. Deterministic. */
internal object BenchData {
    private val offset = ZoneOffset.ofHours(5)

    /** Category name → (amount range in rupees, chance per day). */
    private val habits = mapOf(
        "Restaurants" to Triple(600, 4_000, 0.6),
        "Office lunch" to Triple(350, 900, 0.9),
        "Supermarkets" to Triple(1_500, 12_000, 0.45),
        "Fuel" to Triple(2_000, 7_000, 0.35),
        "Online" to Triple(800, 15_000, 0.15),
        "Pharmacy" to Triple(300, 3_500, 0.1),
        "Clothes & shoes" to Triple(2_500, 18_000, 0.05),
        "Gifts, joy" to Triple(1_000, 9_000, 0.05),
    )
    private val notes = listOf("lunch", "with friends", "weekly shop", "full tank", "birthday", null, null, null, null)

    fun fiveYears(end: LocalDate): BackupData {
        val starters = StarterCategories.all()
        val categories = starters.map {
            CategoryRecord(it.id, it.parentId, it.name, it.iconKey, it.colorKey, it.sortOrder, origin = "USER", createdAt = 0, updatedAt = 0)
        }
        val byName = starters.associateBy { it.name }
        val rent = byName.getValue("Rent")
        val internet = byName.getValue("Internet")
        val txs = ArrayList<TransactionRecord>()
        var day = end.minusYears(5).withDayOfYear(1)
        while (!day.isAfter(end)) {
            // One random stream per day: re-running on a later day adds new days and repeats old ones exactly.
            val rnd = Random(day.toEpochDay())
            var n = 0
            fun add(categoryId: String, rupees: Int, time: LocalTime, note: String?) {
                val at = day.atTime(time).toInstant(offset).toEpochMilli()
                txs += TransactionRecord(
                    id = "bench-$day-${n++}",
                    type = "EXPENSE",
                    amountMinor = rupees * 100L,
                    currency = "PKR",
                    categoryId = categoryId,
                    occurredAt = at,
                    utcOffsetMin = 300,
                    localDate = day.toEpochDay(),
                    note = note,
                    source = "APP",
                    createdAt = at,
                    updatedAt = at,
                )
            }
            if (day.dayOfMonth == 1) add(rent.id, 45_000, LocalTime.of(10, 0), "Rent")
            if (day.dayOfMonth == 7) add(internet.id, 3_500, LocalTime.of(9, 0), "Fibre")
            val weekend = day.dayOfWeek.value >= 6
            for ((name, habit) in habits) {
                val chance = when {
                    name == "Office lunch" && weekend -> 0.0
                    name == "Restaurants" && weekend -> habit.third * 1.5
                    else -> habit.third
                }
                if (rnd.nextDouble() >= chance) continue
                val rupees = rnd.nextInt(habit.first, habit.second + 1) / 10 * 10
                add(byName.getValue(name).id, rupees, LocalTime.of(rnd.nextInt(8, 23), rnd.nextInt(0, 60)), notes[rnd.nextInt(notes.size)])
            }
            day = day.plusDays(1)
        }
        return BackupData(categories, txs, settings = SettingsRecord(currencySymbol = "Rs", weekendDays = listOf("SATURDAY", "SUNDAY")))
    }
}
