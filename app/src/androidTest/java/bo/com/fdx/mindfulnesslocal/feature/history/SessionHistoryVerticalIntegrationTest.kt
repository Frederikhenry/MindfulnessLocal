package bo.com.fdx.mindfulnesslocal.feature.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.SessionHistoryFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.SessionHistoryResult
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailViewModel
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SessionHistoryVerticalIntegrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d4-history-test.db"
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val createdAt: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val updatedAt: Instant = Instant.parse("2026-08-01T12:30:00Z")
    private val restoredAt: Instant = Instant.parse("2026-08-01T12:45:00Z")
    private val activeTechniqueId = CatalogItemId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val inactiveTechniqueId = CatalogItemId("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun searchableHistoryFiltersDetailTrashAndRestorePersistAcrossReopen() = runBlocking {
        val first = openRuntime(createdAt)
        seedHistoryDataset(first)
        first.database.close()

        val reopened = openRuntime(updatedAt)
        val historyViewModel = historyViewModel(reopened)

        val loaded = withTimeoutOrNull(WaitTimeoutMillis) {
            historyViewModel.uiState.first { !it.isLoading && it.items.size == ActiveSessionCount }
        }
        assertNotNull(loaded, "History did not load expected item count. State=${historyViewModel.uiState.value}")
        assertEquals("25 sesiones", loaded.resultCountText)
        assertFalse(loaded.items.any { it.id == sessionId(26) || it.id == sessionId(27) })

        val queryResult = historyResult(reopened, SessionHistoryFilter(query = "especial 05"))
        assertEquals(listOf(sessionId(5)), queryResult.filteredSessions.map { it.id })
        assertTrue(requireNotNull(queryResult.filteredSessions.single().shortNote).contains("especial 05"))

        val dateResult = historyResult(
            reopened,
            SessionHistoryFilter(
                fromDate = LocalDate.parse("2026-07-28"),
                toDate = LocalDate.parse("2026-07-30"),
            ),
        )
        assertEquals(listOf(sessionId(3), sessionId(4), sessionId(5)), dateResult.filteredSessions.map { it.id })

        val activeTechniqueRows = historyResult(
            reopened,
            SessionHistoryFilter(technique = HistoryTechniqueFilter.Technique(activeTechniqueId)),
        )
        assertEquals(activeTechniqueSessionIds(), activeTechniqueRows.filteredSessions.map { it.id }.toSet())

        val inactiveTechniqueRows = historyResult(
            reopened,
            SessionHistoryFilter(technique = HistoryTechniqueFilter.Technique(inactiveTechniqueId)),
        )
        assertTrue(inactiveTechniqueRows.filteredSessions.isNotEmpty())
        assertTrue(inactiveTechniqueRows.filteredSessions.all { it.techniqueId == inactiveTechniqueId })

        val unspecifiedRows = historyResult(
            reopened,
            SessionHistoryFilter(technique = HistoryTechniqueFilter.Unspecified),
        )
        assertEquals(unspecifiedSessionIds(), unspecifiedRows.filteredSessions.map { it.id }.toSet())

        val editedId = sessionId(1)
        val detailViewModel = SessionDetailViewModel(
            sessionId = editedId.value,
            observeSession = reopened.useCases.observeSession,
            observeAllTechniques = reopened.useCases.observeAllTechniques,
            updateSession = reopened.useCases.updateSession,
            moveSessionToTrash = reopened.useCases.moveSessionToTrash,
            saveAssessment = reopened.useCases.saveAssessment,
            timeProvider = FixedTimeProvider(updatedAt),
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = dispatcher,
        )
        withTimeout(WaitTimeoutMillis) {
            detailViewModel.uiState.first { !it.isLoading && it.detail?.idText == editedId.value }
        }
        detailViewModel.onEditClicked()
        detailViewModel.onNoteChanged("Nota vertical editada")
        detailViewModel.onSaveClicked()
        withTimeout(WaitTimeoutMillis) {
            detailViewModel.uiState.first { it.userMessage == "Cambios guardados" }
        }
        val editedHistory = historyResult(reopened, SessionHistoryFilter(query = "vertical editada"))
        assertEquals(listOf(editedId), editedHistory.filteredSessions.map { it.id })

        detailViewModel.onMoveToTrashClicked()
        detailViewModel.onConfirmMoveToTrash()
        withTimeout(WaitTimeoutMillis) {
            detailViewModel.uiState.first { it.navigateHomeMessage != null }
        }
        assertFalse(historyResult(reopened).filteredSessions.any { it.id == editedId })

        assertIs<DataResult.Success<Unit>>(reopened.useCases.restoreSession(editedId, SessionStatus.COMPLETED))
        assertTrue(historyResult(reopened).filteredSessions.any { it.id == editedId })
        reopened.database.close()

        val reopenedAgain = openRuntime(restoredAt)
        val persistedHistory = historyResult(reopenedAgain)
        assertEquals(ActiveSessionCount, persistedHistory.filteredSessions.size)
        assertTrue(persistedHistory.filteredSessions.any { it.id == editedId && it.shortNote == "Nota vertical editada" })
        reopenedAgain.database.close()
    }

    private suspend fun seedHistoryDataset(runtime: Runtime) {
        assertIs<DataResult.Success<*>>(runtime.useCases.createTechnique(activeTechniqueId, "Tecnica activa D4"))
        assertIs<DataResult.Success<*>>(runtime.useCases.createTechnique(inactiveTechniqueId, "Tecnica inactiva D4"))
        assertIs<DataResult.Success<*>>(runtime.useCases.setTechniqueActive(inactiveTechniqueId, false))

        (1..27).forEach { index ->
            assertIs<DataResult.Success<*>>(
                runtime.useCases.createSession(
                    CreateSessionAggregate(
                        session = session(index),
                        assessments = emptyList(),
                        observations = emptyList(),
                        tagIds = emptyList(),
                    ),
                ),
            )
        }
        assertIs<DataResult.Success<Unit>>(runtime.useCases.moveSessionToTrash(sessionId(26)))
        assertIs<DataResult.Success<Unit>>(runtime.useCases.moveSessionToTrash(sessionId(27)))
    }

    private fun historyViewModel(runtime: Runtime): SessionHistoryViewModel =
        SessionHistoryViewModel(
            observeSessionHistory = runtime.useCases.observeSessionHistory,
            observeAllTechniques = runtime.useCases.observeAllTechniques,
            workDispatcher = dispatcher,
        )

    private suspend fun historyResult(
        runtime: Runtime,
        filter: SessionHistoryFilter = SessionHistoryFilter(),
    ): SessionHistoryResult =
        withTimeout(WaitTimeoutMillis) {
            assertIs<DataResult.Success<SessionHistoryResult>>(
                runtime.useCases.observeSessionHistory(MutableStateFlow(filter)).first(),
            ).value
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
        return Runtime(database, useCases)
    }

    private fun session(index: Int): MeditationSession {
        val techniqueId = when {
            index % 5 == 0 -> null
            index % 3 == 0 -> inactiveTechniqueId
            else -> activeTechniqueId
        }
        return MeditationSession(
            id = sessionId(index),
            localDate = LocalDate.parse("2026-08-01").minusDays((index - 1).toLong()),
            startedAt = null,
            endedAt = null,
            timePrecision = TimePrecision.DATE_ONLY,
            zoneId = zoneId,
            plannedDurationSeconds = null,
            actualDurationSeconds = index * 60L,
            techniqueId = techniqueId,
            status = SessionStatus.COMPLETED,
            shortNote = if (index == 5) "Nota especial 05 D4" else "Nota historial D4 $index",
            gratitudeText = null,
            source = RecordSource.MANUAL,
            sourceReference = "synthetic-d4-$index",
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null,
        )
    }

    private fun sessionId(index: Int): MeditationSessionId =
        MeditationSessionId(String.format(Locale.ROOT, "dddddddd-dddd-4ddd-8ddd-%012d", index))

    private fun activeTechniqueSessionIds(): Set<MeditationSessionId> =
        (1..25).filter { it % 5 != 0 && it % 3 != 0 }.map { sessionId(it) }.toSet()

    private fun unspecifiedSessionIds(): Set<MeditationSessionId> =
        (1..25).filter { it % 5 == 0 }.map { sessionId(it) }.toSet()

    private data class Runtime(
        val database: AnclaDatabase,
        val useCases: AnclaUseCases,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private companion object {
        const val ActiveSessionCount = 25
        const val WaitTimeoutMillis = 15_000L
    }
}
