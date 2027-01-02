package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.LocalDate

@Immutable
data class PostSaveAssessmentPrompt(
    val sessionId: MeditationSessionId,
    val sessionSummaryText: String,
    val stressScore: Int? = null,
    val energyScore: Int? = null,
    val focusScore: Int? = null,
    val isSaving: Boolean = false,
    val error: String? = null,
    val baselineStress: Int? = null,
    val baselineEnergy: Int? = null,
    val baselineFocus: Int? = null,
) {
    val hasAnyScore: Boolean
        get() = stressScore != null || energyScore != null || focusScore != null
}

enum class ManualSessionTimeMode {
    JUST_FINISHED,
    CHOOSE_DATE_TIME,
    DATE_ONLY,
}

@Immutable
data class ManualSessionUiState(
    val selectedDate: LocalDate,
    val timeMode: ManualSessionTimeMode = ManualSessionTimeMode.DATE_ONLY,
    val startTime: String = "",
    val durationMinutes: String = "",
    val selectedTechniqueId: String? = null,
    val note: String = "",
    val gratitudeText: String = "",
    val isReflectionExpanded: Boolean = false,
    val observationOptions: List<ObservationOptionUiModel> = emptyList(),
    val selectedObservationIds: Set<String> = emptySet(),
    val observationRawTextById: Map<String, String> = emptyMap(),
    val customObservationCategory: bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory? = null,
    val customObservationName: String = "",
    val reflectionLoadError: String? = null,
    val reflectionError: String? = null,
    val availableTechniques: List<TechniqueUiModel> = emptyList(),
    val recentSessions: List<RecentSessionUiModel> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val dateError: String? = null,
    val timeError: String? = null,
    val durationError: String? = null,
    val noteError: String? = null,
    val techniqueError: String? = null,
    val loadError: String? = null,
    val saveError: String? = null,
    val userMessage: String? = null,
    val formEntryMode: FormEntryMode = FormEntryMode.QUICK,
    val isBeforeSectionExpanded: Boolean = true,
    val isDuringSectionExpanded: Boolean = true,
    val isAfterSectionExpanded: Boolean = true,
    val observationFilterQuery: String = "",
    val fieldErrors: List<FormFieldError> = emptyList(),
    val validationSummaryMessage: String? = null,
    val firstErrorFieldId: FormFieldId? = null,
    val focusRequestToken: Long = 0L,
    val commonDurations: List<Int> = AdaptiveSuggestionsSnapshot.DEFAULT_DURATIONS,
    val pendingDraftRecovery: DraftRecoverySummary? = null,
    val showDraftSummaryDialog: Boolean = false,
    val showDiscardDraftConfirmation: Boolean = false,
    val hasMeaningfulUnsavedContent: Boolean = false,
    val draftSavedAtEpochMs: Long? = null,
    val adaptivePreferences: AdaptiveUxPreferences = AdaptiveUxPreferences(),
    val suggestedTechnique: SuggestedTechniqueUiModel? = null,
    val lastUsedTechnique: QuickTechniqueSuggestion? = null,
    val favoriteTechnique: QuickTechniqueSuggestion? = null,
    val frequentPatternSuggestion: FrequentPatternSuggestion? = null,
    val recommendedDurationMinutes: Int? = null,
    val durationReason: String? = null,
    val observationTiersByCategory: Map<bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory, CategoryObservationTiers> = emptyMap(),
    val expandedObservationCategories: Set<bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory> = emptySet(),
    val quickFrequentObservations: List<ObservationOptionUiModel> = emptyList(),
    val lastSessionObservationPreview: LastSessionObservationPreview? = null,
    val showRepeatLastObservationsPreview: Boolean = false,
    val showCustomizeRegistrationDialog: Boolean = false,
    val showAllObservationsSheet: Boolean = false,
    val allObservationsCategoryFilter: bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory? = null,
    val inlineCustomObservationCategory: bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory =
        bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory.BODY_SENSATION,
    val practicePulse: HomePracticePulse = HomePracticePulse(),
    val postSaveAssessmentPrompt: PostSaveAssessmentPrompt? = null,
    val externalPrefillSource: String? = null,
)
