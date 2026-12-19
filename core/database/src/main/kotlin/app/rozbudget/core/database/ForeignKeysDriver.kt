package app.rozbudget.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.driver.SupportSQLiteConnection
import androidx.sqlite.execSQL

/**
 * The framework SQLite driver with foreign keys enforced on every pooled connection.
 * (Room does not turn `PRAGMA foreign_keys` on by itself, and a plain PRAGMA would only reach the
 * primary connection of the framework's pool.)
 */
class ForeignKeysDriver(private val delegate: SQLiteDriver = AndroidSQLiteDriver()) : SQLiteDriver {
    override val hasConnectionPool: Boolean get() = delegate.hasConnectionPool

    override fun open(fileName: String): SQLiteConnection {
        val connection = delegate.open(fileName)
        if (connection is SupportSQLiteConnection) {
            connection.db.setForeignKeyConstraintsEnabled(true)
        } else {
            connection.execSQL("PRAGMA foreign_keys = ON")
        }
        return connection
    }
}
