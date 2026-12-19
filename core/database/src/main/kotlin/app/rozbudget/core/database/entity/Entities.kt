package app.rozbudget.core.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Schema v1. Column meanings are documented in docs/DATA_MODEL.md.
 * Enum-like columns are stored as their names (TEXT) so SQL, triggers and the future AI layer can
 * read them without Kotlin.
 */
@Entity(
    tableName = "category",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parent_id"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["merged_into_id"]),
    ],
    indices = [Index("parent_id"), Index("merged_into_id")],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    val name: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "color_key") val colorKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
    @ColumnInfo(name = "merged_into_id") val mergedIntoId: String?,
    val origin: String,
    @ColumnInfo(name = "origin_ref") val originRef: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"]),
        ForeignKey(entity = ImportBatchEntity::class, parentColumns = ["id"], childColumns = ["import_batch_id"]),
    ],
    indices = [
        Index("local_date"),
        Index("category_id", "local_date"),
        Index("updated_at"),
        Index("import_batch_id"),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    val currency: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "utc_offset_min") val utcOffsetMin: Int,
    @ColumnInfo(name = "local_date") val localDate: Long,
    val note: String?,
    val source: String,
    @ColumnInfo(name = "import_batch_id") val importBatchId: String?,
    @ColumnInfo(name = "origin_ref") val originRef: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
)

/** Rollup of active transactions per local date × category × type × currency (trigger-maintained). */
@Entity(
    tableName = "daily_summary",
    primaryKeys = ["local_date", "category_id", "type", "currency"],
    indices = [Index("category_id")],
)
data class DailySummaryEntity(
    @ColumnInfo(name = "local_date") val localDate: Long,
    @ColumnInfo(name = "category_id") val categoryId: String,
    val type: String,
    val currency: String,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    @ColumnInfo(name = "tx_count") val txCount: Int,
)

@Entity(tableName = "import_batch")
data class ImportBatchEntity(
    @PrimaryKey val id: String,
    val source: String,
    @ColumnInfo(name = "file_name") val fileName: String?,
    @ColumnInfo(name = "file_sha256") val fileSha256: String?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long?,
    @ColumnInfo(name = "rows_read") val rowsRead: Int,
    val inserted: Int,
    val updated: Int,
    val skipped: Int,
    val failed: Int,
    val status: String,
    @ColumnInfo(name = "report_json") val reportJson: String?,
)

/** Projection used by the suggestion engine. */
data class UsageRow(
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    @ColumnInfo(name = "utc_offset_min") val utcOffsetMin: Int,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
)

data class DailyTotalRow(
    @ColumnInfo(name = "local_date") val localDate: Long,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    @ColumnInfo(name = "tx_count") val txCount: Int,
)

data class DateTotalRow(
    @ColumnInfo(name = "local_date") val localDate: Long,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    @ColumnInfo(name = "tx_count") val txCount: Int,
)

data class CategoryTotalRow(
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    @ColumnInfo(name = "tx_count") val txCount: Int,
)

data class DateBoundsRow(@ColumnInfo(name = "first_date") val firstDate: Long?, @ColumnInfo(name = "last_date") val lastDate: Long?)
