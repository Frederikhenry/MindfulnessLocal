package bo.com.fdx.mindfulnesslocal.feature.feedback

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextScreen
import bo.com.fdx.mindfulnesslocal.feature.context.ProjectContextUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogUiState
import bo.com.fdx.mindfulnesslocal.feature.settings.SettingsScreen
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState
import bo.com.fdx.mindfulnesslocal.navigation.AnclaDestination
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InAppFeedbackUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zoneId = ZoneId.of("America/La_Paz")
    private val now = Instant.parse("2026-12-28T15:30:00Z")

    @Test
    fun composerSavesMultipleEntriesReactivelyAndProjectContextTabShowsProvenanceAndTriage() {
        val store = InMemoryInAppFeedbackStore()
        var seq = 0
        val vm = InAppFeedbackViewModel(
            store = store,
            timeProvider = TimeProvider { now },
            zoneId = zoneId,
            idGenerator = { "ui-fb-${++seq}" },
        )

        val (insightsCtx, insightsAreas) = InAppFeedbackRouteCatalog.resolve(
            destination = AnclaDestination.Insights,
            triggerMethod = "Botón flotante global en pantalla",
            appVersion = "0.1.0",
            schemaVersion = 3,
            syncConnectionLabel = "REALTIME_ACTIVE",
            activeSessionsCount = 9,
        )
        vm.openComposer(context = insightsCtx, suggestedFocusAreas = insightsAreas)

        composeRule.setContent {
            AnclaTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                if (state.isComposerOpen) {
                    InAppFeedbackComposerSheet(
                        uiState = state,
                        onDismiss = vm::dismissComposer,
                        onKindSelected = vm::onKindSelected,
                        onFocusAreaChanged = vm::onFocusAreaChanged,
                        onTextChanged = vm::onTextChanged,
                        onSaveAndClose = { vm.saveFeedback(keepOpenForAnother = false) },
                        onSaveAndAddAnother = { vm.saveFeedback(keepOpenForAnother = true) },
                        onOpenFeedbackBacklog = {},
                    )
                } else {
                    ProjectContextScreen(
                        state = ProjectContextUiState(
                            activeSessionsCount = 9,
                            syncStatus = SyncStatusSnapshot(),
                        ),
                        onNavigateBack = {},
                        initialTab = 3,
                        feedbackState = state,
                        onAddFeedbackFromContext = {
                            vm.openComposer(insightsCtx, insightsAreas)
                        },
                        onFeedbackStatusFilterChanged = vm::onStatusFilterChanged,
                        onFeedbackKindFilterChanged = vm::onKindFilterChanged,
                        onUpdateFeedbackStatus = vm::updateEntryStatus,
                        onUpdateFeedbackEscalationNote = vm::updateEscalationNote,
                        onDeleteFeedbackEntry = vm::deleteEntry,
                    )
                }
            }
        }

        composeRule.onNodeWithTag("inapp-feedback-composer-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback-capture-provenance-banner").assertIsDisplayed()
        composeRule.onNodeWithText("Dónde: Análisis local", substring = true).assertIsDisplayed()

        // First note ("Falta") saved via "+ otra"
        composeRule.onNodeWithTag("feedback-kind-chip-MISSING").performScrollTo().performClick()
        composeRule.onNodeWithTag("feedback-body-field").performScrollTo()
            .performTextInput("Falta poder comparar las ultimas cuatro semanas por tecnica sin abrir historial.")
        composeRule.onNodeWithTag("feedback-save-another-button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Second note ("Sobra") saved & closed
        composeRule.onNodeWithTag("feedback-kind-chip-EXCESS").performScrollTo().performClick()
        composeRule.onNodeWithTag("feedback-body-field").performScrollTo()
            .performTextInput("Sobra relleno vertical en la parte superior del resumen de analisis.")
        composeRule.onNodeWithTag("feedback-save-button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val saved = store.readEntries()
        assertEquals(2, saved.size)

        // Backlog tab inside ProjectContextScreen shows both provenance cards & supports triage
        composeRule.onNodeWithTag("context-feedback-tab-content").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback-entry-card-ui-fb-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("feedback-entry-card-ui-fb-2").performScrollTo().assertIsDisplayed()
        assertEquals(
            2,
            composeRule.onAllNodesWithText("Escalado en código: :app/PracticeInsightsScreen.kt", substring = true)
                .fetchSemanticsNodes()
                .size,
        )
        composeRule.onNodeWithTag("feedback-entry-status-review-ui-fb-2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(store.readEntries().any { it.id == "ui-fb-2" && it.status == FeedbackStatus.REVIEWED })
    }

    @Test
    fun settingsCardExposesFeedbackActions() {
        var addedFromSettings = false
        var openedBacklog = false

        composeRule.setContent {
            AnclaTheme {
                SettingsScreen(
                    syncState = SyncAccountUiState(),
                    manualState = ManualSessionUiState(
                        selectedDate = LocalDate.of(2026, 12, 28),
                        isLoading = false,
                    ),
                    catalogState = TechniqueCatalogUiState(isLoading = false),
                    autoBackupEnabled = false,
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onAuthModeSelected = {},
                    onSubmitAuth = {},
                    onWifiOnlyToggled = {},
                    onSyncNowClicked = {},
                    onSignOutClicked = {},
                    onDismissSyncMessages = {},
                    onOpenCustomizeRegistration = {},
                    onDismissCustomizeRegistration = {},
                    onSuggestionsEnabledChanged = {},
                    onFavoriteTechniqueSelected = {},
                    onFavoriteDurationSelected = {},
                    onToggleFavoriteObservation = {},
                    onResetPersonalization = {},
                    onManualMessageConsumed = {},
                    onManageTechniques = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechnique = {},
                    onRenameTechnique = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                    onCatalogMessageConsumed = {},
                    onOpenPracticeGuide = {},
                    onOpenTrash = {},
                    onOpenBackup = {},
                    onOpenProtection = {},
                    onOpenImportHistory = {},
                    onOpenProjectContext = {},
                    feedbackEntriesCount = 3,
                    feedbackOpenCount = 2,
                    onAddFeedbackFromSettings = { addedFromSettings = true },
                    onOpenFeedbackBacklog = { openedBacklog = true },
                )
            }
        }

        composeRule.onNodeWithTag("settings-feedback-card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 pendientes · 3 notas guardadas", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("settings-add-feedback-button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-open-feedback-backlog-button").performScrollTo().performClick()
        assertTrue(addedFromSettings)
        assertTrue(openedBacklog)
    }
}
