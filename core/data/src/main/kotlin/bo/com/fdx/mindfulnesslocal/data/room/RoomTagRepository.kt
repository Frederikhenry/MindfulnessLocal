package bo.com.fdx.mindfulnesslocal.data.room

import bo.com.fdx.mindfulnesslocal.data.result.RepositoryNotFoundException
import bo.com.fdx.mindfulnesslocal.data.result.dataResult
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.dao.TagDao
import bo.com.fdx.mindfulnesslocal.database.mapper.toDomain
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomTagRepository(
    private val tagDao: TagDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: AnclaDatabase? = null,
    private val syncRecorder: SyncMutationRecorder? = null,
) : TagRepository {
    override fun observeTags(): Flow<List<Tag>> =
        tagDao.observeAll()
            .map { tags -> tags.map { it.toDomain() } }
            .mapDataFlowErrors("observeTags", "Tag")

    override suspend fun getById(id: TagId): DataResult<Tag> =
        dataResult("getById", "Tag", id.value) {
            withContext(ioDispatcher) {
                tagDao.getById(id.value)?.toDomain()
                    ?: throw RepositoryNotFoundException(id.value)
            }
        }

    override suspend fun findByNormalizedName(normalizedName: String): DataResult<Tag> =
        dataResult("findByNormalizedName", "Tag", normalizedName) {
            withContext(ioDispatcher) {
                tagDao.findByNormalizedName(normalizedName)?.toDomain()
                    ?: throw RepositoryNotFoundException(normalizedName)
            }
        }

    override suspend fun insert(tag: Tag): DataResult<Tag> =
        dataResult("insert", "Tag", tag.id.value) {
            val result = withContext(ioDispatcher) {
                val writeBlock = {
                    tagDao.insert(tag.toEntity())
                    syncRecorder?.recordUpsertInTransaction(
                        SyncTableNames.TAGS,
                        tag.id.value,
                        tag.updatedAt,
                    )
                    tag
                }
                if (database != null) {
                    database.runInTransaction(Callable { writeBlock() })
                } else {
                    writeBlock()
                }
            }
            syncRecorder?.notifyCommitted()
            result
        }

    override suspend fun update(tag: Tag): DataResult<Tag> =
        dataResult("update", "Tag", tag.id.value) {
            val result = withContext(ioDispatcher) {
                val writeBlock = {
                    if (tagDao.update(tag.toEntity()) == 0) {
                        throw RepositoryNotFoundException(tag.id.value)
                    }
                    syncRecorder?.recordUpsertInTransaction(
                        SyncTableNames.TAGS,
                        tag.id.value,
                        tag.updatedAt,
                    )
                    requireNotNull(tagDao.getById(tag.id.value)).toDomain()
                }
                if (database != null) {
                    database.runInTransaction(Callable { writeBlock() })
                } else {
                    writeBlock()
                }
            }
            syncRecorder?.notifyCommitted()
            result
        }
}
