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
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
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

class SessionAssessmentsVerticalIntegrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d5-assessments-test.db"
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val createdAt: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val beforeSavedAt: Instant = Instant.parse("2026-08-01T12:10:00Z")
    private val afterSavedAt: Instant = Instant.parse("2026-08-01T12:20:00Z")
    private val beforeEditedAt: Instant = Instant.parse("2026-08-01T12:30:00Z")
    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val techniqueId = CatalogItemId("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")
    private val beforeAssessmentId = SessionAssessmentId("cccccccc-cccc-4ccc-8ccc-cccccccccccc")
    private val afterAssessmentId = SessionAssessmentId("dddddddd-dddd-4ddd-8ddd-dddddddddddd")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun beforeAndAfterAssessmentsPersistThroughDetailUseCaseRepositoryAndRoom() = runBlocking {
        val first = openRuntime(createdAt)
        seedSession(first)
        first.database.close()

        val beforeRuntime = openRuntime(beforeSavedAt)
        val beforeViewModel = detailViewModel(
            runtime = beforeRuntime,
            now = beforeSavedAt,
            uuidGenerator = FixedAssessmentUuidGenerator(listOf(beforeAssessmentId, afterAssessmentId)),
        )
        withTimeout(WaitTimeoutMillis) {
            beforeViewModel.uiState.first { !it.isLoading && it.assessments.size == 2 }
        }
        beforeViewModel.onAddAssessmentClicked(AssessmentMoment.BEFORE)
        beforeViewModel.onAssessmentScoreChanged(SessionAssessmentField.MOOD, 0)
        beforeViewModel.onAssessmentScoreChanged(SessionAssessmentField.STRESS, 10)
        beforeViewModel.onSaveAssessmentClicked()
        withTimeout(WaitTimeoutMillis) {
            beforeViewModel.uiState.first { it.userMessage == "Evaluacion antes de la sesion guardada" }
        }
        beforeRuntime.database.close()

        val afterRuntime = openRuntime(afterSavedAt)
        val afterViewModel = detailViewModel(
            runtime = afterRuntime,
            now = afterSavedAt,
            uuidGenerator = FixedAssessmentUuidGenerator(listOf(afterAssessmentId)),
        )
        withTimeout(WaitTimeoutMillis) {
            afterViewModel.uiState.first { !it.isLoading && it.assessments.first().hasAssessment }
        }
        afterViewModel.onAddAssessmentClicked(AssessmentMoment.AFTER)
        afterViewModel.onAssessmentScoreChanged(SessionAssessmentField.FOCUS, 7)
        afterViewModel.onAssessmentScoreChanged(SessionAssessmentField.ENERGY, null)
        afterViewModel.onSaveAssessmentClicked()
        withTimeout(WaitTimeoutMillis) {
            afterViewModel.uiState.first { it.userMessage == "Evaluacion despues de la sesion guardada" }
        }
        afterRuntime.database.close()

        val editRuntime = openRuntime(beforeEditedAt)
        val editViewModel = detailViewModel(
            runtime = editRuntime,
            now = beforeEditedAt,
            uuidGenerator = FixedAssessmentUuidGenerator(),
        )
        withTimeout(WaitTimeoutMillis) {
            editViewModel.uiState.first { !it.isLoading && it.assessments.all { assessment -> assessment.hasAssessment } }
        }
        editViewModel.onEditAssessmentClicked(AssessmentMoment.BEFORE)
        editViewModel.onAssessmentScoreChanged(SessionAssessmentField.STRESS, null)
        editViewModel.onAssessmentScoreChanged(SessionAssessmentField.FOCUS, 0)
        editViewModel.onSaveAssessmentClicked()
        withTimeout(WaitTimeoutMillis) {
            editViewModel.uiState.first { it.userMessage == "Evaluacion antes de la sesion guardada" }
        }

        val snapshot = assertIs<DataResult.Success<SessionSnapshot>>(editRuntime.useCases.getSession(sessionId)).value
        val before = snapshot.assessments.single { it.moment == AssessmentMoment.BEFORE }
        val after = snapshot.assessments.single { it.moment == AssessmentMoment.AFTER }
        assertEquals(beforeAssessmentId, before.id)
        assertEquals(createdAt, snapshot.session.createdAt)
        assertEquals(beforeSavedAt, before.createdAt)
        assertEquals(beforeEditedAt, before.updatedAt)
        assertEquals(0, before.moodScore)
        assertNull(before.stressScore)
        assertEquals(0, before.focusScore)
        assertEquals(afterAssessmentId, after.id)
        assertEquals(afterSavedAt, after.createdAt)
        assertEquals(afterSavedAt, after.updatedAt)
        assertEquals(7, after.focusScore)
        assertNull(after.energyScore)
        assertEquals(2, editRuntime.database.sessionAssessmentDao().listBySession(sessionId.value).size)
        editRuntime.database.close()
    }

    private suspend fun seedSession(runtime: Runtime) {
        assertIs<DataResult.Success<*>>(runtime.useCases.createTechnique(techniqueId, "Tecnica sintetica D5"))
        assertIs<DataResult.Success<SessionSnapshot>>(
            runtime.useCases.createSession(
                CreateSessionAggregate(
                    session = MeditationSession(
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
                        shortNote = "Nota sintetica D5",
                        gratitudeText = null,
                        source = RecordSource.MANUAL,
                        sourceReference = "synthetic-d5",
                        createdAt = createdAt,
                        updatedAt = createdAt,
                        deletedAt = null,
                    ),
                ),
            ),
        )
    }

    private fun detailViewModel(
        runtime: Runtime,
        now: Instant,
        uuidGenerator: UuidGenerator,
    ): SessionDetailViewModel =
        SessionDetailViewModel(
            sessionId = sessionId.value,
            observeSession = runtime.useCases.observeSession,
            observeAllTechniques = runtime.useCases.observeAllTechniques,
            updateSession = runtime.useCases.updateSession,
            moveSessionToTrash = runtime.useCases.moveSessionToTrash,
            saveAssessment = runtime.useCases.saveAssessment,
            timeProvider = FixedTimeProvider(now),
            uuidGenerator = uuidGenerator,
            zoneId = zoneId,
            workDispatcher = dispatcher,
        )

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

    private data class Runtime(
        val database: AnclaDatabase,
        val useCases: AnclaUseCases,
    )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private class FixedAssessmentUuidGenerator(
        private val ids: List<SessionAssessmentId> = emptyList(),
    ) : UuidGenerator {
        private var index = 0

        override fun newSessionId(): MeditationSessionId =
            MeditationSessionId("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee")

        override fun newAssessmentId(): SessionAssessmentId =
            ids.getOrElse(index++) { SessionAssessmentId("ffffffff-ffff-4fff-8fff-ffffffffffff") }
    }

    private companion object {
        const val WaitTimeoutMillis = 15_000L
    }
}
