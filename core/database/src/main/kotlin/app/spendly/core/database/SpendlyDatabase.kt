package app.spendly.core.database

import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteConnection
import app.spendly.core.database.dao.CategoryDao
import app.spendly.core.database.dao.ImportBatchDao
import app.spendly.core.database.dao.SummaryDao
import app.spendly.core.database.dao.TransactionDao
import app.spendly.core.database.entity.CategoryEntity
import app.spendly.core.database.entity.DailySummaryEntity
import app.spendly.core.database.entity.ImportBatchEntity
import app.spendly.core.database.entity.TransactionEntity

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        DailySummaryEntity::class,
        ImportBatchEntity::class,
    ],
    version = SpendlyDatabase.VERSION,
    exportSchema = true,
)
abstract class SpendlyDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun summaryDao(): SummaryDao
    abstract fun importBatchDao(): ImportBatchDao

    companion object {
        const val VERSION = 1
        const val FILE_NAME = "spendly.db"
    }

    /** Installs triggers and views on create, and re-checks them on every open (cheap, idempotent). */
    object ExtrasCallback : Callback() {
        override suspend fun onCreate(connection: SQLiteConnection) = SchemaExtras.install(connection.asRunner())
        override suspend fun onOpen(connection: SQLiteConnection) = SchemaExtras.install(connection.asRunner())
    }
}

/** Forces triggers and views to be recreated, then rebuilds the rollup (Settings › Data health). */
suspend fun SpendlyDatabase.repairExtras(): Int {
    useWriterConnection { connection ->
        connection.immediateTransaction {
            val runner = asRunner()
            runner.exec("DELETE FROM schema_extras_meta")
            SchemaExtras.install(runner)
        }
    }
    return summaryDao().rebuild()
}
