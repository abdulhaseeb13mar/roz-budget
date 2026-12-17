package app.spendly.core.database

import android.content.Context
import androidx.room3.Room
import kotlinx.coroutines.Dispatchers

object DatabaseFactory {
    fun create(context: Context, name: String = SpendlyDatabase.FILE_NAME): SpendlyDatabase =
        Room.databaseBuilder(context, SpendlyDatabase::class.java, name)
            .configure()
            .build()

    fun inMemory(context: Context): SpendlyDatabase =
        Room.inMemoryDatabaseBuilder(context, SpendlyDatabase::class.java)
            .configure()
            .build()

    private fun androidx.room3.RoomDatabase.Builder<SpendlyDatabase>.configure() = this
        .setDriver(ForeignKeysDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addCallback(SpendlyDatabase.ExtrasCallback)
        .addMigrations(*Migrations.ALL)
}
