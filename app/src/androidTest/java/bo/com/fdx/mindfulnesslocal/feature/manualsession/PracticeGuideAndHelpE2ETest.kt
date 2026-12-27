package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentEditorUiState
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentScoreUiModel
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailScreen
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailUiModel
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionDetailUiState
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PracticeGuideAndHelpE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun guideScreenSwitchesTabsSearchesDictionaryAndOpensContextualHelp() {
        var returned = false
        composeRule.setContent {
            AnclaTheme {
                PracticeGuideScreen(
                    initialTab = 0,
                    onNavigateBack = { returned = true },
                )
            }
        }

        composeRule.onNodeWithTag("practice-guide-screen").assertExists()
        composeRule.onNodeWithTag("guide-calibration-list").assertExists()
        composeRule.onNodeWithText("Cómo calificarte con criterio práctico (estilo RIR)").assertExists()

        // Switch to dictionary and filter by "Ansiedad"
        composeRule.onNodeWithTag("guide-tab-dictionary").performClick()
        composeRule.onNodeWithTag("guide-dictionary-search").performTextInput("Ansiedad")
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Ansiedad").fetchSemanticsNodes().isNotEmpty())

        // Switch to real-life examples tab
        composeRule.onNodeWithTag("guide-tab-examples").performClick()
        composeRule.onNodeWithTag("guide-examples-list").assertExists()

        // Open Meta-style '?' help sheet
        composeRule.onNodeWithTag("practice-guide-help-button").performClick()
        composeRule.onNodeWithTag("contextual-help-sheet").assertExists()
        composeRule.onNodeWithTag("contextual-help-dismiss-button").performClick()

        // Navigate back
        composeRule.onNodeWithTag("practice-guide-back-button").performClick()
        assertTrue(returned)
    }

    @Test
    fun detailAssessmentDialogShowsMetaHelpButtonsAndOpensPracticeGuide() {
        var requestedGuideTab: Int? = null
        val editorState = SessionAssessmentEditorUiState(
            moment = AssessmentMoment.BEFORE,
            title = "Evaluación Antes",
            values = listOf(
                SessionAssessmentScoreUiModel(
                    field = SessionAssessmentField.STRESS,
                    label = "Estrés",
                    value = 6,
                    valueText = "6",
                ),
            ),
        )
        val detailState = SessionDetailUiState(
            isLoading = false,
            detail = SessionDetailUiModel(
                idText = "11111111-1111-4111-8111-111111111111",
                date = LocalDate.of(2026, 8, 1),
                dateText = "01/08/2026",
                timeText = "07:30",
                durationText = "10 min",
                techniqueText = "Atención a la respiración",
                noteText = "Sin nota",
                gratitudeText = "Sin registrar",
                observationCount = 0,
                observations = emptyList(),
                sourceText = "Manual",
            ),
            assessmentEditor = editorState,
        )

        composeRule.setContent {
            var currentState by androidx.compose.runtime.remember { mutableStateOf(detailState) }
            AnclaTheme {
                SessionDetailScreen(
                    state = currentState,
                    onBackClicked = {},
                    onEditClicked = {},
                    onDateChanged = {},
                    onDurationChanged = {},
                    onTechniqueChanged = {},
                    onNoteChanged = {},
                    onSaveClicked = {},
                    onCancelEdit = {},
                    onMoveToTrashClicked = {},
                    onDismissMoveToTrash = {},
                    onConfirmMoveToTrash = {},
                    onKeepEditing = {},
                    onDiscardChanges = {},
                    onAddAssessmentClicked = {},
                    onEditAssessmentClicked = {},
                    onAssessmentScoreChanged = { _, _ -> },
                    onAssessmentEditorBack = {},
                    onSaveAssessmentClicked = {},
                    onKeepAssessmentEditing = {},
                    onDiscardAssessmentChanges = {},
                    onMessageConsumed = {},
                    onOpenPracticeGuide = { tab -> requestedGuideTab = tab },
                )
            }
        }

        // Open RIR calibration '?' help inside AssessmentEditorDialog
        composeRule.onNodeWithTag("help-button-rir-calibration").performClick()
        composeRule.onNodeWithTag("contextual-help-sheet").assertExists()
        composeRule.onNodeWithTag("contextual-help-open-guide-button").performClick()
        assertEquals(0, requestedGuideTab)

        // Also open per-scale '?' help for STRESS
        composeRule.onNodeWithTag("help-button-scale-STRESS").performClick()
        composeRule.onNodeWithTag("contextual-help-sheet").assertExists()
        composeRule.onNodeWithTag("contextual-help-dismiss-button").performClick()
    }
}
