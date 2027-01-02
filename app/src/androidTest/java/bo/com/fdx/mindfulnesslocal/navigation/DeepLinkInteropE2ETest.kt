package bo.com.fdx.mindfulnesslocal.navigation

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.AnclaUseCases
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionPresentationMode
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionRoute
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.NoOpAdaptiveUxPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.NoOpManualSessionDraftStore
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogViewModel
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DeepLinkInteropE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "ancla-deeplink-e2e-test.db"
    private lateinit var database: AnclaDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        database = AnclaDatabase.build(context, dbName)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun externalPrefillResolvesTechniqueDurationAndSavesOneSession() {
        val zoneId = ZoneId.of("America/La_Paz")
        val timeProvider = object : TimeProvider {
            override fun now(): Instant = Instant.parse("2027-01-02T14:00:00Z")
        }
        val container = AnclaDataContainer(
            database = database,
            ioDispatcher = Dispatchers.IO,
        )
        val useCases = AnclaUseCases(
            meditationRepository = container.meditationRepository,
            catalogRepository = container.catalogRepository,
            tagRepository = container.tagRepository,
            timeProvider = timeProvider,
        )
        runBlocking {
            withContext(Dispatchers.IO) {
                useCases.ensureDefaultTechniques()
                useCases.ensureDefaultObservationCatalog()
            }
        }

        val idGen = UuidGenerator.Random

        val manualVm = ManualSessionViewModel(
            createSession = useCases.createSession,
            observeActiveSessions = useCases.observeActiveSessions,
            observeCatalogItems = useCases.observeCatalogItems,
            timeProvider = timeProvider,
            uuidGenerator = idGen,
            zoneId = zoneId,
            workDispatcher = Dispatchers.IO,
            observeObservationCatalog = useCases.observeObservationCatalog,
            ensureDefaultObservationCatalog = useCases.ensureDefaultObservationCatalog,
            createCustomObservationOption = useCases.createCustomObservationOption,
            listObservationsForSessions = useCases.listObservationsForSessions,
            draftStore = NoOpManualSessionDraftStore,
            adaptivePreferencesStore = NoOpAdaptiveUxPreferencesStore,
            saveAssessment = useCases.saveAssessment,
        )
        val catalogVm = TechniqueCatalogViewModel(
            ensureDefaultTechniques = useCases.ensureDefaultTechniques,
            observeAllTechniques = useCases.observeAllTechniques,
            createTechnique = useCases.createTechnique,
            renameTechnique = useCases.renameTechnique,
            setTechniqueActive = useCases.setTechniqueActive,
            timeProvider = timeProvider,
            uuidGenerator = idGen,
            workDispatcher = Dispatchers.IO,
        )

        composeRule.waitUntil(timeoutMillis = 5_000) {
            !manualVm.uiState.value.isLoading && manualVm.uiState.value.availableTechniques.isNotEmpty()
        }

        val parsed = assertNotNull(
            AnclaDeepLinkParser.parse(
                "ancla://register?minutes=17&technique=respiracion&note=Post+Voz+Timer&gratitude=Calma+real&source=VozTimer",
            ),
        ) as AnclaExternalRoute.RegisterSessionPrefill

        composeRule.runOnIdle {
            manualVm.applyExternalPrefill(
                durationMinutes = parsed.durationMinutes,
                techniqueQuery = parsed.techniqueQuery,
                shortNote = parsed.shortNote,
                gratitudeText = parsed.gratitudeText,
                sourceLabel = parsed.sourceLabel,
            )
        }

        var savedCallback = false
        composeRule.setContent {
            AnclaTheme {
                ManualSessionRoute(
                    viewModel = manualVm,
                    techniqueCatalogViewModel = catalogVm,
                    presentationMode = ManualSessionPresentationMode.REGISTER_ONLY,
                    onSessionSaved = { savedCallback = true },
                )
            }
        }

        composeRule.onNodeWithTag("external-prefill-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("duration-field").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("note-field").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Post Voz Timer").assertIsDisplayed()
        composeRule.onNodeWithTag("save-session-button").performScrollTo().performClick()

        val diagnostic = {
            val s = manualVm.uiState.value
            "savedCallback=$savedCallback isSaving=${s.isSaving} msg=${s.userMessage} " +
                "summary=${s.validationSummaryMessage} saveErr=${s.saveError} " +
                "dur=${s.durationMinutes} durErr=${s.durationError} timeMode=${s.timeMode} timeErr=${s.timeError}"
        }
        runCatching {
            composeRule.waitUntil(timeoutMillis = 8_000) { savedCallback }
        }.onFailure { err ->
            val count = runBlocking { withContext(Dispatchers.IO) { database.meditationSessionDao().listAll().size } }
            throw AssertionError("Save timeout (${diagnostic()}, dbRows=$count)", err)
        }
        val rows = runBlocking { withContext(Dispatchers.IO) { database.meditationSessionDao().listAll() } }
        assertEquals(1, rows.size)
        assertEquals(17L * 60L, rows.single().actualDurationSeconds)
        assertEquals("Post Voz Timer", rows.single().shortNote)
        assertEquals("Calma real", rows.single().gratitudeText)
        assertTrue(rows.single().techniqueId != null)
    }
}
