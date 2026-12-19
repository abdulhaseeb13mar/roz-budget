package app.rozbudget.core.database

import androidx.room3.PooledConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL

/** Minimal SQL access shared by Room callbacks, migrations and runtime maintenance. */
interface SqlRunner {
    suspend fun exec(sql: String)

    /** First column of the first row as Int; 0 when there is no row or it is NULL. */
    suspend fun queryInt(sql: String): Int
}

private fun SQLiteStatement.firstInt(): Int = if (step() && !isNull(0)) getLong(0).toInt() else 0

fun SQLiteConnection.asRunner(): SqlRunner = object : SqlRunner {
    override suspend fun exec(sql: String) = execSQL(sql)
    override suspend fun queryInt(sql: String): Int = prepare(sql).use { it.firstInt() }
}

fun PooledConnection.asRunner(): SqlRunner = object : SqlRunner {
    override suspend fun exec(sql: String) {
        usePrepared(sql) { it.step() }
    }
    override suspend fun queryInt(sql: String): Int = usePrepared(sql) { it.firstInt() }
}
