package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TechniqueCatalogUseCasesTest {
    @Test
    fun seedInsertsSevenDefaultTechniquesAndSecondRunDoesNotDuplicate() = runBlocking {
        val repository = RecordingCatalogRepository()
        val useCase = EnsureDefaultTechniquesUseCase(repository, FixedTimeProvider(now))

        val first = assertSuccess(useCase())
        val second = assertSuccess(useCase())
        val items = assertSuccess(repository.listByCategory(CatalogCategory.TECHNIQUE))

        assertEquals(7, first.insertedCount)
        assertEquals(0, first.alreadyPresentCount)
        assertEquals(0, first.skippedNameCollisionCount)
        assertEquals(0, second.insertedCount)
        assertEquals(7, second.alreadyPresentCount)
        assertEquals(0, second.skippedNameCollisionCount)
        assertEquals(7, items.size)
        assertEquals(TechniqueCatalogDefaults.items.map { it.canonicalKey }, items.map { it.canonicalKey })
        assertTrue(items.all { it.canonicalKey.startsWith("system.technique.") })
        assertTrue(items.all { it.isSystem && it.isActive })
        assertFalse(items.any { it.displayName == "Sin especificar" })
        assertEquals(listOf(10, 20, 30, 40, 50, 60, 70), items.map { it.sortOrder })
    }

    @Test
    fun seedPreservesExistingCanonicalItemsAndSkipsNormalizedNameCollisions() = runBlocking {
        val renamedInactiveBreath = defaultTechnique("system.technique.breath_awareness").copy(
            displayName = "Respiración ya personalizada",
            isActive = false,
            sortOrder = 99,
            updatedAt = now.plusSeconds(5),
        )
        val bodyScanNameCollision = catalogItem(
            id = CatalogItemId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"),
            canonicalKey = "user.technique.name-collision",
            displayName = " escaneo   corporal ",
            isSystem = false,
            sortOrder = 3,
        )
        val repository = RecordingCatalogRepository(listOf(renamedInactiveBreath, bodyScanNameCollision))

        val result = assertSuccess(EnsureDefaultTechniquesUseCase(repository, FixedTimeProvider(now))())
        val items = assertSuccess(repository.listByCategory(CatalogCategory.TECHNIQUE))
        val breath = items.first { it.canonicalKey == "system.technique.breath_awareness" }

        assertEquals(5, result.insertedCount)
        assertEquals(1, result.alreadyPresentCount)
        assertEquals(1, result.skippedNameCollisionCount)
        assertEquals("Respiración ya personalizada", breath.displayName)
        assertFalse(breath.isActive)
        assertEquals(99, breath.sortOrder)
        assertEquals(7, items.size)
        assertEquals(1, items.count { TechniqueNameNormalizer.normalizedKey(TechniqueNameNormalizer.clean(it.displayName)) == "escaneo corporal" })
    }

    @Test
    fun createTechniqueNormalizesNamesBuildsCustomCanonicalKeyAndRejectsInvalidOrDuplicateNames() = runBlocking {
        val inactiveExisting = catalogItem(
            id = CatalogItemId("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"),
            displayName = "Técnica duplicada",
            isActive = false,
            sortOrder = 90,
        )
        val repository = RecordingCatalogRepository(TechniqueCatalogDefaults.items.map { defaultTechnique(it.canonicalKey) } + inactiveExisting)
        val useCase = CreateTechniqueUseCase(repository, FixedTimeProvider(now.plusSeconds(10)))
        val id = CatalogItemId("cccccccc-cccc-4ccc-8ccc-cccccccccccc")

        val created = assertSuccess(useCase(id, "  Técnica   sintética D2  "))

        assertEquals(id, created.id)
        assertEquals("user.technique.${id.value}", created.canonicalKey)
        assertEquals("Técnica sintética D2", created.displayName)
        assertFalse(created.isSystem)
        assertTrue(created.isActive)
        assertEquals(100, created.sortOrder)
        assertEquals(now.plusSeconds(10), created.createdAt)
        assertEquals(now.plusSeconds(10), created.updatedAt)
        assertInvalid(useCase(CatalogItemId("dddddddd-dddd-4ddd-8ddd-dddddddddddd"), "   "))
        assertInvalid(useCase(CatalogItemId("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"), "Nombre\ncon salto"))
        assertInvalid(useCase(CatalogItemId("ffffffff-ffff-4fff-8fff-ffffffffffff"), "x".repeat(81)))
        assertDuplicate(useCase(CatalogItemId("99999999-9999-4999-8999-999999999991"), "ESCANEO   CORPORAL"))
        assertDuplicate(useCase(CatalogItemId("99999999-9999-4999-8999-999999999992"), " técnica duplicada "))
    }

    @Test
    fun renameAndActivationPreserveIdentityAndAreIdempotent() = runBlocking {
        val system = defaultTechnique("system.technique.breath_awareness")
        val custom = catalogItem(
            id = CatalogItemId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaab"),
            canonicalKey = "user.technique.aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaab",
            displayName = "Técnica personalizada",
            isSystem = false,
            sortOrder = 80,
        )
        val repository = RecordingCatalogRepository(listOf(system, custom))
        val rename = RenameTechniqueUseCase(repository, FixedTimeProvider(now.plusSeconds(20)))
        val setActive = SetTechniqueActiveUseCase(repository, FixedTimeProvider(now.plusSeconds(30)))

        val renamedSystem = assertSuccess(rename(system.id, "Técnica renombrada D2"))
        val renamedCustom = assertSuccess(rename(custom.id, "Técnica personalizada nueva"))

        assertEquals(system.id, renamedSystem.id)
        assertEquals(system.canonicalKey, renamedSystem.canonicalKey)
        assertEquals(CatalogCategory.TECHNIQUE, renamedSystem.category)
        assertTrue(renamedSystem.isActive)
        assertEquals(system.createdAt, renamedSystem.createdAt)
        assertEquals(now.plusSeconds(20), renamedSystem.updatedAt)
        assertEquals(custom.id, renamedCustom.id)
        assertEquals(custom.canonicalKey, renamedCustom.canonicalKey)
        assertDuplicate(rename(custom.id, " técnica renombrada   d2 "))

        val sameName = assertSuccess(rename(custom.id, "Técnica personalizada nueva"))
        assertEquals(now.plusSeconds(20), sameName.updatedAt)

        val deactivated = assertSuccess(setActive(system.id, false))
        assertFalse(deactivated.isActive)
        assertEquals(system.id, deactivated.id)
        assertEquals(system.canonicalKey, deactivated.canonicalKey)
        assertEquals(now.plusSeconds(30), deactivated.updatedAt)

        val deactivatedAgain = assertSuccess(setActive(system.id, false))
        assertFalse(deactivatedAgain.isActive)
        assertEquals(now.plusSeconds(30), deactivatedAgain.updatedAt)

        val activated = assertSuccess(setActive(system.id, true))
        assertTrue(activated.isActive)
        assertIs<DataError.NotFound>(
            assertFailure(rename(CatalogItemId("99999999-9999-4999-8999-999999999999"), "No existe")).error,
        )
        assertIs<DataError.NotFound>(
            assertFailure(setActive(CatalogItemId("99999999-9999-4999-8999-999999999999"), true)).error,
        )
    }

    @Test
    fun cancellationIsNotCapturedOrTransformed() {
        val repository = object : RecordingCatalogRepository() {
            override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> {
                throw CancellationException("synthetic cancellation")
            }
        }

        assertFailsWith<CancellationException> {
            runBlocking {
                EnsureDefaultTechniquesUseCase(repository, FixedTimeProvider(now))()
            }
        }
    }

    private open class RecordingCatalogRepository(
        initialItems: List<CatalogItem> = emptyList(),
    ) : CatalogRepository {
        private val items = initialItems.associateBy { it.id }.toMutableMap()
        private val flow = MutableStateFlow(sortedItems())

        override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> =
            flow.map { current -> current.filter { it.category == category } }

        override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> =
            flow.map { current -> current.filter { it.isActive } }

        override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> =
            DataResult.Success(sortedItems().filter { it.category == category })

        override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> =
            items[id]?.let { DataResult.Success(it) }
                ?: DataResult.Failure(DataError.NotFound("getById", "CatalogItem", id.value))

        override suspend fun findByCanonicalKey(
            category: CatalogCategory,
            canonicalKey: String,
        ): DataResult<CatalogItem> =
            items.values.firstOrNull { it.category == category && it.canonicalKey == canonicalKey }?.let {
                DataResult.Success(it)
            } ?: DataResult.Failure(DataError.NotFound("findByCanonicalKey", "CatalogItem", canonicalKey))

        override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> {
            if (items.values.any { it.category == item.category && it.canonicalKey == item.canonicalKey }) {
                return DataResult.Failure(DataError.ConstraintViolation("insert", "CatalogItem", item.id.value))
            }
            items[item.id] = item
            emit()
            return DataResult.Success(item)
        }

        override suspend fun update(item: CatalogItem): DataResult<CatalogItem> {
            if (!items.containsKey(item.id)) {
                return DataResult.Failure(DataError.NotFound("update", "CatalogItem", item.id.value))
            }
            items[item.id] = item
            emit()
            return DataResult.Success(item)
        }

        override suspend fun setActive(
            id: CatalogItemId,
            isActive: Boolean,
            updatedAt: Instant,
        ): DataResult<Unit> {
            val item = items[id] ?: return DataResult.Failure(DataError.NotFound("setActive", "CatalogItem", id.value))
            items[id] = item.copy(isActive = isActive, updatedAt = updatedAt)
            emit()
            return DataResult.Success(Unit)
        }

        override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> =
            setActive(id, false, updatedAt)

        private fun emit() {
            flow.value = sortedItems()
        }

        private fun sortedItems(): List<CatalogItem> =
            items.values.sortedWith(compareBy<CatalogItem> { it.sortOrder }.thenBy { it.displayName }.thenBy { it.id.value })
    }

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private fun defaultTechnique(canonicalKey: String): CatalogItem {
        val spec = TechniqueCatalogDefaults.items.first { it.canonicalKey == canonicalKey }
        return CatalogItem(
            id = spec.id,
            category = CatalogCategory.TECHNIQUE,
            canonicalKey = spec.canonicalKey,
            displayName = spec.displayName,
            description = null,
            isSystem = true,
            isActive = true,
            sortOrder = spec.sortOrder,
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun catalogItem(
        id: CatalogItemId,
        canonicalKey: String = "user.technique.${id.value}",
        displayName: String,
        isSystem: Boolean = false,
        isActive: Boolean = true,
        sortOrder: Int,
    ): CatalogItem = CatalogItem(
        id = id,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = canonicalKey,
        displayName = displayName,
        description = null,
        isSystem = isSystem,
        isActive = isActive,
        sortOrder = sortOrder,
        createdAt = now,
        updatedAt = now,
    )

    private fun <T> assertSuccess(result: DataResult<T>): T = when (result) {
        is DataResult.Success -> result.value
        is DataResult.Failure -> throw AssertionError(result.error.safeMessage)
    }

    private fun assertFailure(result: DataResult<*>): DataResult.Failure = when (result) {
        is DataResult.Success -> throw AssertionError("Expected failure, got ${result.value}.")
        is DataResult.Failure -> result
    }

    private fun assertInvalid(result: DataResult<*>) {
        assertIs<DataError.InvalidData>(assertFailure(result).error)
    }

    private fun assertDuplicate(result: DataResult<*>) {
        assertIs<DataError.ConstraintViolation>(assertFailure(result).error)
    }

    private companion object {
        val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    }
}
