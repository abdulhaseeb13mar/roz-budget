package app.rozbudget.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import app.rozbudget.core.database.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category WHERE deleted_at IS NULL ORDER BY sort_order, name COLLATE NOCASE")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE deleted_at IS NULL ORDER BY sort_order, name COLLATE NOCASE")
    suspend fun getActive(): List<CategoryEntity>

    /** Everything, tombstones included (backup and merge). */
    @Query("SELECT * FROM category")
    suspend fun getAllIncludingDeleted(): List<CategoryEntity>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun get(id: String): CategoryEntity?

    @Query("SELECT * FROM category WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM category WHERE deleted_at IS NULL")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM category")
    suspend fun countAll(): Int

    @Query("DELETE FROM category")
    suspend fun deleteAll()

    @Insert
    suspend fun insert(category: CategoryEntity)

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Update
    suspend fun updateAll(categories: List<CategoryEntity>)

    /** Hard delete; only used to undo an import for categories nothing references. */
    @Query("DELETE FROM category WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>): Int
}
