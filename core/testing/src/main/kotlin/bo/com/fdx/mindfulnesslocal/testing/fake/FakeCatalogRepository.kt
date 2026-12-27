package bo.com.fdx.mindfulnesslocal.testing.fake

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeCatalogRepository(
    initialItems: List<CatalogItem> = emptyList(),
) : CatalogRepository {
    val calls = mutableListOf<String>()
    private val operationErrors = mutableMapOf<String, DataError>()
    private val items = initialItems.associateBy { it.id }.toMutableMap()
    private val itemsFlow = MutableStateFlow(items.values.sortedBy { it.sortOrder })

    fun failWith(operation: String, error: DataError) {
        operationErrors[operation] = error
    }

    fun clearErrors() {
        operationErrors.clear()
    }

    override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> {
        calls += "observeCatalogItems:$category"
        return itemsFlow.map { catalogItems -> catalogItems.filter { it.category == category } }
    }

    override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> {
        calls += "observeActiveCatalogItems"
        return itemsFlow.map { catalogItems -> catalogItems.filter { it.isActive } }
    }

    override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> {
        calls += "listByCategory:$category"
        return failureOr("listByCategory")
            ?: DataResult.Success(items.values.filter { it.category == category }.sortedWith(ItemOrdering))
    }

    override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> {
        calls += "getById:${id.value}"
        return failureOr("getById") ?: items[id]?.let { DataResult.Success(it) }
            ?: notFound("getById", "CatalogItem", id.value)
    }

    override suspend fun findByCanonicalKey(
        category: CatalogCategory,
        canonicalKey: String,
    ): DataResult<CatalogItem> {
        calls += "findByCanonicalKey:$category:$canonicalKey"
        return failureOr("findByCanonicalKey")
            ?: items.values.firstOrNull { it.category == category && it.canonicalKey == canonicalKey }?.let {
                DataResult.Success(it)
            }
            ?: notFound("findByCanonicalKey", "CatalogItem", "$category:$canonicalKey")
    }

    override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> {
        calls += "insert:${item.id.value}"
        failureOr("insert")?.let { return it }
        if (items.values.any { it.category == item.category && it.canonicalKey == item.canonicalKey }) {
            return DataResult.Failure(DataError.ConstraintViolation("insert", "CatalogItem", item.id.value))
        }
        items[item.id] = item
        emit()
        return DataResult.Success(item)
    }

    override suspend fun update(item: CatalogItem): DataResult<CatalogItem> {
        calls += "update:${item.id.value}"
        failureOr("update")?.let { return it }
        if (!items.containsKey(item.id)) return notFound("update", "CatalogItem", item.id.value)
        items[item.id] = item
        emit()
        return DataResult.Success(item)
    }

    override suspend fun setActive(id: CatalogItemId, isActive: Boolean, updatedAt: Instant): DataResult<Unit> {
        calls += "setActive:${id.value}:$isActive"
        failureOr("setActive")?.let { return it }
        val item = items[id] ?: return notFound("setActive", "CatalogItem", id.value)
        items[id] = item.copy(isActive = isActive, updatedAt = updatedAt)
        emit()
        return DataResult.Success(Unit)
    }

    override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> {
        calls += "deactivate:${id.value}"
        failureOr("deactivate")?.let { return it }
        val item = items[id] ?: return notFound("deactivate", "CatalogItem", id.value)
        items[id] = item.copy(isActive = false, updatedAt = updatedAt)
        emit()
        return DataResult.Success(Unit)
    }

    private fun emit() {
        itemsFlow.value = items.values.sortedWith(ItemOrdering)
    }

    private fun failureOr(operation: String): DataResult.Failure? =
        operationErrors[operation]?.let { DataResult.Failure(it) }

    private companion object {
        val ItemOrdering: Comparator<CatalogItem> =
            compareBy<CatalogItem> { it.sortOrder }.thenBy { it.displayName }.thenBy { it.id.value }
    }
}
