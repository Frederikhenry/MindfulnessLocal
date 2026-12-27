package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.MoveSessionToTrashUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.UpdateSessionUseCase
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessionDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now: Instant = Instant.parse("2026-08-01T12:00:00Z")
    private val updatedNow: Instant = Instant.parse("2026-08-01T12:30:00Z")
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val generatedAssessmentId = SessionAssessmentId("33333333-3333-4333-8333-333333333333")
    private val activeTechniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val inactiveTechniqueId = CatalogItemId("22222222-2222-4222-8222-222222222222")

    @Test
    fun loadsReadOnlyDetailAndIncludesCurrentInactiveTechniqueOption() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(
            session = session(techniqueId = inactiveTechniqueId),
            techniques = listOf(
                technique(activeTechniqueId, "Respiración activa", active = true),
                technique(inactiveTechniqueId, "Respiración antigua", active = false),
            ),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertEquals("01/08/2026", state.detail?.dateText)
        assertEquals("10 min", state.detail?.durationText)
        assertEquals("Respiración antigua (Inactiva)", state.detail?.techniqueText)
        assertEquals(listOf(null, activeTechniqueId, inactiveTechniqueId), state.techniqueOptions.map { it.id })
    }

    @Test
    fun savesEditableFieldsAndPreservesImmutableSessionData() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(techniqueId = activeTechniqueId), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(
            meditationRepository = meditationRepository,
            techniques = listOf(technique(activeTechniqueId, "Respiración activa")),
        )
        advanceUntilIdle()

        viewModel.onEditClicked()
        viewModel.onDateChanged(LocalDate.parse("2026-07-31"))
        viewModel.onDurationChanged("25")
        viewModel.onTechniqueChanged(null)
        viewModel.onNoteChanged("  Nota editada  ")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value.session
        assertEquals(LocalDate.parse("2026-07-31"), stored.localDate)
        assertEquals(1500, stored.actualDurationSeconds)
        assertNull(stored.techniqueId)
        assertEquals("Nota editada", stored.shortNote)
        assertEquals(updatedNow, stored.updatedAt)
        assertEquals(TimePrecision.DATE_ONLY, stored.timePrecision)
        assertEquals(SessionStatus.COMPLETED, stored.status)
        assertEquals(RecordSource.MANUAL, stored.source)
        assertEquals("source-ref", stored.sourceReference)
        assertEquals(now, stored.createdAt)
        assertEquals("Cambios guardados", viewModel.uiState.value.userMessage)
    }

    @Test
    fun validatesFutureDateDurationTechniqueAndNoteBeforeSaving() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(
            session = session(techniqueId = activeTechniqueId),
            techniques = listOf(technique(activeTechniqueId, "Respiración activa")),
        )
        advanceUntilIdle()

        viewModel.onEditClicked()
        viewModel.onDateChanged(LocalDate.parse("2026-08-02"))
        viewModel.onDurationChanged("0")
        viewModel.onTechniqueChanged("not-a-uuid")
        viewModel.onNoteChanged("n".repeat(501))
        viewModel.onSaveClicked()

        val state = viewModel.uiState.value
        assertEquals("La fecha no puede ser futura.", state.dateError)
        assertEquals("Usa minutos enteros entre 1 y 1440.", state.durationError)
        assertEquals("Selecciona una técnica disponible.", state.techniqueError)
        assertEquals("La nota puede tener hasta 500 caracteres.", state.noteError)
    }

    @Test
    fun movingToTrashUsesUseCaseAndRequestsHomeNavigation() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onMoveToTrashClicked()
        viewModel.onConfirmMoveToTrash()
        advanceUntilIdle()

        assertEquals("Sesión movida a la papelera", viewModel.uiState.value.navigateHomeMessage)
        assertEquals(1, meditationRepository.moveToTrashCalls.size)
        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value.session
        assertEquals(SessionStatus.DELETED, stored.status)
        assertEquals(updatedNow, stored.deletedAt)
    }

    @Test
    fun loadsBeforeAndAfterAssessmentsFromSessionSnapshot() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(
            assessments = listOf(
                assessment(AssessmentMoment.BEFORE, mood = 0, stress = null, focus = 10),
                assessment(AssessmentMoment.AFTER, mood = 8, stress = 2, focus = null),
            ),
        )
        advanceUntilIdle()

        val assessments = viewModel.uiState.value.assessments

        assertEquals(listOf(AssessmentMoment.BEFORE, AssessmentMoment.AFTER), assessments.map { it.moment })
        assertEquals("Editar evaluacion", assessments.first().actionText)
        assertEquals("0", assessments.first().values.first { it.field == SessionAssessmentField.MOOD }.valueText)
        assertEquals("Sin registrar", assessments.first().values.first { it.field == SessionAssessmentField.STRESS }.valueText)
        assertEquals("10", assessments.first().values.first { it.field == SessionAssessmentField.FOCUS }.valueText)
    }

    @Test
    fun createsNewAssessmentOnlyWhenAtLeastOneValueIsRegistered() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(), emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onAddAssessmentClicked(AssessmentMoment.BEFORE)
        viewModel.onSaveAssessmentClicked()
        assertEquals("Registra al menos un valor para guardar la evaluacion.", viewModel.uiState.value.assessmentEditor?.error)
        assertFalse(meditationRepository.calls.any { it.startsWith("saveAssessment:") })

        viewModel.onAssessmentScoreChanged(SessionAssessmentField.MOOD, 0)
        viewModel.onAssessmentScoreChanged(SessionAssessmentField.FOCUS, 10)
        viewModel.onSaveAssessmentClicked()
        advanceUntilIdle()

        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value
        val before = stored.assessments.single()
        assertEquals(generatedAssessmentId, before.id)
        assertEquals(sessionId, before.sessionId)
        assertEquals(AssessmentMoment.BEFORE, before.moment)
        assertEquals(0, before.moodScore)
        assertNull(before.stressScore)
        assertEquals(10, before.focusScore)
        assertEquals(updatedNow, before.createdAt)
        assertEquals(updatedNow, before.updatedAt)
        assertEquals("Evaluacion antes de la sesion guardada", viewModel.uiState.value.userMessage)
    }

    @Test
    fun editsExistingAssessmentPreservingIdentityAndCreatedAt() = runTest(mainDispatcherRule.dispatcher) {
        val existing = assessment(AssessmentMoment.AFTER, mood = 5, stress = 3, focus = null)
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(), listOf(existing), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onEditAssessmentClicked(AssessmentMoment.AFTER)
        viewModel.onAssessmentScoreChanged(SessionAssessmentField.STRESS, null)
        viewModel.onAssessmentScoreChanged(SessionAssessmentField.FOCUS, 0)
        viewModel.onSaveAssessmentClicked()
        advanceUntilIdle()

        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value
            .assessments.single()
        assertEquals(existing.id, stored.id)
        assertEquals(existing.createdAt, stored.createdAt)
        assertEquals(updatedNow, stored.updatedAt)
        assertEquals(5, stored.moodScore)
        assertNull(stored.stressScore)
        assertEquals(0, stored.focusScore)
        assertEquals("Evaluacion despues de la sesion guardada", viewModel.uiState.value.userMessage)
    }

    @Test
    fun assessmentSaveErrorsRemainInEditor() = runTest(mainDispatcherRule.dispatcher) {
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session(), emptyList(), emptyList(), emptyList())),
        )
        meditationRepository.failWith(
            "saveAssessment",
            DataError.StorageFailure("saveAssessment", "SessionAssessment", "synthetic"),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        viewModel.onAddAssessmentClicked(AssessmentMoment.BEFORE)
        viewModel.onAssessmentScoreChanged(SessionAssessmentField.MOOD, 1)
        viewModel.onSaveAssessmentClicked()
        advanceUntilIdle()

        val editor = requireNotNull(viewModel.uiState.value.assessmentEditor)
        assertFalse(editor.isSaving)
        assertEquals("No se pudo guardar la evaluacion en el dispositivo.", editor.error)
    }

    @Test
    fun deletedSessionDoesNotOpenAssessmentEditor() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel(session = session().copy(status = SessionStatus.DELETED, deletedAt = updatedNow))
        advanceUntilIdle()

        viewModel.onAddAssessmentClicked(AssessmentMoment.BEFORE)

        assertNull(viewModel.uiState.value.assessmentEditor)
        assertEquals("La sesion ya no esta disponible.", viewModel.uiState.value.mutationError)
        assertFalse(viewModel.uiState.value.assessments.first().canEdit)
    }

    @Test
    fun editingDateAndDurationOnDateTimeSessionRecomputesStartedAndEndedAtSafely() = runTest(mainDispatcherRule.dispatcher) {
        // now = 2026-08-01T12:00:00Z = 08:00 America/La_Paz; updatedNow = 12:30:00Z = 08:30 America/La_Paz
        val started = Instant.parse("2026-08-01T11:30:00Z") // 07:30 La Paz
        val dateTimeSession = session().copy(
            timePrecision = TimePrecision.DATE_TIME,
            startedAt = started,
            endedAt = started.plusSeconds(600),
        )
        val meditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(dateTimeSession, emptyList(), emptyList(), emptyList())),
        )
        val viewModel = createViewModel(meditationRepository = meditationRepository)
        advanceUntilIdle()

        assertEquals("07:30", viewModel.uiState.value.detail?.timeText)

        viewModel.onEditClicked()
        viewModel.onDateChanged(LocalDate.parse("2026-07-30"))
        viewModel.onDurationChanged("20")
        viewModel.onGratitudeChanged("Gracias por la calma")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.dateError)
        assertNull(viewModel.uiState.value.durationError)
        assertEquals("Cambios guardados", viewModel.uiState.value.userMessage)
        val stored = assertIs<DataResult.Success<SessionSnapshot>>(meditationRepository.getSession(sessionId)).value.session
        assertEquals(LocalDate.parse("2026-07-30"), stored.localDate)
        assertEquals(1200L, stored.actualDurationSeconds)
        assertEquals("Gracias por la calma", stored.gratitudeText)
        assertEquals(LocalDate.parse("2026-07-30"), stored.startedAt?.atZone(zoneId)?.toLocalDate())
        assertEquals(started.atZone(zoneId).toLocalTime(), stored.startedAt?.atZone(zoneId)?.toLocalTime())
        assertEquals(stored.startedAt?.plusSeconds(1200L), stored.endedAt)
    }

    @Test
    fun editingDateTimeSessionDurationIntoFutureIsRejectedBeforeSaving() = runTest(mainDispatcherRule.dispatcher) {
        // updatedNow is 08:30 America/La_Paz; session starts at 08:15 La Paz -> 20 min = 08:35 (future)
        val started = Instant.parse("2026-08-01T12:15:00Z")
        val dateTimeSession = session().copy(
            timePrecision = TimePrecision.DATE_TIME,
            startedAt = started,
            endedAt = started.plusSeconds(300),
            actualDurationSeconds = 300,
        )
        val viewModel = createViewModel(session = dateTimeSession)
        advanceUntilIdle()

        viewModel.onEditClicked()
        viewModel.onDurationChanged("20")
        viewModel.onSaveClicked()

        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals("Con la hora guardada, esta duración terminaría en el futuro.", viewModel.uiState.value.durationError)
    }

    @Test
    fun editingGratitudeTriggersDiscardPromptAndCancelEditRestoresPersistedGratitude() = runTest(mainDispatcherRule.dispatcher) {
        val sessionWithGratitude = session().copy(gratitudeText = "Agradecimiento inicial")
        val viewModel = createViewModel(session = sessionWithGratitude)
        advanceUntilIdle()

        viewModel.onEditClicked()
        viewModel.onGratitudeChanged("Nuevo texto sin guardar")
        assertFalse(viewModel.onBackRequested())
        assertTrue(viewModel.uiState.value.showDiscardChangesConfirmation)

        viewModel.onDiscardChanges()
        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals("Agradecimiento inicial", viewModel.uiState.value.editGratitudeText)
    }

    @Test
    fun resolvesStructuredAndFallbackObservationsInSessionDetail() = runTest(mainDispatcherRule.dispatcher) {
        val catalogRepo = FakeCatalogRepository()
        EnsureDefaultObservationCatalogUseCase(catalogRepo, FixedTimeProvider(now)).invoke()
        val calmItem = catalogRepo.findByCanonicalKey(CatalogCategory.BODY_SENSATION, "system.observation.body_sensation.calm")
        val catalogId = assertIs<DataResult.Success<CatalogItem>>(calmItem).value.id

        val obs1 = SessionObservation(
            id = SessionObservationId("99999999-9999-4999-8999-999999999991"),
            sessionId = sessionId,
            category = ObservationCategory.BODY_SENSATION,
            catalogItemId = catalogId,
            rawText = "En hombros y cuello",
            isPrimary = false,
            intensity = null,
            source = ObservationSource.MIXED,
            createdAt = now,
        )
        val viewModel = SessionDetailViewModel(
            sessionId = sessionId.value,
            observeSession = ObserveSessionUseCase(
                FakeMeditationRepository(listOf(SessionSnapshot(session(), emptyList(), listOf(obs1), emptyList()))),
            ),
            observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
            updateSession = UpdateSessionUseCase(FakeMeditationRepository()),
            moveSessionToTrash = MoveSessionToTrashUseCase(FakeMeditationRepository(), FixedTimeProvider(updatedNow)),
            saveAssessment = SaveAssessmentUseCase(FakeMeditationRepository()),
            timeProvider = FixedTimeProvider(updatedNow),
            uuidGenerator = fixedUuidGenerator(),
            zoneId = zoneId,
            workDispatcher = mainDispatcherRule.dispatcher,
            observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
        )
        advanceUntilIdle()

        val detail = requireNotNull(viewModel.uiState.value.detail)
        assertEquals(1, detail.observationCount)
        assertEquals(1, detail.observations.size)
        assertEquals("Sensaciones corporales", detail.observations.single().categoryTitle)
        assertEquals("Calma", detail.observations.single().label)
        assertEquals("En hombros y cuello", detail.observations.single().rawText)
        assertEquals("system.observation.body_sensation.calm", detail.observations.single().canonicalKey)
    }

    private fun createViewModel(
        session: MeditationSession = session(),
        assessments: List<SessionAssessment> = emptyList(),
        techniques: List<CatalogItem> = emptyList(),
        meditationRepository: FakeMeditationRepository = FakeMeditationRepository(
            listOf(SessionSnapshot(session, assessments, emptyList(), emptyList())),
        ),
        uuidGenerator: UuidGenerator = fixedUuidGenerator(),
    ): SessionDetailViewModel =
        SessionDetailViewModel(
            sessionId = sessionId.value,
            observeSession = ObserveSessionUseCase(meditationRepository),
            observeAllTechniques = ObserveAllTechniquesUseCase(FakeCatalogRepository(techniques)),
            updateSession = UpdateSessionUseCase(meditationRepository),
            moveSessionToTrash = MoveSessionToTrashUseCase(meditationRepository, FixedTimeProvider(updatedNow)),
            saveAssessment = SaveAssessmentUseCase(meditationRepository),
            timeProvider = FixedTimeProvider(updatedNow),
            uuidGenerator = uuidGenerator,
            zoneId = zoneId,
            workDispatcher = mainDispatcherRule.dispatcher,
        )

    private fun session(
        techniqueId: CatalogItemId? = null,
        actualDurationSeconds: Long = 600,
    ): MeditationSession = MeditationSession(
        id = sessionId,
        localDate = LocalDate.parse("2026-08-01"),
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = actualDurationSeconds,
        techniqueId = techniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = "Nota inicial",
        gratitudeText = null,
        source = RecordSource.MANUAL,
        sourceReference = "source-ref",
        createdAt = now,
        updatedAt = now,
        deletedAt = null,
    )

    private fun technique(
        id: CatalogItemId,
        name: String,
        active: Boolean = true,
    ): CatalogItem = CatalogItem(
        id = id,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_${id.value.take(8)}",
        displayName = name,
        description = "Synthetic D3 technique.",
        isSystem = true,
        isActive = active,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )

    private fun assessment(
        moment: AssessmentMoment,
        mood: Int?,
        stress: Int?,
        focus: Int?,
    ): SessionAssessment = SessionAssessment(
        id = when (moment) {
            AssessmentMoment.BEFORE -> SessionAssessmentId("55555555-5555-4555-8555-555555555555")
            AssessmentMoment.AFTER -> SessionAssessmentId("66666666-6666-4666-8666-666666666666")
        },
        sessionId = sessionId,
        moment = moment,
        moodScore = mood,
        stressScore = stress,
        anxietyScore = null,
        energyScore = null,
        mentalNoiseScore = null,
        focusScore = focus,
        createdAt = now,
        updatedAt = now,
    )

    private fun fixedUuidGenerator(): UuidGenerator =
        object : UuidGenerator {
            override fun newSessionId(): MeditationSessionId = sessionId
            override fun newAssessmentId(): SessionAssessmentId = generatedAssessmentId
        }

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
