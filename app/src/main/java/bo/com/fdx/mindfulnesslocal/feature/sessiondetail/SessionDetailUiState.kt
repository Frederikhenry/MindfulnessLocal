package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import java.time.LocalDate

data class SessionDetailUiState(
    val detail: SessionDetailUiModel? = null,
    val assessments: List<SessionAssessmentUiModel> = emptyList(),
    val techniqueOptions: List<SessionDetailTechniqueOption> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isEditing: Boolean = false,
    val editDate: LocalDate? = null,
    val editDurationMinutes: String = "",
    val editTechniqueId: String? = null,
    val editNote: String = "",
    val editGratitudeText: String = "",
    val isDurationEditable: Boolean = true,
    val dateError: String? = null,
    val durationError: String? = null,
    val techniqueError: String? = null,
    val noteError: String? = null,
    val mutationError: String? = null,
    val isSaving: Boolean = false,
    val isMovingToTrash: Boolean = false,
    val assessmentEditor: SessionAssessmentEditorUiState? = null,
    val showMoveToTrashConfirmation: Boolean = false,
    val showDiscardChangesConfirmation: Boolean = false,
    val showDiscardAssessmentChangesConfirmation: Boolean = false,
    val userMessage: String? = null,
    val navigateHomeMessage: String? = null,
)

data class SessionDetailUiModel(
    val idText: String,
    val date: LocalDate,
    val dateText: String,
    val timeText: String? = null,
    val durationText: String,
    val techniqueText: String,
    val noteText: String,
    val sourceText: String,
    val gratitudeText: String = "Sin agradecimiento registrado",
    val observationCount: Int = 0,
    val observations: List<SessionObservationDetailUiModel> = emptyList(),
)

data class SessionObservationDetailUiModel(
    val id: String,
    val categoryTitle: String,
    val label: String,
    val rawText: String?,
    val canonicalKey: String?,
)

data class SessionDetailTechniqueOption(
    val id: CatalogItemId?,
    val name: String,
)

data class SessionAssessmentUiModel(
    val moment: AssessmentMoment,
    val title: String,
    val emptyText: String,
    val actionText: String,
    val hasAssessment: Boolean,
    val canEdit: Boolean,
    val values: List<SessionAssessmentScoreUiModel>,
)

data class SessionAssessmentScoreUiModel(
    val field: SessionAssessmentField,
    val label: String,
    val value: Int?,
    val valueText: String,
    val baselineScore: Int? = null,
)

data class SessionAssessmentEditorUiState(
    val moment: AssessmentMoment,
    val title: String,
    val values: List<SessionAssessmentScoreUiModel>,
    val error: String? = null,
    val isSaving: Boolean = false,
    val hasChanges: Boolean = false,
)

enum class SessionAssessmentField {
    MOOD,
    STRESS,
    ANXIETY,
    ENERGY,
    MENTAL_NOISE,
    FOCUS,
}
