package bo.com.fdx.mindfulnesslocal.data.room

import bo.com.fdx.mindfulnesslocal.data.result.RepositoryNotFoundException
import bo.com.fdx.mindfulnesslocal.data.result.dataResult
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.dao.CatalogItemDao
import bo.com.fdx.mindfulnesslocal.database.mapper.toDomain
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toPersistentValue
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.time.Instant
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomCatalogRepository(
    private val catalogItemDao: CatalogItemDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: AnclaDatabase? = null,
    private val syncRecorder: SyncMutationRecorder? = null,
) : CatalogRepository {
    override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> =
        catalogItemDao.observeByCategory(category.toPersistentValue())
            .map { items -> items.map { it.toDomain() } }
            .mapDataFlowErrors("observeCatalogItems", "CatalogItem")

    override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> =
        catalogItemDao.observeActive()
            .map { items -> items.map { it.toDomain() } }
            .mapDataFlowErrors("observeActiveCatalogItems", "CatalogItem")

    override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> =
        dataResult("listByCategory", "CatalogItem", category.name) {
            withContext(ioDispatcher) {
                catalogItemDao.listByCategory(category.toPersistentValue()).map { it.toDomain() }
            }
        }

    override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> =
        dataResult("getById", "CatalogItem", id.value) {
            withContext(ioDispatcher) {
                catalogItemDao.getById(id.value)?.toDomain()
                    ?: throw RepositoryNotFoundException(id.value)
            }
        }

    override suspend fun findByCanonicalKey(
        category: CatalogCategory,
        canonicalKey: String,
    ): DataResult<CatalogItem> =
        dataResult("findByCanonicalKey", "CatalogItem", "$category:$canonicalKey") {
            withContext(ioDispatcher) {
                catalogItemDao.findByCanonicalKey(category.toPersistentValue(), canonicalKey)?.toDomain()
                    ?: throw RepositoryNotFoundException("$category:$canonicalKey")
            }
        }

    override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> =
        dataResult("insert", "CatalogItem", item.id.value) {
            val result = withContext(ioDispatcher) {
                val writeBlock = {
                    catalogItemDao.insert(item.toEntity())
                    syncRecorder?.recordUpsertInTransaction(
                        SyncTableNames.CATALOG_ITEMS,
                        item.id.value,
                        item.updatedAt,
                    )
                    item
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

    override suspend fun update(item: CatalogItem): DataResult<CatalogItem> =
        dataResult("update", "CatalogItem", item.id.value) {
            val result = withContext(ioDispatcher) {
                val writeBlock = {
                    if (catalogItemDao.update(item.toEntity()) == 0) {
                        throw RepositoryNotFoundException(item.id.value)
                    }
                    syncRecorder?.recordUpsertInTransaction(
                        SyncTableNames.CATALOG_ITEMS,
                        item.id.value,
                        item.updatedAt,
                    )
                    requireNotNull(catalogItemDao.getById(item.id.value)).toDomain()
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

    override suspend fun setActive(
        id: CatalogItemId,
        isActive: Boolean,
        updatedAt: Instant,
    ): DataResult<Unit> =
        dataResult("setActive", "CatalogItem", id.value) {
            withContext(ioDispatcher) {
                val writeBlock = {
                    if (catalogItemDao.setActive(id.value, isActive, updatedAt.toString()) == 0) {
                        throw RepositoryNotFoundException(id.value)
                    }
                    syncRecorder?.recordUpsertInTransaction(
                        SyncTableNames.CATALOG_ITEMS,
                        id.value,
                        updatedAt,
                    )
                }
                if (database != null) {
                    database.runInTransaction(Runnable { writeBlock() })
                } else {
                    writeBlock()
                }
            }
            syncRecorder?.notifyCommitted()
        }

    override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> =
        setActive(id, isActive = false, updatedAt = updatedAt)
}
