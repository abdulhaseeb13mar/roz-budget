package app.rozbudget.core.database

import androidx.room3.immediateTransaction
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection

/** Runs a raw query and returns each row as strings (test helper). */
suspend fun RozBudgetDatabase.query(sql: String): List<List<String?>> = useReaderConnection { connection ->
    connection.usePrepared(sql) { stmt ->
        buildList {
            while (stmt.step()) add((0 until stmt.getColumnCount()).map { if (stmt.isNull(it)) null else stmt.getText(it) })
        }
    }
}

/** Hard delete, bypassing the DAO (production code never hard-deletes records). */
suspend fun RozBudgetDatabase.hardDelete(id: String) = useWriterConnection { connection ->
    connection.immediateTransaction {
        usePrepared("DELETE FROM transactions WHERE id = ?") {
            it.bindText(1, id)
            it.step()
        }
    }
}

suspend fun RozBudgetDatabase.exec(sql: String) = useWriterConnection { connection ->
    connection.immediateTransaction { usePrepared(sql) { it.step() } }
}
