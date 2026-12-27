package bo.com.fdx.mindfulnesslocal.feature.trash

import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.PurgeSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RestoreSessionUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TrashViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val restoredAt: Instant = Instant.parse("2026-08-01T12:30:00Z")
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val techniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")

    @Test
    fun listsTrashSessionsWithTechniqueDurationAndNotePreview() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(
            session = deletedSession(),
            techniques = listOf(technique()),
        )
        advanceUntilIdle()

        val item = viewModel.uiState.value.items.single()

        assertEquals(sessionId, item.id)
        assertEquals("01/08/2026", item.dateText)
        assertEquals("10 min", item.durationText)
        assertEquals("Respiración sintética", item.techniqueText)
        assertTrue(requireNotNull(item.notePreview).startsWith("Nota sintética"))
    }

    @Test
    fun restoreUsesCompletedStatusForManualSessionLifecycle() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(deletedSession(), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onRestoreClicked(sessionId)
        advanceUntilIdle()

        assertEquals("Sesión restaurada", viewModel.uiState.value.userMessage)
        assertEquals(SessionStatus.COMPLETED, meditationRepository.restoreCalls.single().second)
        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value.session
        assertEquals(SessionStatus.COMPLETED, stored.status)
        assertEquals(restoredAt, stored.updatedAt)
    }

    @Test
    fun purgeRequiresConfirmationAndRemovesSession() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(deletedSession(), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onPurgeClicked(sessionId)
        assertEquals(sessionId, viewModel.uiState.value.purgeConfirmationId)
        viewModel.onConfirmPurge()
        advanceUntilIdle()

        assertEquals("Sesión eliminada definitivamente", viewModel.uiState.value.userMessage)
        assertTrue(viewModel.uiState.value.items.isEmpty())
        assertTrue(meditationRepository.calls.any { it == "purgePermanently:${sessionId.value}" })
    }

    private fun createViewModel(
        session: MeditationSession = deletedSession(),
        techniques: List<CatalogItem> = emptyList(),
        meditationRepository: FakeMeditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session, emptyList(), emptyList(), emptyList())),
        ),
    ): TrashViewModel =
        TrashViewModel(
            observeTrashSessions = ObserveTrashSessionsUseCase(meditationRepository),
            observeAllTechniques = ObserveAllTechniquesUseCase(FakeCatalogRepository(techniques)),
            restoreSession = RestoreSessionUseCase(meditationRepository, FixedTimeProvider(restoredAt)),
            purgeSession = PurgeSessionUseCase(meditationRepository),
            workDispatcher = mainDispatcherRule.dispatcher,
        )

    private fun deletedSession(): MeditationSession = MeditationSession(
        id = sessionId,
        localDate = LocalDate.parse("2026-08-01"),
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = 600,
        techniqueId = techniqueId,
        status = SessionStatus.DELETED,
        shortNote = "Nota sintética de papelera para validar vista previa.",
        gratitudeText = null,
        source = RecordSource.MANUAL,
        sourceReference = "synthetic-d3",
        createdAt = now,
        updatedAt = now,
        deletedAt = now,
    )

    private fun technique(): CatalogItem = CatalogItem(
        id = techniqueId,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_breath",
        displayName = "Respiración sintética",
        description = "Synthetic D3 technique.",
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
