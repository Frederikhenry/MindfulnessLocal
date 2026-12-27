package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogItemDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: CatalogItemEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAll(entities: List<CatalogItemEntity>)

    @Query("SELECT * FROM catalog_items ORDER BY category ASC, canonicalKey ASC, id ASC")
    fun listAll(): List<CatalogItemEntity>

    @Query("DELETE FROM catalog_items")
    fun deleteAll(): Int

    @Update
    fun update(entity: CatalogItemEntity): Int

    @Query("SELECT * FROM catalog_items WHERE id = :id")
    fun getById(id: String): CatalogItemEntity?

    @Query("SELECT * FROM catalog_items WHERE id = :id")
    fun observeById(id: String): Flow<CatalogItemEntity?>

    @Query("SELECT * FROM catalog_items WHERE category = :category ORDER BY sortOrder ASC, displayName ASC")
    fun listByCategory(category: String): List<CatalogItemEntity>

    @Query("SELECT * FROM catalog_items WHERE category = :category ORDER BY sortOrder ASC, displayName ASC")
    fun observeByCategory(category: String): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items WHERE isActive = 1 ORDER BY category ASC, sortOrder ASC, displayName ASC")
    fun listActive(): List<CatalogItemEntity>

    @Query("SELECT * FROM catalog_items WHERE isActive = 1 ORDER BY category ASC, sortOrder ASC, displayName ASC")
    fun observeActive(): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items WHERE category = :category AND canonicalKey = :canonicalKey")
    fun findByCanonicalKey(category: String, canonicalKey: String): CatalogItemEntity?

    @Query("UPDATE catalog_items SET isActive = 0, updatedAt = :updatedAt WHERE id = :id")
    fun deactivate(id: String, updatedAt: String): Int

    @Query("UPDATE catalog_items SET isActive = :isActive, updatedAt = :updatedAt WHERE id = :id")
    fun setActive(id: String, isActive: Boolean, updatedAt: String): Int

    @Query("SELECT COUNT(*) FROM catalog_items WHERE isSystem = 0 OR canonicalKey LIKE 'user.%'")
    fun countUserCreated(): Int

    @Query("DELETE FROM catalog_items WHERE id = :id")
    fun deleteById(id: String): Int
}
