package bo.com.fdx.mindfulnesslocal.feature.trash

import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId

data class TrashUiState(
    val items: List<TrashSessionUiModel> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val mutatingSessionIds: Set<MeditationSessionId> = emptySet(),
    val purgeConfirmationId: MeditationSessionId? = null,
    val userMessage: String? = null,
)

data class TrashSessionUiModel(
    val id: MeditationSessionId,
    val dateText: String,
    val durationText: String,
    val techniqueText: String,
    val notePreview: String?,
)
