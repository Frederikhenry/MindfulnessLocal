package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readModeShowsSessionFieldsAndActions() {
        setScreen()

        composeRule.onNodeWithText("Detalle de sesión").assertExists()
        composeRule.onNodeWithText("01/08/2026").assertExists()
        composeRule.onNodeWithText("10 min").assertExists()
        composeRule.onNodeWithText("Respiración sintética").assertExists()
        composeRule.onNodeWithText("Nota sintética D3").assertExists()
        composeRule.onNodeWithText("Editar").assertExists()
        composeRule.onNodeWithContentDescription("Mover sesión a papelera").assertExists()
    }

    @Test
    fun editModeWiresSaveAndCancelActions() {
        var saved = false
        var canceled = false
        setScreen(
            state = baseState().copy(
                isEditing = true,
                editDate = LocalDate.parse("2026-08-01"),
                editDurationMinutes = "10",
                editTechniqueId = techniqueId.value,
                editNote = "Nota sintética D3",
                techniqueOptions = listOf(
                    SessionDetailTechniqueOption(null, "Sin especificar"),
                    SessionDetailTechniqueOption(techniqueId, "Respiración sintética"),
                ),
            ),
            onSaveClicked = { saved = true },
            onCancelEdit = { canceled = true },
        )

        composeRule.onNodeWithText("Guardar cambios").performClick()
        composeRule.onNodeWithText("Cancelar").performClick()

        assertTrue(saved)
        assertTrue(canceled)
    }

    @Test
    fun moveToTrashConfirmationIsExplicit() {
        var confirmed = false
        setScreen(
            state = baseState().copy(showMoveToTrashConfirmation = true),
            onConfirmMoveToTrash = { confirmed = true },
        )

        composeRule.onNodeWithText("¿Mover esta sesión a la papelera?").assertExists()
        composeRule.onAllNodesWithText("Mover a papelera")[1].performClick()

        assertTrue(confirmed)
    }

    @Test
    fun saveButtonIsDisabledWhileSaving() {
        setScreen(
            state = baseState().copy(
                isEditing = true,
                isSaving = true,
                editDate = LocalDate.parse("2026-08-01"),
                editDurationMinutes = "10",
            ),
        )

        composeRule.onNodeWithText("Guardando...").assertIsNotEnabled()
    }

    @Test
    fun readModeShowsAssessmentEmptyAndExistingStates() {
        setScreen(
            state = baseState().copy(
                assessments = listOf(
                    SessionAssessmentUiModel(
                        moment = AssessmentMoment.BEFORE,
                        title = "Antes de la sesion",
                        emptyText = "Sin evaluacion registrada",
                        actionText = "Agregar evaluacion",
                        hasAssessment = false,
                        canEdit = true,
                        values = emptyAssessmentValues(),
                    ),
                    SessionAssessmentUiModel(
                        moment = AssessmentMoment.AFTER,
                        title = "Despues de la sesion",
                        emptyText = "Sin evaluacion registrada",
                        actionText = "Editar evaluacion",
                        hasAssessment = true,
                        canEdit = true,
                        values = emptyAssessmentValues().map {
                            when (it.field) {
                                SessionAssessmentField.MOOD -> it.copy(value = 0, valueText = "0")
                                SessionAssessmentField.FOCUS -> it.copy(value = null, valueText = "Sin registrar")
                                else -> it
                            }
                        },
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText("Evaluaciones").assertExists()
        composeRule.onNodeWithText("Antes de la sesion").assertExists()
        composeRule.onNodeWithText("Sin evaluacion registrada").assertExists()
        composeRule.onNodeWithText("Despues de la sesion").assertExists()
        composeRule.onNodeWithText("0").assertExists()
        composeRule.onAllNodesWithText("Sin registrar").assertCountEquals(5)
    }

    @Test
    fun assessmentButtonsAndEditorWireActions() {
        var addedMoment: AssessmentMoment? = null
        var changedField: SessionAssessmentField? = null
        var changedValue: Int? = null
        var saved = false
        var canceled = false
        setScreen(
            state = baseState().copy(
                assessments = listOf(
                    SessionAssessmentUiModel(
                        moment = AssessmentMoment.BEFORE,
                        title = "Antes de la sesion",
                        emptyText = "Sin evaluacion registrada",
                        actionText = "Agregar evaluacion",
                        hasAssessment = false,
                        canEdit = true,
                        values = emptyAssessmentValues(),
                    ),
                ),
                assessmentEditor = SessionAssessmentEditorUiState(
                    moment = AssessmentMoment.BEFORE,
                    title = "Evaluacion antes de la sesion",
                    values = emptyAssessmentValues(),
                ),
            ),
            onAddAssessmentClicked = { addedMoment = it },
            onAssessmentScoreChanged = { field, value ->
                changedField = field
                changedValue = value
            },
            onSaveAssessmentClicked = { saved = true },
            onAssessmentEditorBack = { canceled = true },
        )

        composeRule.onNodeWithContentDescription("Agregar evaluacion: Antes de la sesion").performClick()
        composeRule.onNodeWithText("Evaluacion antes de la sesion").assertExists()
        composeRule.onNodeWithContentDescription("Estado de animo: Sin registrar").performClick()
        composeRule.onNodeWithText("0").performClick()
        composeRule.onNodeWithText("Guardar evaluacion").performClick()
        composeRule.onNodeWithText("Cancelar").performClick()

        assertTrue(addedMoment == AssessmentMoment.BEFORE)
        assertTrue(changedField == SessionAssessmentField.MOOD)
        assertTrue(changedValue == 0)
        assertTrue(saved)
        assertTrue(canceled)
    }

    @Test
    fun readModeDisplaysStructuredObservationsAndTime() {
        setScreen(
            state = baseState().copy(
                detail = baseState().detail!!.copy(
                    timeText = "07:30",
                    gratitudeText = "Agradecimiento de prueba",
                    observationCount = 2,
                    observations = listOf(
                        SessionObservationDetailUiModel(
                            id = "obs-1",
                            categoryTitle = "Sensaciones corporales",
                            label = "Calma",
                            rawText = "Pecho tranquilo",
                            canonicalKey = "system.observation.body_sensation.calm",
                        ),
                        SessionObservationDetailUiModel(
                            id = "obs-2",
                            categoryTitle = "Emociones",
                            label = "Ansiedad",
                            rawText = null,
                            canonicalKey = "system.observation.emotion.anxiety",
                        ),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText("07:30").assertExists()
        composeRule.onNodeWithText("Reflexión (2)").assertExists()
        composeRule.onNodeWithText("●").assertExists()
        composeRule.onNodeWithText("■").assertExists()
        composeRule.onNodeWithText("Sensaciones corporales: Calma").assertExists()
        composeRule.onNodeWithText("Pecho tranquilo").assertExists()
        composeRule.onNodeWithText("Emociones: Ansiedad").assertExists()
    }

    @Test
    fun assessmentsHelpButtonOpensPlainExplanationSheet() {
        setScreen()

        composeRule.onNodeWithTag("help-button-assessments").performScrollTo().performClick()
        composeRule.onNodeWithText("Para qué sirven las evaluaciones (0–10)").assertExists()
        composeRule.onNodeWithTag("contextual-help-dismiss-button").performClick()
        composeRule.onAllNodesWithText("Para qué sirven las evaluaciones (0–10)").assertCountEquals(0)
    }

    @Test
    fun editModeSupportsClearActionsOnNoteAndGratitude() {
        var latestNote: String? = null
        var latestGratitude: String? = null
        setScreen(
            state = baseState().copy(
                isEditing = true,
                editDate = LocalDate.parse("2026-08-01"),
                editDurationMinutes = "10",
                editNote = "Nota previa",
                editGratitudeText = "Gratitud previa",
            ),
            onNoteChanged = { latestNote = it },
            onGratitudeChanged = { latestGratitude = it },
        )

        composeRule.onNodeWithContentDescription("Limpiar nota").performClick()
        composeRule.onNodeWithContentDescription("Limpiar agradecimiento").performClick()
        assertTrue(latestNote == "")
        assertTrue(latestGratitude == "")
    }

    @Test
    fun assessmentEditorShowsBeginnerBeforeAfterGuidesAndSemanticCues() {
        setScreen(
            state = baseState().copy(
                assessmentEditor = SessionAssessmentEditorUiState(
                    moment = AssessmentMoment.BEFORE,
                    title = "Evaluacion antes de la sesion",
                    values = emptyAssessmentValues(),
                ),
            ),
        )

        composeRule.onNodeWithText(
            "Registra cómo estabas justo antes de comenzar. Selecciona cómo te sentías antes de meditar, no cómo te sientes ahora (escala opcional 0–10).",
        ).assertExists()
        composeRule.onNodeWithText("Estres · Estrés e inquietud").assertExists()
        composeRule.onNodeWithText("Energia · Energía").assertExists()
        composeRule.onNodeWithText("Foco · Atención").assertExists()
        composeRule.onNodeWithText("Estado de animo").assertExists()
    }

    @Test
    fun assessmentEditorOffersRelativeDeltaShortcutsWhenBaselineBeforeExists() {
        var changedField: SessionAssessmentField? = null
        var changedScore: Int? = null
        val valuesWithBaseline = emptyAssessmentValues().map {
            if (it.field == SessionAssessmentField.STRESS) {
                it.copy(baselineScore = 6, value = 6, valueText = "6")
            } else it
        }
        setScreen(
            state = baseState().copy(
                assessmentEditor = SessionAssessmentEditorUiState(
                    moment = AssessmentMoment.AFTER,
                    title = "Evaluacion despues de la sesion",
                    values = valuesWithBaseline,
                ),
            ),
            onAssessmentScoreChanged = { field, score ->
                changedField = field
                changedScore = score
            },
        )

        composeRule.onNodeWithText("vs inicio (6):").assertExists()
        composeRule.onNodeWithTag("detail-assessment-STRESS-delta--1").assertExists()
        composeRule.onNodeWithTag("detail-assessment-STRESS-delta-0").assertExists()
        composeRule.onNodeWithTag("detail-assessment-STRESS-delta-1").assertExists()

        composeRule.onNodeWithTag("detail-assessment-STRESS-delta--1").performClick()
        assertEquals(SessionAssessmentField.STRESS, changedField)
        assertEquals(5, changedScore)
    }

    private fun setScreen(
        state: SessionDetailUiState = baseState(),
        onNoteChanged: (String) -> Unit = {},
        onGratitudeChanged: (String) -> Unit = {},
        onSaveClicked: () -> Unit = {},
        onCancelEdit: () -> Unit = {},
        onConfirmMoveToTrash: () -> Unit = {},
        onAddAssessmentClicked: (AssessmentMoment) -> Unit = {},
        onEditAssessmentClicked: (AssessmentMoment) -> Unit = {},
        onAssessmentScoreChanged: (SessionAssessmentField, Int?) -> Unit = { _, _ -> },
        onAssessmentEditorBack: () -> Unit = {},
        onSaveAssessmentClicked: () -> Unit = {},
        onKeepAssessmentEditing: () -> Unit = {},
        onDiscardAssessmentChanges: () -> Unit = {},
    ) {
        composeRule.setContent {
            AnclaTheme {
                SessionDetailScreen(
                    state = state,
                    onBackClicked = {},
                    onEditClicked = {},
                    onDateChanged = {},
                    onDurationChanged = {},
                    onTechniqueChanged = {},
                    onNoteChanged = onNoteChanged,
                    onGratitudeChanged = onGratitudeChanged,
                    onSaveClicked = onSaveClicked,
                    onCancelEdit = onCancelEdit,
                    onMoveToTrashClicked = {},
                    onDismissMoveToTrash = {},
                    onConfirmMoveToTrash = onConfirmMoveToTrash,
                    onKeepEditing = {},
                    onDiscardChanges = {},
                    onAddAssessmentClicked = onAddAssessmentClicked,
                    onEditAssessmentClicked = onEditAssessmentClicked,
                    onAssessmentScoreChanged = onAssessmentScoreChanged,
                    onAssessmentEditorBack = onAssessmentEditorBack,
                    onSaveAssessmentClicked = onSaveAssessmentClicked,
                    onKeepAssessmentEditing = onKeepAssessmentEditing,
                    onDiscardAssessmentChanges = onDiscardAssessmentChanges,
                    onMessageConsumed = {},
                )
            }
        }
    }

    private fun baseState(): SessionDetailUiState =
        SessionDetailUiState(
            detail = SessionDetailUiModel(
                idText = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                date = LocalDate.parse("2026-08-01"),
                dateText = "01/08/2026",
                durationText = "10 min",
                techniqueText = "Respiración sintética",
                noteText = "Nota sintética D3",
                sourceText = "Registro manual",
            ),
            techniqueOptions = listOf(SessionDetailTechniqueOption(null, "Sin especificar")),
            isLoading = false,
        )

    private fun emptyAssessmentValues(): List<SessionAssessmentScoreUiModel> =
        listOf(
            SessionAssessmentScoreUiModel(SessionAssessmentField.MOOD, "Estado de animo", null, "Sin registrar"),
            SessionAssessmentScoreUiModel(SessionAssessmentField.STRESS, "Estres", null, "Sin registrar"),
            SessionAssessmentScoreUiModel(SessionAssessmentField.ANXIETY, "Ansiedad", null, "Sin registrar"),
            SessionAssessmentScoreUiModel(SessionAssessmentField.ENERGY, "Energia", null, "Sin registrar"),
            SessionAssessmentScoreUiModel(SessionAssessmentField.MENTAL_NOISE, "Ruido mental", null, "Sin registrar"),
            SessionAssessmentScoreUiModel(SessionAssessmentField.FOCUS, "Foco", null, "Sin registrar"),
        )

    private companion object {
        val techniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    }
}
