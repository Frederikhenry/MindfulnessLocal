package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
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

class ManualSessionVerticalIntegrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d1-integration-test.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-01-15T12:00:00Z")
    private val sessionId = MeditationSessionId("dddddddd-dddd-4ddd-8ddd-dddddddddddd")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun manualSessionPersistsAfterDatabaseReopen() = runBlocking {
        val dispatcher = Dispatchers.IO
        val firstDatabase = openDatabase()
        val firstUseCases = useCases(firstDatabase, dispatcher)
        val firstViewModel = viewModel(firstUseCases, dispatcher)

        withTimeout(5_000) {
            firstViewModel.uiState.first { !it.isLoading }
        }
        firstViewModel.onDateChanged(LocalDate.parse("2026-01-15"))
        firstViewModel.onDurationChanged("10")
        firstViewModel.onNoteChanged("Sesión sintética D1")
        firstViewModel.onSaveClicked()

        withTimeout(5_000) {
            firstViewModel.uiState.first { it.userMessage == "Sesión guardada" }
        }
        withTimeout(5_000) {
            firstViewModel.uiState.first { it.recentSessions.any { recent -> recent.id == sessionId } }
        }
        assertTrue(firstViewModel.uiState.value.recentSessions.any { it.id == sessionId })
        firstDatabase.close()

        val reopenedDatabase = openDatabase()
        val reopenedUseCases = useCases(reopenedDatabase, dispatcher)
        val reopenedViewModel = viewModel(
            useCases = reopenedUseCases,
            dispatcher = dispatcher,
            uuid = MeditationSessionId("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"),
        )

        val reopenedState = withTimeout(5_000) {
            reopenedViewModel.uiState.first { !it.isLoading && it.recentSessions.any { recent -> recent.id == sessionId } }
        }
        val recent = reopenedState.recentSessions.first { it.id == sessionId }
        assertEquals("15/01/2026", recent.dateText)
        assertEquals("10 min", recent.durationText)
        assertEquals("Sin especificar", recent.techniqueText)
        assertEquals("Sesión sintética D1", recent.notePreview)

        val snapshot = assertIs<DataResult.Success<*>>(reopenedUseCases.getSession(sessionId)).value
        val session = assertIs<bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot>(snapshot).session
        assertEquals(LocalDate.parse("2026-01-15"), session.localDate)
        assertEquals(600, session.actualDurationSeconds)
        assertEquals(TimePrecision.DATE_ONLY, session.timePrecision)
        assertEquals(SessionStatus.COMPLETED, session.status)
        assertEquals(RecordSource.MANUAL, session.source)
        assertEquals(zoneId, session.zoneId)
        assertNull(session.startedAt)
        assertNull(session.endedAt)
        assertNull(session.techniqueId)
        reopenedDatabase.close()
    }

    private fun openDatabase(): AnclaDatabase =
        Room.databaseBuilder(
            context,
            AnclaDatabase::class.java,
            databaseName,
        ).build()

    private fun useCases(
        database: AnclaDatabase,
        dispatcher: CoroutineDispatcher,
    ): AnclaUseCases {
        val container = AnclaDataContainer(database, dispatcher)
        return AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = FixedTimeProvider(now),
        )
    }

    private fun viewModel(
        useCases: AnclaUseCases,
        dispatcher: CoroutineDispatcher,
        uuid: MeditationSessionId = sessionId,
    ): ManualSessionViewModel =
        ManualSessionViewModel(
            createSession = useCases.createSession,
            observeActiveSessions = useCases.observeActiveSessions,
            observeCatalogItems = useCases.observeCatalogItems,
            timeProvider = FixedTimeProvider(now),
            uuidGenerator = UuidGenerator { uuid },
            zoneId = zoneId,
            workDispatcher = dispatcher,
        )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }
}
