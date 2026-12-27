package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: TagEntity)

    @Query("SELECT * FROM tags WHERE normalizedName = :normalizedName")
    fun findByNormalizedName(normalizedName: String): TagEntity?

    @Query("SELECT * FROM tags WHERE id = :id")
    fun getById(id: String): TagEntity?

    @Query("SELECT * FROM tags ORDER BY normalizedName ASC")
    fun list(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAll(entities: List<TagEntity>)

    @Query("DELETE FROM tags")
    fun deleteAll(): Int

    @Query("SELECT * FROM tags ORDER BY normalizedName ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Update
    fun update(entity: TagEntity): Int

    @Query("SELECT COUNT(*) FROM tags")
    fun countAll(): Int

    @Query("DELETE FROM tags WHERE id = :id")
    fun deleteById(id: String): Int
}
