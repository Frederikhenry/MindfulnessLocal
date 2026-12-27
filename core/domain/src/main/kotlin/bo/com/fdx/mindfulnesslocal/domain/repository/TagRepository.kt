package bo.com.fdx.mindfulnesslocal.domain.repository

import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import kotlinx.coroutines.flow.Flow

interface TagRepository {
    fun observeTags(): Flow<List<Tag>>

    suspend fun getById(id: TagId): DataResult<Tag>
    suspend fun findByNormalizedName(normalizedName: String): DataResult<Tag>
    suspend fun insert(tag: Tag): DataResult<Tag>
    suspend fun update(tag: Tag): DataResult<Tag>
}
