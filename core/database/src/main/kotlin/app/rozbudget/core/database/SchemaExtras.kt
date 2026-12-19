package app.rozbudget.core.database

/**
 * Database objects Room does not manage: the triggers that keep `daily_summary` exact, and
 * calendar views for ad-hoc SQL (and later the AI assistant).
 *
 * SQL must run on SQLite 3.18 (API 26): no UPSERT, no window functions, no RETURNING.
 * Bump [VERSION] whenever a trigger or view changes: install() then drops and recreates them all.
 * Everything is idempotent and is (re)installed on create and after every migration.
 */
object SchemaExtras {
    private const val KEY = "local_date = %1\$s.local_date AND category_id = %1\$s.category_id AND type = %1\$s.type AND currency = %1\$s.currency"

    /*
     * Not "INSERT OR IGNORE": an ON CONFLICT clause inside a trigger is overridden by the outer
     * statement's policy, and Room issues "INSERT OR ABORT". NOT EXISTS has no conflict to resolve.
     */
    private fun add(row: String) = """
        INSERT INTO daily_summary (local_date, category_id, type, currency, total_minor, tx_count)
            SELECT $row.local_date, $row.category_id, $row.type, $row.currency, 0, 0
            WHERE NOT EXISTS (SELECT 1 FROM daily_summary WHERE ${KEY.format(row)});
        UPDATE daily_summary SET total_minor = total_minor + $row.amount_minor, tx_count = tx_count + 1
            WHERE ${KEY.format(row)};
    """.trimIndent()

    private fun remove(row: String) = """
        UPDATE daily_summary SET total_minor = total_minor - $row.amount_minor, tx_count = tx_count - 1
            WHERE ${KEY.format(row)};
        DELETE FROM daily_summary WHERE ${KEY.format(row)} AND tx_count <= 0;
    """.trimIndent()

    /** Columns whose change affects the rollup. Other updates (e.g. note) skip the triggers. */
    private const val ROLLUP_CHANGED = """(
        OLD.deleted_at IS NOT NEW.deleted_at OR OLD.amount_minor IS NOT NEW.amount_minor OR
        OLD.category_id IS NOT NEW.category_id OR OLD.local_date IS NOT NEW.local_date OR
        OLD.type IS NOT NEW.type OR OLD.currency IS NOT NEW.currency)"""

    val triggers: List<String> = listOf(
        """
        CREATE TRIGGER IF NOT EXISTS trg_tx_insert AFTER INSERT ON transactions
        WHEN NEW.deleted_at IS NULL
        BEGIN
        ${add("NEW")}
        END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS trg_tx_update_remove_old AFTER UPDATE ON transactions
        WHEN OLD.deleted_at IS NULL AND $ROLLUP_CHANGED
        BEGIN
        ${remove("OLD")}
        END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS trg_tx_update_add_new AFTER UPDATE ON transactions
        WHEN NEW.deleted_at IS NULL AND $ROLLUP_CHANGED
        BEGIN
        ${add("NEW")}
        END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS trg_tx_delete AFTER DELETE ON transactions
        WHEN OLD.deleted_at IS NULL
        BEGIN
        ${remove("OLD")}
        END
        """.trimIndent(),
    )

    /** Date of an epoch-day column as 'YYYY-MM-DD'. */
    private const val DAY = "date(local_date * 86400, 'unixepoch')"

    val views: List<String> = listOf(
        """
        CREATE VIEW IF NOT EXISTS v_daily_expense AS
        SELECT $DAY AS day, local_date, category_id, currency, total_minor, tx_count
        FROM daily_summary WHERE type = 'EXPENSE'
        """.trimIndent(),
        """
        CREATE VIEW IF NOT EXISTS v_monthly_expense AS
        SELECT strftime('%Y-%m', $DAY) AS month, category_id, currency,
               SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
        FROM daily_summary WHERE type = 'EXPENSE'
        GROUP BY month, category_id, currency
        """.trimIndent(),
        """
        CREATE VIEW IF NOT EXISTS v_quarterly_expense AS
        SELECT strftime('%Y', $DAY) || '-Q' || ((CAST(strftime('%m', $DAY) AS INTEGER) + 2) / 3) AS quarter,
               category_id, currency, SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
        FROM daily_summary WHERE type = 'EXPENSE'
        GROUP BY quarter, category_id, currency
        """.trimIndent(),
        """
        CREATE VIEW IF NOT EXISTS v_yearly_expense AS
        SELECT strftime('%Y', $DAY) AS year, category_id, currency,
               SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
        FROM daily_summary WHERE type = 'EXPENSE'
        GROUP BY year, category_id, currency
        """.trimIndent(),
        """
        CREATE VIEW IF NOT EXISTS v_weekday_expense AS
        SELECT CAST(strftime('%w', $DAY) AS INTEGER) AS weekday, category_id, currency,
               SUM(total_minor) AS total_minor, SUM(tx_count) AS tx_count
        FROM daily_summary WHERE type = 'EXPENSE'
        GROUP BY weekday, category_id, currency
        """.trimIndent(),
        """
        CREATE VIEW IF NOT EXISTS v_expense AS
        SELECT t.id, date(t.local_date * 86400, 'unixepoch') AS day, t.occurred_at, t.utc_offset_min, t.amount_minor, t.currency,
               t.category_id, c.name AS category_name, c.parent_id AS group_id, g.name AS group_name,
               t.note, t.source
        FROM transactions t
        JOIN category c ON c.id = t.category_id
        LEFT JOIN category g ON g.id = c.parent_id
        WHERE t.type = 'EXPENSE' AND t.deleted_at IS NULL
        """.trimIndent(),
    )

    const val VERSION = 1

    val triggerNames = listOf("trg_tx_insert", "trg_tx_update_remove_old", "trg_tx_update_add_new", "trg_tx_delete")
    val viewNames = listOf(
        "v_daily_expense",
        "v_monthly_expense",
        "v_quarterly_expense",
        "v_yearly_expense",
        "v_weekday_expense",
        "v_expense",
    )

    /** Names used by earlier versions; dropped on upgrade. */
    private val retiredNames = emptyList<String>()

    /**
     * Makes triggers and views match this build. Costs two SELECTs when already current. If the
     * stored version differs, or an object is missing, everything is dropped and recreated.
     */
    suspend fun install(sql: SqlRunner) {
        sql.exec("CREATE TABLE IF NOT EXISTS schema_extras_meta (version INTEGER NOT NULL)")
        val stored = sql.queryInt("SELECT MAX(version) FROM schema_extras_meta")
        val present = sql.queryInt(
            "SELECT COUNT(*) FROM sqlite_master WHERE name IN (${(triggerNames + viewNames).joinToString { "'$it'" }})",
        )
        if (stored == VERSION && present == triggerNames.size + viewNames.size) return

        (triggerNames + retiredNames).forEach { sql.exec("DROP TRIGGER IF EXISTS $it") }
        (viewNames + retiredNames).forEach { sql.exec("DROP VIEW IF EXISTS $it") }
        (triggers + views).forEach { sql.exec(it) }
        sql.exec("DELETE FROM schema_extras_meta")
        sql.exec("INSERT INTO schema_extras_meta (version) VALUES ($VERSION)")
    }
}
