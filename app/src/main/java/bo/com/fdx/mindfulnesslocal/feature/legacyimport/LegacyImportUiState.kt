package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import java.io.Serializable

enum class LegacyImportUiPhase {
    Idle,
    SelectingFile,
    Reading,
    Validating,
    Planning,
    PreviewReady,
    Applying,
    Completed,
    Failed,
}

enum class LegacyPreviewFilter(val label: String) {
    ALL("Todas"),
    READY("Listas"),
    REQUIRES_REVIEW("Revisión"),
    ALREADY_IMPORTED("Ya importadas"),
    INVALID("Inválidas"),
    EXCLUDED("Excluidas"),
}

enum class LegacyRowVisualStatus(val label: String) {
    READY("Lista"),
    LINKED("Vinculada"),
    REQUIRES_REVIEW("Requiere revisión"),
    INVALID("Inválida"),
    INCOMPATIBLE("Incompatible"),
    ALREADY_IMPORTED("Ya importada"),
    EXCLUDED("Excluida"),
}

enum class LegacyRowAction(val label: String) {
    RESOLVE_MIDNIGHT("Elegir hora o solo fecha"),
    RESOLVE_TECHNIQUE("Resolver técnica"),
    RESOLVE_DUPLICATE("Resolver duplicado"),
    TOGGLE_EXCLUDE("Omitir"),
    INCLUDE_AGAIN("Volver a incluir"),
    INSPECT_DETAIL("Ver detalle"),
}

data class LegacyExistingSessionSummaryUiModel(
    val sessionId: String,
    val dateText: String,
    val timeText: String?,
    val durationText: String,
    val techniqueText: String,
    val notePreview: String?,
)

data class LegacyTechniqueCandidateUiModel(
    val id: String,
    val displayName: String,
    val isSystem: Boolean,
    val isActive: Boolean,
    val isExactMatch: Boolean = false,
)

data class LegacyUnmappedTechniqueGroupUiModel(
    val normalizedKey: String,
    val rawDisplayName: String,
    val affectedRowCount: Int,
    val exactCandidate: LegacyTechniqueCandidateUiModel?,
    val suggestedCandidates: List<LegacyTechniqueCandidateUiModel>,
    val currentDecisionLabel: String?,
    val canCreateCustom: Boolean,
    val customCreationBlockedReason: String?,
)

data class LegacyImportSummaryUiModel(
    val totalRecords: Int,
    val newSessionsCount: Int,
    val linkedSessionsCount: Int,
    val alreadyImportedCount: Int,
    val possibleDuplicatesCount: Int,
    val requiresReviewCount: Int,
    val invalidCount: Int,
    val incompatibleCount: Int,
    val excludedCount: Int,
    val pendingCount: Int,
    val skippedCount: Int,
    val hasAmbiguousMidnight: Boolean,
    val unresolvedAmbiguousMidnightCount: Int,
    val totalAmbiguousMidnightCount: Int,
    val unresolvedTechniqueCount: Int,
    val unresolvedDuplicateCount: Int,
    val headlineSentences: List<String>,
) {
    val applicableChangesCount: Int
        get() = newSessionsCount + linkedSessionsCount

    val hasApplicableChanges: Boolean
        get() = applicableChangesCount > 0
}

data class LegacyRowItemUiModel(
    val sourceReference: String,
    val sheetIndex: Int,
    val excelRowNumber: Int,
    val rowPositionLabel: String,
    val dateText: String,
    val durationText: String,
    val techniqueText: String,
    val rawTechniqueName: String?,
    val status: LegacyRowVisualStatus,
    val statusLabel: String,
    val reasonText: String?,
    val warningText: String?,
    val isExcluded: Boolean,
    val hasAmbiguousMidnight: Boolean,
    val hasResolvedMidnight: Boolean,
    val needsTechniqueResolution: Boolean,
    val isDuplicateCandidate: Boolean,
    val isIncompatible: Boolean,
    val isInvalid: Boolean,
    val isAlreadyImported: Boolean,
    val availableActions: List<LegacyRowAction>,
    val matchedExistingSession: LegacyExistingSessionSummaryUiModel?,
    val observationCount: Int,
    val filterBuckets: Set<LegacyPreviewFilter>,
)

data class LegacyRowDetailUiModel(
    val sourceReference: String,
    val rowPositionLabel: String,
    val dateText: String,
    val rawDateText: String?,
    val durationText: String,
    val techniqueText: String,
    val rawTechniqueName: String?,
    val status: LegacyRowVisualStatus,
    val reasonText: String?,
    val warningText: String?,
    val shortNotePreview: String?,
    val gratitudePreview: String?,
    val observationSummaries: List<String>,
    val hasAmbiguousMidnight: Boolean,
    val needsTechniqueResolution: Boolean,
    val isDuplicateCandidate: Boolean,
    val isExcluded: Boolean,
    val matchedExistingSession: LegacyExistingSessionSummaryUiModel?,
)

