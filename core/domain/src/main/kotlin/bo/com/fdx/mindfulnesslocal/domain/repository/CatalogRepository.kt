package bo.com.fdx.mindfulnesslocal.domain.repository

import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface CatalogRepository {
    fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>>
    fun observeActiveCatalogItems(): Flow<List<CatalogItem>>

    suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>>
    suspend fun getById(id: CatalogItemId): DataResult<CatalogItem>
    suspend fun findByCanonicalKey(
        category: CatalogCategory,
        canonicalKey: String,
    ): DataResult<CatalogItem>

    suspend fun insert(item: CatalogItem): DataResult<CatalogItem>
    suspend fun update(item: CatalogItem): DataResult<CatalogItem>
    suspend fun setActive(id: CatalogItemId, isActive: Boolean, updatedAt: Instant): DataResult<Unit>
    suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit>
}
