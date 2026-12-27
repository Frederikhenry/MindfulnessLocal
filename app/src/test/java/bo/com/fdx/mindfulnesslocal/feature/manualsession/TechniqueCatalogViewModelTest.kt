package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RenameTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SetTechniqueActiveUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TechniqueCatalogViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = Instant.parse("2026-08-01T12:00:00Z")
    private val generatedId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")

    @Test
    fun initSeedsOnceAndLoadsDefaultTechniques() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeCatalogRepository()
        val viewModel = createViewModel(repository)

        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertFalse(state.isSeeding)
        assertNull(state.seedError)
        assertEquals(7, state.items.size)
        assertEquals("Atención a la respiración", state.items.first().name)
        assertEquals("Incluida", state.items.first().kindText)
        assertEquals("Activa", state.items.first().statusText)
        assertEquals(1, repository.calls.count { it == "listByCategory:TECHNIQUE" })
        assertEquals(7, repository.calls.count { it.startsWith("insert:") })
    }

    @Test
    fun retrySeedAfterSafeError() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeCatalogRepository()
        repository.failWith("listByCategory", DataError.StorageFailure("listByCategory", "CatalogItem"))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        assertEquals("No se pudo preparar el catálogo de técnicas.", viewModel.uiState.value.seedError)

        repository.clearErrors()
        viewModel.retrySeedDefaults()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.seedError)
        assertEquals(7, viewModel.uiState.value.items.size)
    }

    @Test
    fun opensManagementAndEditorStates() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onOpenManagement()
        viewModel.onOpenAddEditor()
        assertTrue(viewModel.uiState.value.isManagementOpen)
        assertEquals(TechniqueEditorMode.ADD, viewModel.uiState.value.editorMode)

        viewModel.onCloseEditor()
        assertNull(viewModel.uiState.value.editorMode)

        val first = viewModel.uiState.value.items.first()
        viewModel.onOpenRenameEditor(first.id)
        assertEquals(TechniqueEditorMode.RENAME, viewModel.uiState.value.editorMode)
        assertEquals(first.id.value, viewModel.uiState.value.editorTechniqueId)
        assertEquals(first.name, viewModel.uiState.value.editorName)

        viewModel.onCloseManagement()
        assertFalse(viewModel.uiState.value.isManagementOpen)
        assertNull(viewModel.uiState.value.editorMode)
    }

    @Test
    fun addTechniqueSuccessClosesEditorAndDuplicateKeepsInput() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeCatalogRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onOpenAddEditor()
        viewModel.onEditorNameChanged("  Técnica   sintética D2  ")
        viewModel.onSaveEditor()
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.editorMode)
        assertEquals("Técnica agregada", state.userMessage)
        assertTrue(state.items.any { it.name == "Técnica sintética D2" && it.kindText == "Personalizada" })
        assertEquals(1, repository.calls.count { it.startsWith("insert:${generatedId.value}") })

        viewModel.onMessageConsumed()
        viewModel.onOpenAddEditor()
        viewModel.onEditorNameChanged("escaneo   corporal")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertEquals(TechniqueEditorMode.ADD, viewModel.uiState.value.editorMode)
        assertEquals("escaneo   corporal", viewModel.uiState.value.editorName)
        assertEquals("Ya existe una técnica con ese nombre.", viewModel.uiState.value.editorNameError)
    }

    @Test
    fun renameTechniqueSuccessAndError() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val first = viewModel.uiState.value.items.first()

        viewModel.onOpenRenameEditor(first.id)
        viewModel.onEditorNameChanged("Técnica renombrada D2")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorMode)
        assertEquals("Técnica actualizada", viewModel.uiState.value.userMessage)
        assertTrue(viewModel.uiState.value.items.any { it.id == first.id && it.name == "Técnica renombrada D2" })

        val second = viewModel.uiState.value.items.first { it.id != first.id }
        viewModel.onMessageConsumed()
        viewModel.onOpenRenameEditor(second.id)
        viewModel.onEditorNameChanged("técnica renombrada   d2")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertEquals(TechniqueEditorMode.RENAME, viewModel.uiState.value.editorMode)
        assertEquals("Ya existe una técnica con ese nombre.", viewModel.uiState.value.editorNameError)
    }

    @Test
    fun activateAndDeactivateWorkAndDoubleClickDoesNotMutateTwice() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeCatalogRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        val first = viewModel.uiState.value.items.first()

        viewModel.onSetActive(first.id, false)
        viewModel.onSetActive(first.id, false)
        advanceUntilIdle()

        assertEquals("Técnica desactivada", viewModel.uiState.value.userMessage)
        assertFalse(viewModel.uiState.value.items.first { it.id == first.id }.isActive)
        assertEquals(1, repository.calls.count { it == "setActive:${first.id.value}:false" })

        viewModel.onMessageConsumed()
        viewModel.onSetActive(first.id, true)
        advanceUntilIdle()

        assertEquals("Técnica activada", viewModel.uiState.value.userMessage)
        assertTrue(viewModel.uiState.value.items.first { it.id == first.id }.isActive)
    }

    @Test
    fun flowErrorsAreExplicitAndCancellationIsNotShownAsError() = runTest(mainDispatcherRule.dispatcher) {
        val errorViewModel = createViewModel(ErrorFlowCatalogRepository())
        advanceUntilIdle()
        assertEquals("No se pudieron cargar las técnicas.", errorViewModel.uiState.value.loadError)

        val cancellationViewModel = createViewModel(CancellationFlowCatalogRepository())
        advanceUntilIdle()
        assertNull(cancellationViewModel.uiState.value.loadError)
    }

    private fun createViewModel(
        repository: CatalogRepository = FakeCatalogRepository(),
        timeProvider: TimeProvider = FixedTimeProvider(now),
        uuidGenerator: UuidGenerator = UuidGenerator { generatedId },
    ): TechniqueCatalogViewModel = TechniqueCatalogViewModel(
        ensureDefaultTechniques = EnsureDefaultTechniquesUseCase(repository, timeProvider),
        observeAllTechniques = ObserveAllTechniquesUseCase(repository),
        createTechnique = CreateTechniqueUseCase(repository, timeProvider),
        renameTechnique = RenameTechniqueUseCase(repository, timeProvider),
        setTechniqueActive = SetTechniqueActiveUseCase(repository, timeProvider),
        timeProvider = timeProvider,
        uuidGenerator = uuidGenerator,
        workDispatcher = mainDispatcherRule.dispatcher,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }
}

