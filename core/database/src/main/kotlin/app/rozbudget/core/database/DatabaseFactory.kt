package app.rozbudget.core.database

import android.content.Context
import androidx.room3.Room
import kotlinx.coroutines.Dispatchers

object DatabaseFactory {
    fun create(context: Context, name: String = RozBudgetDatabase.FILE_NAME): RozBudgetDatabase =
        Room.databaseBuilder(context, RozBudgetDatabase::class.java, name)
            .configure()
            .build()

    fun inMemory(context: Context): RozBudgetDatabase = Room.inMemoryDatabaseBuilder(context, RozBudgetDatabase::class.java)
        .configure()
        .build()

    private fun androidx.room3.RoomDatabase.Builder<RozBudgetDatabase>.configure() = this
        .setDriver(ForeignKeysDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addCallback(RozBudgetDatabase.ExtrasCallback)
        .addMigrations(*Migrations.ALL)
}
