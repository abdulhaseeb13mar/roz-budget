package app.rozbudget.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import app.rozbudget.core.database.entity.ImportBatchEntity

@Dao
interface ImportBatchDao {
    @Insert
    suspend fun insert(batch: ImportBatchEntity)

    @Update
    suspend fun update(batch: ImportBatchEntity)

    @Query("SELECT * FROM import_batch WHERE id = :id")
    suspend fun get(id: String): ImportBatchEntity?

    @Query("SELECT * FROM import_batch ORDER BY started_at DESC")
    suspend fun all(): List<ImportBatchEntity>

    @Insert
    suspend fun insertAll(batches: List<ImportBatchEntity>)

    @Query("DELETE FROM import_batch")
    suspend fun deleteAll()
}
