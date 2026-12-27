package bo.com.fdx.mindfulnesslocal.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionTagDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun link(entity: SessionTagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun linkIgnore(entity: SessionTagEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun linkAll(entities: List<SessionTagEntity>)

    @Query("SELECT * FROM session_tags WHERE tagId = :tagId")
    fun listByTagId(tagId: String): List<SessionTagEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM session_tags WHERE sessionId = :sessionId AND tagId = :tagId)")
    fun exists(sessionId: String, tagId: String): Boolean

    @Query("SELECT * FROM session_tags ORDER BY sessionId ASC, tagId ASC")
    fun listAll(): List<SessionTagEntity>

    @Query("DELETE FROM session_tags")
    fun deleteAll(): Int

    @Query("DELETE FROM session_tags WHERE sessionId = :sessionId AND tagId = :tagId")
    fun unlink(sessionId: String, tagId: String): Int

    @Query(
        """
        SELECT tags.* FROM tags
        INNER JOIN session_tags ON tags.id = session_tags.tagId
        WHERE session_tags.sessionId = :sessionId
        ORDER BY tags.normalizedName ASC
        """,
    )
    fun listTagsForSession(sessionId: String): List<TagEntity>

    @Query(
        """
        SELECT tags.* FROM tags
        INNER JOIN session_tags ON tags.id = session_tags.tagId
        WHERE session_tags.sessionId = :sessionId
        ORDER BY tags.normalizedName ASC
        """,
    )
    fun observeTagsForSession(sessionId: String): Flow<List<TagEntity>>

    @Query(
        """
        SELECT meditation_sessions.* FROM meditation_sessions
        INNER JOIN session_tags ON meditation_sessions.id = session_tags.sessionId
        WHERE session_tags.tagId = :tagId
        ORDER BY meditation_sessions.localDate DESC,
            meditation_sessions.startedAt IS NULL ASC,
            meditation_sessions.startedAt DESC,
            meditation_sessions.createdAt DESC
        """,
    )
    fun listSessionsForTag(tagId: String): List<MeditationSessionEntity>

    @Query("SELECT COUNT(*) FROM session_tags")
    fun countAll(): Int
}
