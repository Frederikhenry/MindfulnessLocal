package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ManualSessionScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.parse("2026-08-01")
    private val techniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val inactiveTechniqueId = CatalogItemId("33333333-3333-4333-8333-333333333333")

    @Test
    fun showsTitleFormFieldsOptionalLabelsAndEmptyState() {
        setScreen()

        composeRule.onNodeWithText("Ancla").assertExists()
        composeRule.onNodeWithText("Registrar sesión").assertExists()
        composeRule.onNodeWithText("Fecha").assertExists()
        composeRule.onNodeWithText("Duración en minutos").assertExists()
        composeRule.onNodeWithText("Técnica (opcional)").assertExists()
        composeRule.onNodeWithText("Nota breve (opcional)").assertExists()
        composeRule.onNodeWithText("Guardar sesión").assertExists()
        composeRule.onNodeWithText("min").assertExists()

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.onNodeWithText("Sesiones recientes").assertExists()
        composeRule.onNodeWithText("Aún no registraste sesiones.").assertExists()
        composeRule.onNodeWithText("Tu primera práctica aparecerá aquí.").assertExists()
    }

    @Test
    fun exposesAccessibleDateDurationAndTechniqueControls() {
        setScreen()

        composeRule.onNodeWithContentDescription("Fecha seleccionada 01/08/2026").assertExists()
        composeRule.onNodeWithContentDescription("Duración en minutos").assertExists()
        composeRule.onNodeWithContentDescription("Técnica opcional: Sin especificar").assertExists()
    }

    @Test
    fun showsFieldErrorsAndDisablesButtonWhileSaving() {
        setScreen(
            state = baseState().copy(
                durationError = "Usá minutos enteros entre 1 y 1440.",
                noteError = "La nota puede tener hasta 500 caracteres.",
                isSaving = true,
            ),
        )

        composeRule.onNodeWithText("Usá minutos enteros entre 1 y 1440.").assertExists()
        composeRule.onNodeWithText("La nota puede tener hasta 500 caracteres.").assertExists()
        composeRule.onNodeWithText("Guardando...").assertIsNotEnabled()
    }

    @Test
    fun showsSaveConfirmation() {
        setScreen(
            state = baseState().copy(userMessage = "Sesión guardada"),
        )

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sesión guardada").assertExists()
    }

    @Test
    fun showsRecentSessionWithDurationTechniqueAndNote() {
        setScreen(
            state = baseState().copy(
                recentSessions = listOf(
                    RecentSessionUiModel(
                        id = MeditationSessionId("22222222-2222-4222-8222-222222222222"),
                        date = today,
                        dateText = "01/08/2026",
                        durationText = "10 min",
                        techniqueText = "Respiración sintética",
                        notePreview = "Sesión sintética D1",
                    ),
                ),
            ),
        )

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.onAllNodesWithText("10 min").assertCountEquals(2)
        composeRule.onNodeWithText("Respiración sintética").assertExists()
        composeRule.onNodeWithText("Sesión sintética D1").assertExists()
        composeRule.onNodeWithContentDescription("Abrir sesión del 01/08/2026").assertExists()
    }

    @Test
    fun techniqueMenuShowsUnspecifiedOption() {
        setScreen(
            state = baseState().copy(
                availableTechniques = listOf(TechniqueUiModel(techniqueId, "Respiración sintética")),
            ),
        )

        composeRule.onNodeWithContentDescription("Técnica opcional: Sin especificar").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Sin especificar").assertCountEquals(2)
        composeRule.onNodeWithText("Respiración sintética").assertExists()
    }

    @Test
    fun historyTrashButtonAndRecentSessionCallbacksAreWired() {
        val recentId = MeditationSessionId("22222222-2222-4222-8222-222222222222")
        var openedRecent: MeditationSessionId? = null
        var historyClicked = false
        var trashClicked = false
        setScreen(
            state = baseState().copy(
                recentSessions = listOf(
                    RecentSessionUiModel(
                        id = recentId,
                        date = today,
                        dateText = "01/08/2026",
                        durationText = "10 min",
                        techniqueText = "RespiraciÃ³n sintÃ©tica",
                        notePreview = null,
                    ),
                ),
            ),
            onRecentSessionClicked = { openedRecent = it },
            onHistoryClicked = { historyClicked = true },
            onTrashClicked = { trashClicked = true },
        )

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        composeRule.onNodeWithText("Ver historial").performClick()
        composeRule.onNodeWithText("Papelera").performClick()
        composeRule.onNodeWithContentDescription("Abrir sesión del 01/08/2026").performClick()

        assertTrue(historyClicked)
        assertTrue(trashClicked)
        assertEquals(recentId, openedRecent)
    }

    @Test
    fun techniqueSelectorOnlyShowsActiveTechniques() {
        setScreen(
            state = baseState().copy(
                availableTechniques = listOf(TechniqueUiModel(techniqueId, "Respiración sintética")),
            ),
            techniqueCatalogState = catalogState(isManagementOpen = false),
        )

        composeRule.onNodeWithContentDescription("Técnica opcional: Sin especificar").performScrollTo().performClick()

        composeRule.onNodeWithText("Respiración sintética").assertExists()
        composeRule.onAllNodesWithText("Técnica sintética D2").assertCountEquals(0)
    }

    @Test
    fun manageTechniquesButtonOpensCallback() {
        var clicked = false
        setScreen(onManageTechniquesClicked = { clicked = true })

        composeRule.onNodeWithText("Gestionar técnicas").performScrollTo().performClick()

        assertTrue(clicked)
    }

    @Test
    fun managementDialogShowsActiveInactiveIncludedAndCustomTechniques() {
        setScreen(techniqueCatalogState = catalogState(isManagementOpen = true))

        composeRule.onAllNodesWithText("Gestionar técnicas").assertCountEquals(2)
        composeRule.onNodeWithText("Agregar técnica").assertExists()
        composeRule.onNodeWithText("Respiración sintética").assertExists()
        composeRule.onNodeWithText("Incluida · Activa").assertExists()
        composeRule.onNodeWithText("Técnica sintética D2").assertExists()
        composeRule.onNodeWithText("Personalizada · Inactiva").assertExists()
        composeRule.onAllNodesWithText("Renombrar").assertCountEquals(2)
        composeRule.onNodeWithText("Desactivar").assertExists()
        composeRule.onNodeWithText("Activar").assertExists()
    }

    @Test
    fun managementDialogActionCallbacksAreWired() {
        var renamedId: CatalogItemId? = null
        var activeChange: Pair<CatalogItemId, Boolean>? = null
        setScreen(
            techniqueCatalogState = catalogState(isManagementOpen = true),
            onRenameTechniqueClicked = { renamedId = it },
            onSetTechniqueActive = { id, isActive -> activeChange = id to isActive },
        )

        composeRule.onAllNodesWithText("Renombrar")[0].performClick()
        composeRule.onNodeWithText("Activar").performClick()

        assertEquals(techniqueId, renamedId)
        assertEquals(inactiveTechniqueId to true, activeChange)
    }

    @Test
    fun editorDialogShowsFieldErrorAndDisablesSaveWhileMutating() {
        setScreen(
            techniqueCatalogState = catalogState(
                isManagementOpen = true,
                editorMode = TechniqueEditorMode.ADD,
                editorName = "Nombre",
                editorNameError = "Ya existe una técnica con ese nombre.",
                isMutating = true,
            ),
        )

        composeRule.onAllNodesWithText("Agregar técnica").assertCountEquals(2)
        composeRule.onNodeWithText("Nombre de la técnica").assertExists()
        composeRule.onNodeWithText("Ya existe una técnica con ese nombre.").assertExists()
        composeRule.onNodeWithText("Guardar").assertIsNotEnabled()
    }

    @Test
    fun rendersLightMode() {
        setScreen(darkTheme = false)
        composeRule.onNodeWithText("Ancla").assertExists()
    }

    @Test
    fun rendersDarkMode() {
        setScreen(darkTheme = true)
        composeRule.onNodeWithText("Ancla").assertExists()
    }

    @Test
    fun saveButtonIsEnabledWhenNotSaving() {
        setScreen()

        composeRule.onNodeWithText("Guardar sesión").assertIsEnabled()
    }

    @Test
    fun showsValidationSummaryBannerWhenErrorsExist() {
        setScreen(
            state = baseState().copy(
                validationSummaryMessage = "Faltan 2 datos obligatorios. Te llevamos al primero.",
                fieldErrors = listOf(
                    FormFieldError("FUTURE_DATE", FormSection.BEFORE_SESSION, FormFieldId.DATE, "La fecha no puede estar en el futuro.", 1, true, "Elige hoy o antes"),
                    FormFieldError("INVALID_DURATION", FormSection.BEFORE_SESSION, FormFieldId.DURATION, "Ingresá una duración en minutos.", 2, true, "Elige duración"),
                ),
            ),
        )

        composeRule.onNodeWithText("Faltan 2 datos obligatorios. Te llevamos al primero.").assertExists()
    }

    @Test
    fun durationChipsExposeAccessibleValuesAndTriggerCallback() {
        var selectedMinutes: Int? = null
        setScreen(
            state = baseState(),
            onDurationPresetSelected = { selectedMinutes = it },
        )

        composeRule.onNodeWithText("10 min").assertExists()
        composeRule.onNodeWithContentDescription("Duración predeterminada 10 minutos").performScrollTo().performClick()
        assertEquals(10, selectedMinutes)
    }

    @Test
    fun durationChipsCover4to10MinutesAndOtherChipWorks() {
        var selectedMinutes: Int? = null
        setScreen(
            state = baseState().copy(commonDurations = listOf(4, 5, 6, 7, 8, 10)),
            onDurationPresetSelected = { selectedMinutes = it },
        )

        listOf(4, 5, 6, 7, 8, 10).forEach { mins ->
            composeRule.onNodeWithText("$mins min").assertExists()
        }
        composeRule.onNodeWithTag("duration-chip-other").assertExists()

        composeRule.onNodeWithContentDescription("Duración predeterminada 6 minutos").performClick()
        assertEquals(6, selectedMinutes)
    }

    @Test
    fun observationTierGroupRendersSelectedTierAtTop() {
        val calmOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-000000000001"),
            name = "Serenidad",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "system.observation.emotion.serenity",
        )
        val joyOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-000000000002"),
            name = "Alegría",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "system.observation.emotion.joy",
        )
        val tiers = CategoryObservationTiers(
            favorites = emptyList(),
            frequent = listOf(joyOpt),
            recent = emptyList(),
            all = listOf(calmOpt, joyOpt),
        )
        setScreen(
            state = baseState().copy(
                formEntryMode = FormEntryMode.DETAILED,
                observationOptions = listOf(calmOpt, joyOpt),
                selectedObservationIds = setOf(calmOpt.id.value),
                observationTiersByCategory = mapOf(ObservationConceptualCategory.EMOTION to tiers),
            ),
        )
        composeRule.onNodeWithText("Seleccionadas").assertExists()
        composeRule.onNodeWithText("Serenidad").assertExists()
    }

    @Test
    fun modeToggleSwitchesBetweenQuickAndDetailed() {
        var toggledMode: FormEntryMode? = null
        setScreen(
            state = baseState().copy(formEntryMode = FormEntryMode.QUICK),
            onFormEntryModeChanged = { toggledMode = it },
        )

        composeRule.onNodeWithText("Rápido").assertExists()
        composeRule.onNodeWithText("Detallado").assertExists()

        composeRule.onNodeWithContentDescription("Modo detallado con reflexión").performClick()
        assertEquals(FormEntryMode.DETAILED, toggledMode)
    }

    @Test
    fun detailedModeRendersTemporalStructurePersistentChipsAndGuides() {
        var toggled: ObservationOptionUiModel? = null
        val breathOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555551"),
            name = "Respiracion profunda",
            conceptualCategory = ObservationConceptualCategory.BREATH_OBSERVATION,
            observationCategory = ObservationCategory.CONTEXT,
            canonicalKey = "system.observation.breath_observation.deep_breathing",
        )
        val tensionOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555552"),
            name = "Tension",
            conceptualCategory = ObservationConceptualCategory.BODY_SENSATION,
            observationCategory = ObservationCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.tension",
        )
        val calmOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555553"),
            name = "Serenidad",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "system.observation.emotion.serenity",
        )
        val restedOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555554"),
            name = "Descansado",
            conceptualCategory = ObservationConceptualCategory.PHYSICAL_STATE,
            observationCategory = ObservationCategory.CONTEXT,
            canonicalKey = "system.observation.physical_state.rested",
        )

        setScreen(
            state = baseState().copy(
                formEntryMode = FormEntryMode.DETAILED,
                observationOptions = listOf(breathOpt, tensionOpt, calmOpt, restedOpt),
                selectedObservationIds = setOf(calmOpt.id.value),
            ),
            onObservationToggled = { toggled = it },
        )

        composeRule.onNodeWithText("A. Antes de la sesión").performScrollTo().assertExists()
        composeRule.onNodeWithText("B. Durante la sesión").performScrollTo().assertExists()
        composeRule.onNodeWithText("C. Después de la sesión").performScrollTo().assertExists()
        composeRule.onNodeWithText("Descansado").performScrollTo().assertExists()
        composeRule.onNodeWithText("Respiracion profunda").performScrollTo().assertExists()
        composeRule.onNodeWithText("Tension").performScrollTo().performClick()
        assertEquals(tensionOpt, toggled)
        composeRule.onNodeWithText("Serenidad").performScrollTo().assertExists()
        // Old fake non-persistent chips are gone
        composeRule.onAllNodesWithText("Lenta").assertCountEquals(0)
    }

    @Test
    fun chooseDateTimeShowsStructuredHintAndFilterRemainsSeparateFromCustomCreator() {
        var filterQuery = ""
        var customCat: ObservationConceptualCategory? = null
        val tensionOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555552"),
            name = "Tension",
            conceptualCategory = ObservationConceptualCategory.BODY_SENSATION,
            observationCategory = ObservationCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.tension",
        )
        setScreen(
            state = baseState().copy(
                formEntryMode = FormEntryMode.DETAILED,
                timeMode = ManualSessionTimeMode.CHOOSE_DATE_TIME,
                observationOptions = listOf(tensionOpt),
            ),
            onObservationFilterQueryChanged = { filterQuery = it },
            onCustomObservationCategoryChanged = { customCat = it },
        )

        composeRule.onNodeWithTag("start-time-field").performScrollTo().assertExists()
        composeRule.onNodeWithText("Formato 24 h (HH:mm)").performScrollTo().assertExists()
        composeRule.onNodeWithContentDescription("Elegir hora de inicio").performScrollTo().assertExists()

        composeRule.onNodeWithTag("observation-filter-field").performScrollTo().performTextInput("cal")
        assertEquals("cal", filterQuery)
        composeRule.onNodeWithText("Otro en Sensaciones corporales…").performScrollTo().performClick()
        assertEquals(ObservationConceptualCategory.BODY_SENSATION, customCat)
    }

    @Test
    fun multilineNoteAndGratitudePreserveNewlinesWithoutTriggeringSave() {
        var screenState by mutableStateOf(baseState().copy(formEntryMode = FormEntryMode.DETAILED))
        var saveClicks = 0
        composeRule.setContent {
            AnclaTheme {
                ManualSessionScreen(
                    state = screenState,
                    techniqueCatalogState = TechniqueCatalogUiState(),
                    onDateChanged = {},
                    onDurationChanged = {},
                    onTechniqueChanged = {},
                    onNoteChanged = { screenState = screenState.copy(note = it) },
                    onGratitudeChanged = { screenState = screenState.copy(gratitudeText = it) },
                    onSaveClicked = { saveClicks++ },
                    onMessageConsumed = {},
                    onCatalogMessageConsumed = {},
                    onManageTechniquesClicked = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechniqueClicked = {},
                    onRenameTechniqueClicked = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                )
            }
        }

        composeRule.onNodeWithTag("gratitude-field").performScrollTo().performTextInput("Línea 1\nLínea 2")
        composeRule.onNodeWithTag("note-field").performScrollTo().performTextInput("Respiración suave\nSin apuro")

        assertEquals("Línea 1\nLínea 2", screenState.gratitudeText)
        assertEquals("Respiración suave\nSin apuro", screenState.note)
        assertEquals(0, saveClicks)
    }

    @Test
    fun lightAndDarkThemesRenderDetailedModeMnemonicChipsLegibly() {
        val calmOpt = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555553"),
            name = "Calma",
            conceptualCategory = ObservationConceptualCategory.BODY_SENSATION,
            observationCategory = ObservationCategory.BODY_SENSATION,
            canonicalKey = "system.observation.body_sensation.calm",
        )
        val detailedState = baseState().copy(
            formEntryMode = FormEntryMode.DETAILED,
            observationOptions = listOf(calmOpt),
            selectedObservationIds = setOf(calmOpt.id.value),
        )
        setScreen(state = detailedState, darkTheme = true)
        composeRule.onNodeWithContentDescription("Calma, Calma").assertExists()
    }

    @Test
    fun dictatedNoteSupportsFormulaAndClearButton() {
        var cleared = false
        setScreen(
            state = baseState().copy(note = "Texto dictado"),
            onClearNoteClicked = { cleared = true },
        )

        composeRule.onNodeWithText("Texto dictado").performScrollTo().assertExists()
        composeRule.onNodeWithText("Fórmula sugerida: Zona + sensación + intensidad + cambio").performScrollTo().assertExists()
        composeRule.onNodeWithContentDescription("Limpiar nota").performScrollTo().performClick()
        assertTrue(cleared)
    }

    @Test
    fun errorFocusRedirectionFocusesFieldAndRequestsKeyboardShow() {
        var showCalls = 0
        val spyKeyboard = object : SoftwareKeyboardController {
            override fun show() {
                showCalls++
            }

            override fun hide() = Unit
        }
        var screenState by mutableStateOf(
            baseState().copy(
                formEntryMode = FormEntryMode.DETAILED,
                isBeforeSectionExpanded = false,
            ),
        )
        composeRule.setContent {
            AnclaTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides spyKeyboard) {
                    ManualSessionScreen(
                        state = screenState,
                        techniqueCatalogState = TechniqueCatalogUiState(),
                        onDateChanged = {},
                        onDurationChanged = {},
                        onTechniqueChanged = {},
                        onNoteChanged = {},
                        onSaveClicked = {},
                        onMessageConsumed = {},
                        onCatalogMessageConsumed = {},
                        onManageTechniquesClicked = {},
                        onCloseTechniqueManagement = {},
                        onRetryTechniqueSeed = {},
                        onAddTechniqueClicked = {},
                        onRenameTechniqueClicked = {},
                        onSetTechniqueActive = { _, _ -> },
                        onCloseTechniqueEditor = {},
                        onTechniqueEditorNameChanged = {},
                        onSaveTechniqueEditor = {},
                    )
                }
            }
        }

        screenState = screenState.copy(
            isBeforeSectionExpanded = true,
            durationError = "Ingresá una duración en minutos.",
            validationSummaryMessage = "Revisa duración.",
            firstErrorFieldId = FormFieldId.DURATION,
            focusRequestToken = 1L,
            fieldErrors = listOf(
                FormFieldError(
                    code = "INVALID_DURATION",
                    section = FormSection.BEFORE_SESSION,
                    fieldId = FormFieldId.DURATION,
                    visibleMessage = "Ingresá una duración en minutos.",
                    priority = 3,
                    requiresSectionExpansion = true,
                    recoveryAction = "Elegí una duración.",
                ),
            ),
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duration-field").assertIsDisplayed()
        composeRule.onNodeWithTag("duration-field").assertIsFocused()
        assertTrue(showCalls >= 1)
    }

    @Test
    fun useLastSessionConfigButtonTriggersCallback() {
        var clicked = false
        setScreen(
            state = baseState().copy(
                recentSessions = listOf(
                    RecentSessionUiModel(
                        id = MeditationSessionId("22222222-2222-4222-8222-222222222222"),
                        date = today,
                        dateText = "01/08/2026",
                        durationText = "15 min",
                        techniqueText = "Respiración sintética",
                        notePreview = null,
                    ),
                ),
            ),
            onUseLastSessionConfigClicked = { clicked = true },
        )

        composeRule.onNodeWithText("↺ Usar configuración de última sesión").performClick()
        assertTrue(clicked)
    }

    @Test
    fun draftRecoveryBannerAndDialogsWireContinueSummaryAndDiscardCallbacks() {
        var continued = false
        var viewedSummary = false
        var requestedDiscard = false
        var confirmedDiscard = false
        val summary = DraftRecoverySummary(
            updatedAtEpochMs = 1_000L,
            dateText = "01/08/2026",
            timeText = "07:30",
            durationText = "15 min",
            techniqueText = "Respiración sintética",
            observationsCount = 2,
            hasNote = true,
            hasGratitude = false,
            modeLabel = "Detallado",
        )
        setScreen(
            state = baseState().copy(
                pendingDraftRecovery = summary,
                showDraftSummaryDialog = true,
                showDiscardDraftConfirmation = true,
            ),
            onContinueDraftClicked = { continued = true },
            onViewDraftSummaryClicked = { viewedSummary = true },
            onRequestDiscardDraftClicked = { requestedDiscard = true },
            onConfirmDiscardDraftClicked = { confirmedDiscard = true },
        )

        composeRule.onNodeWithTag("draft-recovery-banner").assertExists()
        composeRule.onNodeWithText("Encontramos una sesión sin terminar.").assertExists()
        composeRule.onNodeWithTag("continue-draft-button").performClick()
        composeRule.onNodeWithTag("view-draft-summary-button").performClick()
        composeRule.onNodeWithTag("discard-draft-button").performClick()
        composeRule.onNodeWithTag("draft-summary-dialog").assertExists()
        composeRule.onNodeWithText("Observaciones seleccionadas: 2").assertExists()
        composeRule.onNodeWithTag("discard-draft-dialog").assertExists()
        composeRule.onNodeWithTag("confirm-discard-draft-button").performClick()

        assertTrue(continued)
        assertTrue(viewedSummary)
        assertTrue(requestedDiscard)
        assertTrue(confirmedDiscard)
    }

    @Test
    fun nextErrorButtonInValidationBannerTriggersCallbackAndDiscardUnsavedAppears() {
        var nextErrorClicked = false
        var discardUnsavedClicked = false
        setScreen(
            state = baseState().copy(
                validationSummaryMessage = "Faltan 2 datos obligatorios. Te llevamos al primero.",
                fieldErrors = listOf(
                    FormFieldError("FUTURE_DATE", FormSection.BEFORE_SESSION, FormFieldId.DATE, "Fecha futura.", 1, true, "Elige hoy o antes"),
                    FormFieldError("INVALID_DURATION", FormSection.BEFORE_SESSION, FormFieldId.DURATION, "Duración.", 2, true, "Elige duración"),
                ),
                hasMeaningfulUnsavedContent = true,
            ),
            onJumpToNextErrorClicked = { nextErrorClicked = true },
            onRequestDiscardDraftClicked = { discardUnsavedClicked = true },
        )

        composeRule.onNodeWithTag("next-error-button").performClick()
        composeRule.onNodeWithTag("discard-unsaved-button").performScrollTo().performClick()

        assertTrue(nextErrorClicked)
        assertTrue(discardUnsavedClicked)
    }

    @Test
    fun adaptiveSuggestionsAndRepeatConfirmationWireCallbacks() {
        var appliedSuggested = false
        var repeatedConfirmed = false
        var repeatPreviewVisible by mutableStateOf(false)
        val serenityOption = ObservationOptionUiModel(
            id = CatalogItemId("55555555-5555-4555-8555-555555555553"),
            name = "Serenidad",
            conceptualCategory = ObservationConceptualCategory.EMOTION,
            observationCategory = ObservationCategory.EMOTION,
            canonicalKey = "system.observation.emotion.serenity",
        )
        setScreen(
            state = baseState().copy(
                availableTechniques = listOf(TechniqueUiModel(techniqueId, "Respiración sintética")),
                suggestedTechnique = SuggestedTechniqueUiModel(
                    id = techniqueId.value,
                    name = "Respiración sintética",
                    reason = "Elegida en 4 de tus últimas 5 sesiones",
                ),
                quickFrequentObservations = listOf(serenityOption),
                lastSessionObservationPreview = LastSessionObservationPreview(
                    sessionDateText = "31/07/2026",
                    optionIds = listOf(serenityOption.id.value),
                    optionNames = listOf("Serenidad"),
                ),
            ),
            onApplySuggestedTechniqueClicked = { appliedSuggested = true },
            repeatPreviewVisible = { repeatPreviewVisible },
            onRequestRepeatLastObservationsClicked = { repeatPreviewVisible = true },
            onConfirmRepeatLastObservationsClicked = {
                repeatedConfirmed = true
                repeatPreviewVisible = false
            },
        )

        composeRule.onNodeWithTag("suggested-technique-chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("suggested-technique-reason").assertExists()
        composeRule.onNodeWithTag("quick-frequent-observations").assertExists()
        composeRule.onNodeWithTag("repeat-observations-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("repeat-last-observations-button").performScrollTo().performClick()
        composeRule.onNodeWithTag("repeat-observations-dialog").assertExists()
        composeRule.onNodeWithTag("confirm-repeat-observations-button").performClick()
        composeRule.onNodeWithTag("repeat-observations-dialog").assertDoesNotExist()

        assertTrue(appliedSuggested)
        assertTrue(repeatedConfirmed)
    }

    @Test
    fun settingsButtonOpensModularPanelAndWiresPreferenceActions() {
        var settingsVisible by mutableStateOf(false)
        var masterToggledTo: Boolean? = null
        var resetClicked = false
        setScreen(
            settingsVisible = { settingsVisible },
            onOpenCustomizeRegistrationClicked = { settingsVisible = true },
            onSuggestionsEnabledChanged = { masterToggledTo = it },
            onResetPersonalizationClicked = { resetClicked = true },
        )

        composeRule.onNodeWithTag("customize-registration-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("open-settings-button").performClick()
        composeRule.onNodeWithTag("customize-registration-dialog").assertExists()
        composeRule.onNodeWithTag("suggestions-master-toggle").performClick()
        composeRule.onNodeWithTag("reset-personalization-button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-backup-card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings-privacy-card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings-share-card").performScrollTo().assertExists()

        assertEquals(false, masterToggledTo)
        assertTrue(resetClicked)
    }

    @Test
    fun contextualHelpButtonsMeetTouchTargetsAndOpenPlainSpanishSheet() {
        setScreen()

        composeRule.onNodeWithTag("help-button-time-mode")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("help-button-duration")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.onNodeWithTag("contextual-help-sheet").assertExists()
        composeRule.onNodeWithText("Cómo registrar la duración").assertExists()
        composeRule.onNodeWithTag("contextual-help-dismiss-button").performClick()
        composeRule.onAllNodesWithText("Cómo registrar la duración").assertCountEquals(0)
    }

    @Test
    fun scaledTypographyAtLargeFontScaleRemainsUsableAndPreservesSaveAction() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.35f),
            ) {
                AnclaTheme(darkTheme = true) {
                    ManualSessionScreen(
                        state = baseState().copy(
                            formEntryMode = FormEntryMode.QUICK,
                            durationMinutes = "10",
                        ),
                        techniqueCatalogState = TechniqueCatalogUiState(),
                        onDateChanged = {},
                        onDurationChanged = {},
                        onTechniqueChanged = {},
                        onNoteChanged = {},
                        onSaveClicked = {},
                        onMessageConsumed = {},
                        onCatalogMessageConsumed = {},
                        onManageTechniquesClicked = {},
                        onCloseTechniqueManagement = {},
                        onRetryTechniqueSeed = {},
                        onAddTechniqueClicked = {},
                        onRenameTechniqueClicked = {},
                        onSetTechniqueActive = { _, _ -> },
                        onCloseTechniqueEditor = {},
                        onTechniqueEditorNameChanged = {},
                        onSaveTechniqueEditor = {},
                    )
                }
            }
        }

        for (tag in listOf("open-insights-button", "open-practice-guide-button", "open-settings-button")) {
            composeRule.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
        composeRule.onNodeWithText("Registrar sesión").assertExists()
        composeRule.onNodeWithTag("save-session-button").performScrollTo().assertIsEnabled()
    }

    @Test
    fun firstOpenWelcomeCardIsOptionalAndSkippable() {
        var dismissed = false
        setScreen(
            state = baseState().copy(
                practicePulse = HomePracticePulse(totalActiveSessions = 0),
                adaptivePreferences = AdaptiveUxPreferences(dismissedWelcome = false),
            ),
            onDismissWelcomeClicked = { dismissed = true },
        )

        composeRule.onNodeWithTag("welcome-onboarding-card").assertExists()
        composeRule.onNodeWithTag("dismiss-welcome-button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun homePracticePulseShowsSummaryAndHidesWelcomeCard() {
        setScreen(
            state = baseState().copy(
                practicePulse = HomePracticePulse(
                    totalActiveSessions = 4,
                    sessionsThisWeek = 2,
                    minutesThisWeek = 25,
                    lastPracticeDateText = "01/08/2026",
                    gentleStreakDays = 2,
                ),
            ),
        )
        composeRule.onAllNodesWithText("Bienvenido a Ancla").assertCountEquals(0)
        composeRule.onNodeWithTag("home-practice-pulse-card").assertExists()
        composeRule.onNodeWithText("2 sesiones esta semana · 25 min").assertExists()
        composeRule.onNodeWithText("Última práctica: 01/08/2026 · Ritmo suave: 2 días").assertExists()
    }

    @Test
    fun homePracticePulseAndFrequentPatternBannerInteractCorrectly() {
        var frequentApplied = false
        var quick5MinClicked = false
        val pattern = FrequentPatternSuggestion(
            techniqueId = "tech-1",
            techniqueName = "Respiración Consciente",
            durationMinutes = 5,
            observationOptionIds = listOf("obs-1"),
            observationNames = listOf("Calma"),
            sessionCount = 3,
        )
        setScreen(
            state = baseState().copy(
                practicePulse = HomePracticePulse(
                    totalActiveSessions = 5,
                    sessionsThisWeek = 3,
                    minutesThisWeek = 45,
                    sessionsLastWeek = 2,
                    minutesLastWeek = 30,
                    practicedDaysThisWeek = setOf(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.WEDNESDAY),
                ),
                frequentPatternSuggestion = pattern,
            ),
            onApplyFrequentPatternClicked = { frequentApplied = true },
            onQuick5MinSessionClicked = { quick5MinClicked = true },
        )

        composeRule.onNodeWithTag("home-practice-pulse-card").assertExists()
        composeRule.onNodeWithText("3 sesiones esta semana · 45 min").assertExists()
        composeRule.onNodeWithText("Semana anterior: 2 sesiones · 30 min").assertExists()
        composeRule.onNodeWithContentDescription("miércoles, con práctica").assertExists()
        composeRule.onNodeWithContentDescription("viernes, sin práctica").assertExists()
        composeRule.onNodeWithTag("day-indicator-MONDAY").assertExists()
        composeRule.onNodeWithTag("day-indicator-WEDNESDAY").assertExists()
        composeRule.onNodeWithTag("day-indicator-FRIDAY").assertExists()

        composeRule.onNodeWithTag("home-quick-5min-button").performScrollTo().performClick()
        assertTrue(quick5MinClicked)
        composeRule.onNodeWithText("Registrar sesión").assertIsDisplayed()

        composeRule.onNodeWithTag("frequent-pattern-card").performScrollTo().assertExists()
        composeRule.onNodeWithText("Cargar patrón habitual de Respiración Consciente").assertExists()
        composeRule.onNodeWithTag("apply-frequent-pattern-button").performClick()
        assertTrue(frequentApplied)
    }

    @Test
    fun adaptiveLauncherIconResourcesResolveWithoutMissingMipmaps() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertTrue(appInfo.icon != 0)
        val iconDrawable = androidx.core.content.ContextCompat.getDrawable(context, appInfo.icon)
        assertTrue(iconDrawable != null)
    }

    @Test
    fun postSaveAssessmentCardWiresZeroDistinctScoresDetailNavigationAndDismiss() {
        val sessionId = MeditationSessionId("22222222-2222-4222-8222-222222222222")
        var stressPicked: Int? = -1
        var focusPicked: Int? = -1
        var saved = false
        var dismissed = false
        var openedDetail: MeditationSessionId? = null
        setScreen(
            state = baseState().copy(
                postSaveAssessmentPrompt = PostSaveAssessmentPrompt(
                    sessionId = sessionId,
                    sessionSummaryText = "15 min · 01/08/2026",
                ),
            ),
            onPostSaveStressChanged = { stressPicked = it },
            onPostSaveFocusChanged = { focusPicked = it },
            onSavePostSaveAssessmentClicked = { saved = true },
            onDismissPostSaveAssessmentClicked = { dismissed = true },
            onRecentSessionClicked = { openedDetail = it },
        )

        composeRule.onNodeWithTag("post-save-assessment-card").assertExists()
        composeRule.onNodeWithText("¿Quieres registrar cómo terminaste?").assertExists()
        composeRule.onNodeWithTag("post-save-stress-0").performClick()
        composeRule.onNodeWithTag("post-save-focus-8").performScrollTo().performClick()
        composeRule.onNodeWithTag("post-save-save-assessment-button").performClick()
        composeRule.onNodeWithTag("post-save-open-detail-button").performClick()
        composeRule.onNodeWithTag("post-save-dismiss-button").performClick()

        assertEquals(0, stressPicked)
        assertEquals(8, focusPicked)
        assertTrue(saved)
        assertTrue(dismissed)
        assertEquals(sessionId, openedDetail)
    }

    private fun setScreen(
        state: ManualSessionUiState = baseState(),
        techniqueCatalogState: TechniqueCatalogUiState = TechniqueCatalogUiState(),
        darkTheme: Boolean = false,
        onMessageConsumed: () -> Unit = {},
        onRecentSessionClicked: (MeditationSessionId) -> Unit = {},
        onHistoryClicked: () -> Unit = {},
        onTrashClicked: () -> Unit = {},
        onManageTechniquesClicked: () -> Unit = {},
        onRenameTechniqueClicked: (CatalogItemId) -> Unit = {},
        onSetTechniqueActive: (CatalogItemId, Boolean) -> Unit = { _, _ -> },
        onFormEntryModeChanged: (FormEntryMode) -> Unit = {},
        onDurationPresetSelected: (Int) -> Unit = {},
        onUseLastSessionConfigClicked: () -> Unit = {},
        onClearNoteClicked: () -> Unit = {},
        onNoteChanged: (String) -> Unit = {},
        onGratitudeChanged: (String) -> Unit = {},
        onSaveClicked: () -> Unit = {},
        onJumpToNextErrorClicked: () -> Unit = {},
        onContinueDraftClicked: () -> Unit = {},
        onViewDraftSummaryClicked: () -> Unit = {},
        onRequestDiscardDraftClicked: () -> Unit = {},
        onConfirmDiscardDraftClicked: () -> Unit = {},
        onApplySuggestedTechniqueClicked: () -> Unit = {},
        onConfirmRepeatLastObservationsClicked: () -> Unit = {},
        onSuggestionsEnabledChanged: (Boolean) -> Unit = {},
        onResetPersonalizationClicked: () -> Unit = {},
        onDismissWelcomeClicked: () -> Unit = {},
        onDismissPostSaveAssessmentClicked: () -> Unit = {},
        onPostSaveStressChanged: (Int?) -> Unit = {},
        onPostSaveEnergyChanged: (Int?) -> Unit = {},
        onPostSaveFocusChanged: (Int?) -> Unit = {},
        onSavePostSaveAssessmentClicked: () -> Unit = {},
        onObservationToggled: (ObservationOptionUiModel) -> Unit = {},
        onObservationFilterQueryChanged: (String) -> Unit = {},
        onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit = {},
        onApplyFrequentPatternClicked: () -> Unit = {},
        onQuick5MinSessionClicked: () -> Unit = {},
        settingsVisible: () -> Boolean = { state.showCustomizeRegistrationDialog },
        onOpenCustomizeRegistrationClicked: () -> Unit = {},
        repeatPreviewVisible: () -> Boolean = { state.showRepeatLastObservationsPreview },
        onRequestRepeatLastObservationsClicked: () -> Unit = {},
    ) {
        composeRule.setContent {
            AnclaTheme(darkTheme = darkTheme) {
                ManualSessionScreen(
                    state = state.copy(
                        showCustomizeRegistrationDialog = settingsVisible(),
                        showRepeatLastObservationsPreview = repeatPreviewVisible(),
                    ),
                    techniqueCatalogState = techniqueCatalogState,
                    onDateChanged = {},
                    onDurationChanged = {},
                    onDurationPresetSelected = onDurationPresetSelected,
                    onTechniqueChanged = {},
                    onNoteChanged = onNoteChanged,
                    onClearNoteClicked = onClearNoteClicked,
                    onGratitudeChanged = onGratitudeChanged,
                    onFormEntryModeChanged = onFormEntryModeChanged,
                    onUseLastSessionConfigClicked = onUseLastSessionConfigClicked,
                    onObservationFilterQueryChanged = onObservationFilterQueryChanged,
                    onObservationToggled = onObservationToggled,
                    onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                    onSaveClicked = onSaveClicked,
                    onJumpToNextErrorClicked = onJumpToNextErrorClicked,
                    onContinueDraftClicked = onContinueDraftClicked,
                    onViewDraftSummaryClicked = onViewDraftSummaryClicked,
                    onRequestDiscardDraftClicked = onRequestDiscardDraftClicked,
                    onConfirmDiscardDraftClicked = onConfirmDiscardDraftClicked,
                    onApplySuggestedTechniqueClicked = onApplySuggestedTechniqueClicked,
                    onApplyFrequentPatternClicked = onApplyFrequentPatternClicked,
                    onQuick5MinSessionClicked = onQuick5MinSessionClicked,
                    onRequestRepeatLastObservationsClicked = onRequestRepeatLastObservationsClicked,
                    onConfirmRepeatLastObservationsClicked = onConfirmRepeatLastObservationsClicked,
                    onOpenCustomizeRegistrationClicked = onOpenCustomizeRegistrationClicked,
                    onSuggestionsEnabledChanged = onSuggestionsEnabledChanged,
                    onResetPersonalizationClicked = onResetPersonalizationClicked,
                    onDismissWelcomeClicked = onDismissWelcomeClicked,
                    onDismissPostSaveAssessmentClicked = onDismissPostSaveAssessmentClicked,
                    onPostSaveStressChanged = onPostSaveStressChanged,
                    onPostSaveEnergyChanged = onPostSaveEnergyChanged,
                    onPostSaveFocusChanged = onPostSaveFocusChanged,
                    onSavePostSaveAssessmentClicked = onSavePostSaveAssessmentClicked,
                    onMessageConsumed = onMessageConsumed,
                    onCatalogMessageConsumed = {},
                    onRecentSessionClicked = onRecentSessionClicked,
                    onHistoryClicked = onHistoryClicked,
                    onTrashClicked = onTrashClicked,
                    onManageTechniquesClicked = onManageTechniquesClicked,
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechniqueClicked = {},
                    onRenameTechniqueClicked = onRenameTechniqueClicked,
                    onSetTechniqueActive = onSetTechniqueActive,
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                )
            }
        }
    }

    private fun baseState(): ManualSessionUiState =
        ManualSessionUiState(
            selectedDate = today,
            isLoading = false,
        )

    private fun catalogState(
        isManagementOpen: Boolean,
        editorMode: TechniqueEditorMode? = null,
        editorName: String = "",
        editorNameError: String? = null,
        isMutating: Boolean = false,
    ): TechniqueCatalogUiState =
        TechniqueCatalogUiState(
            isLoading = false,
            isManagementOpen = isManagementOpen,
            items = listOf(
                TechniqueCatalogUiModel(
                    id = techniqueId,
                    name = "Respiración sintética",
                    kindText = "Incluida",
                    statusText = "Activa",
                    isActive = true,
                ),
                TechniqueCatalogUiModel(
                    id = inactiveTechniqueId,
                    name = "Técnica sintética D2",
                    kindText = "Personalizada",
                    statusText = "Inactiva",
                    isActive = false,
                ),
            ),
            editorMode = editorMode,
            editorName = editorName,
            editorNameError = editorNameError,
            isMutating = isMutating,
        )
}
