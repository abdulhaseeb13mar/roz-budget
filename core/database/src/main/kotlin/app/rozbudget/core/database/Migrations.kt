package app.rozbudget.core.database

import androidx.room3.migration.Migration

/**
 * Every schema change adds a Migration here plus a test in MigrationTest. Each migration must end
 * with SchemaExtras.install(connection) so triggers and views match the new schema.
 * Destructive fallback is never enabled.
 */
object Migrations {
    val ALL: Array<Migration> = emptyArray()
}