private class ErrorFlowCatalogRepository : EmptyCatalogRepository() {
    override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> =
        flow { throw RuntimeException("synthetic catalog failure") }
}

private class CancellationFlowCatalogRepository : EmptyCatalogRepository() {
    override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> =
        flow { throw CancellationException("synthetic cancellation") }
}

private open class EmptyCatalogRepository : CatalogRepository {
    override fun observeCatalogItems(category: CatalogCategory): Flow<List<CatalogItem>> = flow { emit(emptyList()) }
    override fun observeActiveCatalogItems(): Flow<List<CatalogItem>> = flow { emit(emptyList()) }
    override suspend fun listByCategory(category: CatalogCategory): DataResult<List<CatalogItem>> = DataResult.Success(emptyList())
    override suspend fun getById(id: CatalogItemId): DataResult<CatalogItem> =
        DataResult.Failure(DataError.NotFound("getById", "CatalogItem", id.value))

    override suspend fun findByCanonicalKey(
        category: CatalogCategory,
        canonicalKey: String,
    ): DataResult<CatalogItem> = DataResult.Failure(DataError.NotFound("findByCanonicalKey", "CatalogItem", canonicalKey))

    override suspend fun insert(item: CatalogItem): DataResult<CatalogItem> = DataResult.Success(item)
    override suspend fun update(item: CatalogItem): DataResult<CatalogItem> = DataResult.Success(item)
    override suspend fun setActive(id: CatalogItemId, isActive: Boolean, updatedAt: Instant): DataResult<Unit> = DataResult.Success(Unit)
    override suspend fun deactivate(id: CatalogItemId, updatedAt: Instant): DataResult<Unit> = DataResult.Success(Unit)
}
