package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.feature.trash.TrashViewModel
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.MindfulnessFixtures
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionLifecycleVerticalIntegrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d3-session-lifecycle-test.db"
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val createdAt: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val updatedAt: Instant = Instant.parse("2026-08-01T12:30:00Z")
    private val restoredAt: Instant = Instant.parse("2026-08-01T12:45:00Z")
    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val techniqueId = CatalogItemId("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun sessionDetailTrashRestoreAndPurgePersistAcrossReopen() = runBlocking {
        val first = openRuntime(createdAt)
        seedD3Aggregate(first)
        first.database.close()

        val reopenedForEdit = openRuntime(updatedAt)
        val detailViewModel = SessionDetailViewModel(
            sessionId = sessionId.value,
            observeSession = reopenedForEdit.useCases.observeSession,
            observeAllTechniques = reopenedForEdit.useCases.observeAllTechniques,
            updateSession = reopenedForEdit.useCases.updateSession,
            moveSessionToTrash = reopenedForEdit.useCases.moveSessionToTrash,
            saveAssessment = reopenedForEdit.useCases.saveAssessment,
            timeProvider = FixedTimeProvider(updatedAt),
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = dispatcher,
        )

        withTimeout(5_000) {
            detailViewModel.uiState.first { !it.isLoading && it.detail?.idText == sessionId.value }
        }
        detailViewModel.onEditClicked()
        detailViewModel.onDateChanged(LocalDate.parse("2026-07-31"))
        detailViewModel.onDurationChanged("25")
        detailViewModel.onTechniqueChanged(null)
        detailViewModel.onNoteChanged("Nota sintética D3 editada")
        detailViewModel.onSaveClicked()

        withTimeout(5_000) {
            detailViewModel.uiState.first { it.userMessage == "Cambios guardados" }
        }

        val editedSnapshot = assertIs<DataResult.Success<SessionSnapshot>>(
            reopenedForEdit.useCases.getSession(sessionId),
        ).value
        val edited = editedSnapshot.session
        assertEquals(LocalDate.parse("2026-07-31"), edited.localDate)
        assertEquals(1500, edited.actualDurationSeconds)
        assertNull(edited.techniqueId)
        assertEquals("Nota sintética D3 editada", edited.shortNote)
        assertEquals(TimePrecision.DATE_ONLY, edited.timePrecision)
        assertEquals(SessionStatus.COMPLETED, edited.status)
        assertEquals(RecordSource.MANUAL, edited.source)
        assertEquals(createdAt, edited.createdAt)
        assertEquals(updatedAt, edited.updatedAt)
        assertEquals(1, editedSnapshot.assessments.size)
        assertEquals(2, editedSnapshot.observations.size)
        assertEquals(1, editedSnapshot.tags.size)

        detailViewModel.onMoveToTrashClicked()
        detailViewModel.onConfirmMoveToTrash()
        withTimeout(5_000) {
            detailViewModel.uiState.first { it.navigateHomeMessage == "Sesión movida a la papelera" }
        }
        withTimeout(5_000) {
            reopenedForEdit.useCases.observeActiveSessions().first { active -> active.none { it.id == sessionId } }
        }
        withTimeout(5_000) {
            reopenedForEdit.useCases.observeTrashSessions().first { trash -> trash.any { it.id == sessionId } }
        }
        reopenedForEdit.database.close()

        val reopenedForTrash = openRuntime(restoredAt)
        val trashViewModel = TrashViewModel(
            observeTrashSessions = reopenedForTrash.useCases.observeTrashSessions,
            observeAllTechniques = reopenedForTrash.useCases.observeAllTechniques,
            restoreSession = reopenedForTrash.useCases.restoreSession,
            purgeSession = reopenedForTrash.useCases.purgeSession,
            workDispatcher = dispatcher,
        )

        withTimeout(5_000) {
            trashViewModel.uiState.first { !it.isLoading && it.items.any { item -> item.id == sessionId } }
        }
        trashViewModel.onRestoreClicked(sessionId)
        withTimeout(5_000) {
            trashViewModel.uiState.first { it.userMessage == "Sesión restaurada" }
        }

        val restoredSnapshot = assertIs<DataResult.Success<SessionSnapshot>>(
            reopenedForTrash.useCases.getSession(sessionId),
        ).value
        assertEquals(SessionStatus.COMPLETED, restoredSnapshot.session.status)
        assertNull(restoredSnapshot.session.deletedAt)
        assertEquals(restoredAt, restoredSnapshot.session.updatedAt)
        assertEquals(1, restoredSnapshot.assessments.size)
        assertEquals(2, restoredSnapshot.observations.size)
        assertEquals(1, restoredSnapshot.tags.size)

        assertIs<DataResult.Success<Unit>>(reopenedForTrash.useCases.moveSessionToTrash(sessionId))
        withTimeout(5_000) {
            trashViewModel.uiState.first { it.items.any { item -> item.id == sessionId } }
        }
        trashViewModel.onMessageConsumed()
        trashViewModel.onPurgeClicked(sessionId)
        trashViewModel.onConfirmPurge()
        withTimeout(5_000) {
            trashViewModel.uiState.first { it.userMessage == "Sesión eliminada definitivamente" }
        }

        assertIs<DataResult.Failure>(reopenedForTrash.useCases.getSession(sessionId))
        assertNull(reopenedForTrash.database.meditationSessionDao().getById(sessionId.value))
        assertTrue(reopenedForTrash.database.sessionAssessmentDao().listBySession(sessionId.value).isEmpty())
        assertTrue(reopenedForTrash.database.sessionObservationDao().listBySession(sessionId.value).isEmpty())
        assertTrue(reopenedForTrash.database.sessionTagDao().listTagsForSession(sessionId.value).isEmpty())
        reopenedForTrash.database.close()
    }

    private suspend fun seedD3Aggregate(runtime: Runtime) {
        assertIs<DataResult.Success<*>>(runtime.useCases.createTechnique(techniqueId, "Técnica sintética D3"))
        assertIs<DataResult.Success<*>>(runtime.container.tagRepository.insert(MindfulnessFixtures.tag()))

        val session = MeditationSession(
            id = sessionId,
            localDate = LocalDate.parse("2026-08-01"),
            startedAt = null,
            endedAt = null,
            timePrecision = TimePrecision.DATE_ONLY,
            zoneId = zoneId,
            plannedDurationSeconds = null,
            actualDurationSeconds = 600,
            techniqueId = techniqueId,
            status = SessionStatus.COMPLETED,
            shortNote = "Nota sintética D3 inicial",
            gratitudeText = null,
            source = RecordSource.MANUAL,
            sourceReference = "synthetic-d3",
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null,
        )
        val aggregate = CreateSessionAggregate(
            session = session,
            assessments = listOf(MindfulnessFixtures.beforeAssessment(sessionId)),
            observations = MindfulnessFixtures.observations(sessionId),
            tagIds = listOf(MindfulnessFixtures.tag().id),
            tagLinkedAt = createdAt,
        )

        val snapshot = assertIs<DataResult.Success<SessionSnapshot>>(runtime.useCases.createSession(aggregate)).value
        assertEquals(1, snapshot.assessments.size)
        assertEquals(2, snapshot.observations.size)
        assertEquals(1, snapshot.tags.size)
    }

    private fun openRuntime(now: Instant): Runtime {
        val database = Room.databaseBuilder(
            context,
            AnclaDatabase::class.java,
            databaseName,
        ).allowMainThreadQueries().build()
        val container = AnclaDataContainer(database, dispatcher)
        val useCases = AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = FixedTimeProvider(now),
        )
        return Runtime(database, container, useCases)
    }

    private data class Runtime(
        val database: AnclaDatabase,
        val container: AnclaDataContainer,
        val useCases: AnclaUseCases,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }
}