data class LegacyImportErrorUiModel(
    val code: LegacyImportErrorCode,
    val title: String,
    val dataChangedText: String,
    val guidanceText: String,
    val canRetry: Boolean,
    val needsAnotherFile: Boolean,
    val isRecoverable: Boolean,
)

data class LegacyImportConfirmationUiModel(
    val newCount: Int,
    val linkedCount: Int,
    val skippedCount: Int,
    val alreadyImportedCount: Int,
    val pendingCount: Int,
    val invalidCount: Int,
    val primaryActionText: String,
    val explanatoryText: String,
    val planSha256: String,
)

data class LegacyImportResultUiModel(
    val batchId: String,
    val packageId: String,
    val importedCount: Int,
    val alreadyExistingCount: Int,
    val linkedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val durationMillis: Long,
    val durationText: String,
    val finalStatusLabel: String,
    val headlineText: String,
    val isVerifiedSuccess: Boolean,
    val canOpenHistory: Boolean,
)

data class LegacyImportRestorableMetadata(
    val packageId: String? = null,
    val selectedFileName: String? = null,
    val selectedFileSizeBytes: Long? = null,
    val activeFilterName: String = LegacyPreviewFilter.ALL.name,
    val selectedSourceReference: String? = null,
    val globalTimePolicyName: String? = null,
    val completedBatchId: String? = null,
    val wasApplying: Boolean = false,
    val wasPreviewReady: Boolean = false,
    val wasSelectingFile: Boolean = false,
    val lastPlanHash: String? = null,
) : Serializable {
    companion object {
        private const val serialVersionUID: Long = 2L
    }
}

data class LegacyImportUiState(
    val phase: LegacyImportUiPhase = LegacyImportUiPhase.Idle,
    val selectedFileName: String? = null,
    val selectedFileSizeBytes: Long? = null,
    val progressText: String? = null,
    val globalTimePolicy: LegacyTimePolicy? = null,
    val summary: LegacyImportSummaryUiModel? = null,
    val warnings: List<String> = emptyList(),
    val recoverableError: LegacyImportErrorUiModel? = null,
    val fatalError: LegacyImportErrorUiModel? = null,
    val activeFilter: LegacyPreviewFilter = LegacyPreviewFilter.ALL,
    val visibleRows: List<LegacyRowItemUiModel> = emptyList(),
    val selectedRowDetail: LegacyRowDetailUiModel? = null,
    val techniqueGroups: List<LegacyUnmappedTechniqueGroupUiModel> = emptyList(),
    val existingTechniques: List<LegacyTechniqueCandidateUiModel> = emptyList(),
    val confirmationState: LegacyImportConfirmationUiModel? = null,
    val pendingGlobalMidnightPolicy: LegacyTimePolicy? = null,
    val result: LegacyImportResultUiModel? = null,
    val completedBatchId: String? = null,
    val sanitizedTechnicalDetails: String? = null,
    val showTechnicalDetails: Boolean = false,
    val requestDocumentPicker: Boolean = false,
    val isReplacingPackage: Boolean = false,
    val isPlanStale: Boolean = false,
    val restoredPreviewRequiresReselection: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val isAwaitingDocumentResult: Boolean
        get() = phase == LegacyImportUiPhase.SelectingFile || isReplacingPackage

    val isInternalWorkRunning: Boolean
        get() = phase == LegacyImportUiPhase.Reading ||
            phase == LegacyImportUiPhase.Validating ||
            phase == LegacyImportUiPhase.Planning ||
            phase == LegacyImportUiPhase.Applying

    val isBusy: Boolean
        get() = isInternalWorkRunning

    val canAcceptDocumentResult: Boolean
        get() = isAwaitingDocumentResult || phase == LegacyImportUiPhase.Idle

    val blocksNavigation: Boolean
        get() = isInternalWorkRunning

    val canSelectPackage: Boolean
        get() = !isInternalWorkRunning &&
            !isAwaitingDocumentResult &&
            !requestDocumentPicker &&
            !isPlanStale

    val canRetry: Boolean
        get() = phase == LegacyImportUiPhase.Failed &&
            !isInternalWorkRunning &&
            !isAwaitingDocumentResult &&
            (recoverableError?.canRetry == true)

    val canConfirm: Boolean
        get() = phase == LegacyImportUiPhase.PreviewReady &&
            !isInternalWorkRunning &&
            !isAwaitingDocumentResult &&
            !isPlanStale &&
            summary?.hasApplicableChanges == true

    val canConfirmImport: Boolean
        get() = canConfirm
}
