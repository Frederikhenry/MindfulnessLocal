package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.feature.history.SessionHistoryViewModel
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailRoute
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailViewModel
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ManualSessionGuidedFlowE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d1-e2e-flow-test.db"
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz")
    private val now: Instant = Instant.parse("2026-08-01T14:00:00Z") // 10:00 America/La_Paz
    private val sessionId = MeditationSessionId("12345678-1234-4234-8234-1234567890ab")

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun quickRegistrationSavesFromCompactDarkHomeWithLargeText() {
        val db = openDatabase()
        try {
            val container = AnclaDataContainer(db, Dispatchers.IO)
            val timeProvider = FixedTimeProvider(now)
            val useCases = AnclaUseCases(
                meditationRepository = container.meditationRepository,
                catalogRepository = container.catalogRepository,
                tagRepository = container.tagRepository,
                timeProvider = timeProvider,
            )
            val manualVm = createManualViewModel(useCases, timeProvider, sessionId)
            val techniqueVm = createTechniqueViewModel(useCases)
            composeRule.runOnUiThread { manualVm.onDismissWelcomeClicked() }
            composeRule.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                    AnclaTheme(darkTheme = true) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 360.dp).testTag("compact-home-viewport")) {
                                ManualSessionRoute(viewModel = manualVm, techniqueCatalogViewModel = techniqueVm)
                            }
                        }
                    }
                }
            }
            runBlocking {
                withTimeout(10_000) { manualVm.uiState.first { !it.isLoading } }
            }
            composeRule.waitForIdle()

            val heading = composeRule.onNodeWithText("Registrar sesión").getUnclippedBoundsInRoot()
            val duration = composeRule.onNodeWithTag("duration-field")
            val save = composeRule.onNodeWithTag("save-session-button")
            assertTrue(heading.top < duration.getUnclippedBoundsInRoot().top)
            assertTrue(duration.getUnclippedBoundsInRoot().top < save.getUnclippedBoundsInRoot().top)

            val start = SystemClock.elapsedRealtime()
            duration.performScrollTo()
            val lastPresetMinutes = manualVm.uiState.value.commonDurations.last()
            val preset = composeRule.onNodeWithContentDescription("Duración predeterminada $lastPresetMinutes minutos")
            val viewport = composeRule.onNodeWithTag("compact-home-viewport").getUnclippedBoundsInRoot()
            val presetBounds = preset.getUnclippedBoundsInRoot()
            assertTrue(presetBounds.left >= viewport.left && presetBounds.right <= viewport.right)
            preset.assertIsDisplayed().performClick().assertIsSelected()
            save.performScrollTo().assertIsDisplayed().performClick()

            val sessions = runBlocking {
                withTimeout(10_000) { useCases.observeActiveSessions().first { it.isNotEmpty() } }
            }
            val elapsedMs = SystemClock.elapsedRealtime() - start
            val session = sessions.single()
            assertEquals(sessionId, session.id)
            assertEquals(lastPresetMinutes * 60L, session.actualDurationSeconds)
            assertEquals(null, session.techniqueId)
            Log.i("AnclaQuickUx", "width=360dp font=150% taps=2 verticalReveals=2 horizontalReveals=0 elapsedMs=$elapsedMs")
        } finally {
            db.close()
        }
    }

    @Test
    fun guidedValidationScrollsFocusesAdvancesNextErrorPersistsAcrossReopenAndEditsDateTimeInDetail() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val timeProvider = FixedTimeProvider(now)
        val useCases = AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = timeProvider,
        )
        val manualVm = createManualViewModel(useCases, timeProvider, sessionId)
        val techniqueVm = createTechniqueViewModel(useCases)

        var activeDetailVm by mutableStateOf<SessionDetailViewModel?>(null)
        var keyboardShowCalls = 0

        composeRule.setContent {
            val systemKeyboard = LocalSoftwareKeyboardController.current
            val trackingKeyboard = object : SoftwareKeyboardController {
                override fun show() {
                    keyboardShowCalls++
                    systemKeyboard?.show()
                }

                override fun hide() {
                    systemKeyboard?.hide()
                }
            }
            CompositionLocalProvider(LocalSoftwareKeyboardController provides trackingKeyboard) {
                AnclaTheme {
                    val detail = activeDetailVm
                    if (detail == null) {
                        ManualSessionRoute(
                            viewModel = manualVm,
                            techniqueCatalogViewModel = techniqueVm,
                        )
                    } else {
                        SessionDetailRoute(
                            viewModel = detail,
                            onNavigateBack = {},
                            onMovedToTrash = {},
                        )
                    }
                }
            }
        }

        // Wait until observation catalog finishes seeding & loading
        runBlocking {
            withTimeout(10_000) {
                manualVm.uiState.first { !it.isLoading && it.observationOptions.isNotEmpty() }
            }
        }
        composeRule.waitForIdle()

        // Switch to Detailed mode and test mode switch preservation
        composeRule.onNodeWithContentDescription("Modo detallado con reflexión").performClick()
        composeRule.waitForIdle()

        // Select persistent structured observations + detail text + gratitude + multiline note (>500 chars initially)
        composeRule.onNodeWithContentDescription("Respiracion profunda, Calma").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Calma, Calma").performScrollTo().performClick()
        composeRule.onNodeWithText("Detalle breve sobre Calma (opcional)")
            .performScrollTo()
        composeRule.onNodeWithText("Detalle breve sobre Calma (opcional)")
            .performTextReplacement("Pecho suelto\nSin tension")

        composeRule.onNodeWithTag("gratitude-field").performScrollTo()
        composeRule.onNodeWithTag("gratitude-field").performTextInput("Pausa de la mañana\nGracias")

        // Verify multiline newline entry does not submit, then exceed 500 chars to test Section C validation
        composeRule.onNodeWithTag("note-field").performScrollTo()
        composeRule.onNodeWithTag("note-field").performTextInput("Primera línea\nSegunda")
        assertEquals("Primera línea\nSegunda", manualVm.uiState.value.note)
        val tooLongMultilineNote = "Primera línea válida\n" + "x".repeat(490)
        composeRule.onNodeWithTag("note-field").performTextReplacement(tooLongMultilineNote)

        // Verify Quick <-> Detailed preserves all structured and text inputs
        composeRule.onNodeWithContentDescription("Modo rápido de registro").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Modo detallado con reflexión").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Choose DATE_TIME mode with invalid start time and leave duration blank
        composeRule.onNodeWithText("No recuerdo la hora").performScrollTo().performClick()
        composeRule.onNodeWithText("Elegir fecha y hora").performClick()
        composeRule.onNodeWithTag("start-time-field").performScrollTo().performTextReplacement("99:99")

        // Collapse both Section A and Section C before clicking Save
        composeRule.onNodeWithTag("before-section-header").performScrollTo().performClick()
        composeRule.onNodeWithTag("after-section-header").performScrollTo().performClick()

        // Scroll to Save button (fields above are now offscreen & collapsed) and press Save
        keyboardShowCalls = 0
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Assert banner visible, Section A opened, start-time scrolled into view + focused + keyboard show requested + inline error shown
        composeRule.onNodeWithTag("validation-summary-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("start-time-field").assertIsDisplayed()
        composeRule.onNodeWithTag("start-time-field").assertIsFocused()
        assertTrue(keyboardShowCalls >= 1)
        composeRule.onNodeWithText("Usá formato HH:mm válido, por ejemplo 07:30.").assertIsDisplayed()

        // Fix first error (start time) and tap Save again -> next error (duration) gets attention
        composeRule.onNodeWithTag("start-time-field").performTextReplacement("07:30")
        val showsAfterStartTime = keyboardShowCalls
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duration-field").assertIsDisplayed()
        composeRule.onNodeWithTag("duration-field").assertIsFocused()
        assertTrue(keyboardShowCalls > showsAfterStartTime)
        composeRule.onNodeWithText("Ingresá una duración en minutos.").assertIsDisplayed()

        // Fix duration using 1-tap preset chip -> tap Save again -> Section C auto-opens for Note error
        composeRule.onNodeWithContentDescription("Duración predeterminada 10 minutos").performScrollTo().performClick()
        val showsAfterDuration = keyboardShowCalls
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("note-field").assertIsDisplayed()
        composeRule.onNodeWithTag("note-field").assertIsFocused()
        assertTrue(keyboardShowCalls > showsAfterDuration)
        composeRule.onNodeWithText("La nota puede tener hasta 500 caracteres.").assertIsDisplayed()

        // Fix note to valid multiline text (Enter/newline does not auto-submit) and Save
        composeRule.onNodeWithTag("note-field").performScrollTo().performTextReplacement("Primera línea\nSegunda línea con tilde")
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()

        runBlocking {
            withTimeout(10_000) {
                manualVm.uiState.first { it.userMessage == "Sesión guardada" }
            }
        }
        composeRule.waitForIdle()
        db.close()

        // Reopen database & verify History, Detail UI (observations + time + gratitude + note), and DATE_TIME editing
        val reopenedDb = openDatabase()
        val reopenedContainer = AnclaDataContainer(reopenedDb, Dispatchers.IO)
        val reopenedUseCases = AnclaUseCases(
            meditationRepository = reopenedContainer.meditationRepository,
            catalogRepository = reopenedContainer.catalogRepository,
            tagRepository = reopenedContainer.tagRepository,
            timeProvider = timeProvider,
        )

        val historyVm = SessionHistoryViewModel(
            observeSessionHistory = reopenedUseCases.observeSessionHistory,
            observeAllTechniques = reopenedUseCases.observeAllTechniques,
            workDispatcher = Dispatchers.IO,
        )
        runBlocking {
            withTimeout(10_000) {
                historyVm.uiState.first { !it.isLoading && it.items.any { item -> item.id == sessionId } }
            }
        }
        val historyItem = historyVm.uiState.value.items.first { it.id == sessionId }
        assertEquals("07:30", historyItem.timeText)
        assertEquals("10 min", historyItem.durationText)
        assertEquals("Primera línea\nSegunda línea con tilde", historyItem.notePreview)

        val detailVm = SessionDetailViewModel(
            sessionId = sessionId.value,
            observeSession = reopenedUseCases.observeSession,
            observeAllTechniques = reopenedUseCases.observeAllTechniques,
            updateSession = reopenedUseCases.updateSession,
            moveSessionToTrash = reopenedUseCases.moveSessionToTrash,
            saveAssessment = reopenedUseCases.saveAssessment,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator.Random,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = reopenedUseCases.observeObservationCatalog,
        )
        runBlocking {
            withTimeout(10_000) {
                detailVm.uiState.first { !it.isLoading && it.detail != null && it.detail!!.observations.isNotEmpty() }
            }
        }
        activeDetailVm = detailVm
        composeRule.waitForIdle()

        // Verify SessionDetailScreen Compose UI renders full structured observations, gratitude, time, and multiline note
        composeRule.onNodeWithText("07:30").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reflexión (2)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sensaciones corporales: Calma").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pecho suelto\nSin tension").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Respiracion: Respiracion profunda").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pausa de la mañana\nGracias").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Primera línea\nSegunda línea con tilde").performScrollTo().assertIsDisplayed()

        // Edit DATE_TIME session date, duration & gratitude through DetailViewModel cleanly
        detailVm.onEditClicked()
        detailVm.onDateChanged(LocalDate.parse("2026-07-31"))
        detailVm.onDurationChanged("25")
        detailVm.onGratitudeChanged("Pausa agradecida editada")
        detailVm.onSaveClicked()
        runBlocking {
            withTimeout(10_000) {
                detailVm.uiState.first { it.userMessage == "Cambios guardados" }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("31/07/2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("25 min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pausa agradecida editada").performScrollTo().assertIsDisplayed()

        val editedSnapshot = runBlocking {
            assertIs<DataResult.Success<SessionSnapshot>>(reopenedUseCases.getSession(sessionId)).value
        }
        assertEquals(LocalDate.parse("2026-07-31"), editedSnapshot.session.localDate)
        assertEquals(1500L, editedSnapshot.session.actualDurationSeconds)
        assertEquals("Pausa agradecida editada", editedSnapshot.session.gratitudeText)
        assertEquals(TimePrecision.DATE_TIME, editedSnapshot.session.timePrecision)
        reopenedDb.close()
    }

    @Test
    fun persistenceFailurePreservesFormAndRetrySavesSingleSessionWithoutDuplicates() {
        val db = openDatabase()
        val container = AnclaDataContainer(db, Dispatchers.IO)
        val flakyRepo = FlakyOnceMeditationRepository(container.meditationRepository)
        val timeProvider = FixedTimeProvider(now)
        val useCases = AnclaUseCases(
            meditationRepository = flakyRepo,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = timeProvider,
        )
        val manualVm = createManualViewModel(useCases, timeProvider, sessionId)
        val techniqueVm = createTechniqueViewModel(useCases)

        composeRule.setContent {
            AnclaTheme {
                ManualSessionRoute(
                    viewModel = manualVm,
                    techniqueCatalogViewModel = techniqueVm,
                )
            }
        }
        runBlocking {
            withTimeout(10_000) { manualVm.uiState.first { !it.isLoading } }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Duración predeterminada 10 minutos").performScrollTo().performClick()
        composeRule.onNodeWithTag("note-field").performTextInput("Línea guardada\nTras reintento")
        composeRule.onNodeWithTag("save-session-button").performScrollTo()
        composeRule.onNodeWithTag("save-session-button").performClick()

        runBlocking {
            withTimeout(10_000) {
                manualVm.uiState.first { it.saveError == "No se pudo guardar en el dispositivo." }
            }
        }
        // Data intact after failure
        assertEquals("10", manualVm.uiState.value.durationMinutes)
        assertEquals("Línea guardada\nTras reintento", manualVm.uiState.value.note)

        // Retry succeeds cleanly with 1 row in DB
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()
        runBlocking {
            withTimeout(10_000) {
                manualVm.uiState.first { it.userMessage == "Sesión guardada" }
            }
        }
        val count = runBlocking {
            assertIs<DataResult.Success<Int>>(flakyRepo.countActive()).value
        }
        assertEquals(1, count)
        db.close()
    }

    private fun openDatabase(): AnclaDatabase =
        Room.databaseBuilder(context, AnclaDatabase::class.java, databaseName).build()

    private fun createManualViewModel(
        useCases: AnclaUseCases,
        timeProvider: TimeProvider,
        id: MeditationSessionId,
    ): ManualSessionViewModel =
        ManualSessionViewModel(
            createSession = useCases.createSession,
            observeActiveSessions = useCases.observeActiveSessions,
            observeCatalogItems = useCases.observeCatalogItems,
            timeProvider = timeProvider,
            uuidGenerator = UuidGenerator { id },
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = useCases.observeObservationCatalog,
            ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
            createCustomObservationOption = useCases.createCustomObservationOption,
        )

    private fun createTechniqueViewModel(useCases: AnclaUseCases): TechniqueCatalogViewModel =
        TechniqueCatalogViewModel(
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            observeAllTechniques = useCases.observeAllTechniques,
            createTechnique = useCases.createTechnique,
            renameTechnique = useCases.renameTechnique,
            setTechniqueActive = useCases.setTechniqueActive,
            timeProvider = FixedTimeProvider(now),
            uuidGenerator = UuidGenerator.Random,
            workDispatcher = Dispatchers.IO,
        )

    private class FixedTimeProvider(private val instant: Instant) : TimeProvider {
        override fun now(): Instant = instant
    }

    private class FlakyOnceMeditationRepository(
        private val delegate: MeditationRepository,
    ) : MeditationRepository by delegate {
        private var failedOnce = false
        override suspend fun createSessionAggregate(aggregate: CreateSessionAggregate): DataResult<SessionSnapshot> {
            if (!failedOnce) {
                failedOnce = true
                return DataResult.Failure(DataError.StorageFailure("createSessionAggregate", "MeditationSession", "synthetic"))
            }
            return delegate.createSessionAggregate(aggregate)
        }
    }
}
