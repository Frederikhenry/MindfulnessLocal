package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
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

class TechniqueCatalogVerticalIntegrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d2-technique-test.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val sessionId = MeditationSessionId("dddddddd-dddd-4ddd-8ddd-dddddddddddd")
    private val customTechniqueId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun techniqueCatalogSeedsPersistsAndResolvesSessionReferencesAfterReopen() = runBlocking {
        val dispatcher = Dispatchers.IO
        val firstDatabase = openDatabase()
        val firstUseCases = useCases(firstDatabase, dispatcher)
        val catalogViewModel = techniqueCatalogViewModel(firstUseCases, dispatcher)

        val seededState = withTimeout(5_000) {
            catalogViewModel.uiState.first { !it.isSeeding && it.items.size == 7 }
        }
        val includedTechnique = seededState.items.first()

        val firstManualViewModel = manualSessionViewModel(firstUseCases, dispatcher)
        withTimeout(5_000) {
            firstManualViewModel.uiState.first { !it.isLoading && it.availableTechniques.any { technique -> technique.id == includedTechnique.id } }
        }

        firstManualViewModel.onDateChanged(LocalDate.parse("2026-08-01"))
        firstManualViewModel.onDurationChanged("12")
        firstManualViewModel.onTechniqueChanged(includedTechnique.id.value)
        firstManualViewModel.onNoteChanged("Sesión sintética D2")
        firstManualViewModel.onSaveClicked()

        withTimeout(5_000) {
            firstManualViewModel.uiState.first { it.userMessage == "Sesión guardada" }
        }
        withTimeout(5_000) {
            firstManualViewModel.uiState.first { it.recentSessions.any { recent -> recent.id == sessionId } }
        }
        val savedRecent = firstManualViewModel.uiState.value.recentSessions.first { it.id == sessionId }
        assertEquals(includedTechnique.name, savedRecent.techniqueText)
        firstDatabase.close()

        val reopenedDatabase = openDatabase()
        val reopenedUseCases = useCases(reopenedDatabase, dispatcher)
        val reopenedManualViewModel = manualSessionViewModel(
            useCases = reopenedUseCases,
            dispatcher = dispatcher,
            uuid = MeditationSessionId("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"),
        )

        val reopenedState = withTimeout(5_000) {
            reopenedManualViewModel.uiState.first { !it.isLoading && it.recentSessions.any { recent -> recent.id == sessionId } }
        }
        val reopenedRecent = reopenedState.recentSessions.first { it.id == sessionId }
        assertEquals("01/08/2026", reopenedRecent.dateText)
        assertEquals("12 min", reopenedRecent.durationText)
        assertEquals(includedTechnique.name, reopenedRecent.techniqueText)
        assertEquals("Sesión sintética D2", reopenedRecent.notePreview)

        val snapshot = assertIs<DataResult.Success<*>>(reopenedUseCases.getSession(sessionId)).value
        val session = assertIs<bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot>(snapshot).session
        assertEquals(LocalDate.parse("2026-08-01"), session.localDate)
        assertEquals(720, session.actualDurationSeconds)
        assertEquals(TimePrecision.DATE_ONLY, session.timePrecision)
        assertEquals(SessionStatus.COMPLETED, session.status)
        assertEquals(RecordSource.MANUAL, session.source)
        assertEquals(zoneId, session.zoneId)
        assertNull(session.startedAt)
        assertNull(session.endedAt)
        assertEquals(includedTechnique.id, session.techniqueId)

        assertIs<DataResult.Success<*>>(reopenedUseCases.renameTechnique(includedTechnique.id, "Respiración renombrada D2"))
        val renamedState = withTimeout(5_000) {
            reopenedManualViewModel.uiState.first { state ->
                state.recentSessions.any { recent -> recent.id == sessionId && recent.techniqueText == "Respiración renombrada D2" }
            }
        }
        assertEquals("Respiración renombrada D2", renamedState.recentSessions.first { it.id == sessionId }.techniqueText)

        reopenedManualViewModel.onTechniqueChanged(includedTechnique.id.value)
        assertIs<DataResult.Success<*>>(reopenedUseCases.setTechniqueActive(includedTechnique.id, false))
        val deactivatedState = withTimeout(5_000) {
            reopenedManualViewModel.uiState.first { state ->
                state.selectedTechniqueId == null && state.userMessage == "La técnica fue desactivada."
            }
        }
        assertTrue(deactivatedState.availableTechniques.none { it.id == includedTechnique.id })
        assertEquals("Respiración renombrada D2", deactivatedState.recentSessions.first { it.id == sessionId }.techniqueText)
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

    private fun techniqueCatalogViewModel(
        useCases: AnclaUseCases,
        dispatcher: CoroutineDispatcher,
        uuid: MeditationSessionId = customTechniqueId,
    ): TechniqueCatalogViewModel =
        TechniqueCatalogViewModel(
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            observeAllTechniques = useCases.observeAllTechniques,
            createTechnique = useCases.createTechnique,
            renameTechnique = useCases.renameTechnique,
            setTechniqueActive = useCases.setTechniqueActive,
            timeProvider = FixedTimeProvider(now),
            uuidGenerator = UuidGenerator { uuid },
            workDispatcher = dispatcher,
        )

    private fun manualSessionViewModel(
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
