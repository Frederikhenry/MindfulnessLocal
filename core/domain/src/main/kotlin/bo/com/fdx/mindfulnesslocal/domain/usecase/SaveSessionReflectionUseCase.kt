package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.model.ObservationDraft
import bo.com.fdx.mindfulnesslocal.domain.model.SaveSessionReflectionRequest
import bo.com.fdx.mindfulnesslocal.domain.model.SessionReflectionDraft
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionStatus

class SaveSessionReflectionUseCase(
    private val meditationRepository: MeditationRepository,
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        sessionId: MeditationSessionId,
        draft: SessionReflectionDraft,
    ): DataResult<SessionSnapshot> {
        val snapshot = when (val result = meditationRepository.getSession(sessionId)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        if (snapshot.session.status == SessionStatus.DELETED || snapshot.session.deletedAt != null) {
            return DataResult.Failure(invalidReflection("saveSessionReflection", sessionId.value, "Deleted sessions cannot be edited."))
        }

        val catalogItems = when (val result = loadObservationCatalogItems()) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        val catalogById = catalogItems.associateBy { it.id }
        draft.validationError(catalogById)?.let { return DataResult.Failure(it) }

        val controlledCatalogIds = catalogItems
            .filter { ObservationCatalogDefaults.isObservationCatalogKey(it.canonicalKey) }
            .map { it.id }
            .toSet()
        val existingControlled = snapshot.observations.filter { it.catalogItemId in controlledCatalogIds }
        val existingByKey = existingControlled.associateBy { it.logicalKey() }
        val draftByKey = draft.observations.associateBy { it.logicalKey() }
        val now = timeProvider.now()

        val observationsToInsert = mutableListOf<SessionObservation>()
        val observationsToUpdate = mutableListOf<SessionObservation>()
        for (observationDraft in draft.observations) {
            val rawText = observationDraft.rawText?.trim()?.ifBlank { null }
            val source = if (rawText == null) ObservationSource.CATALOG else ObservationSource.MIXED
            val existing = existingByKey[observationDraft.logicalKey()]
            if (existing == null) {
                observationsToInsert += SessionObservation(
                    id = observationDraft.newObservationId,
                    sessionId = sessionId,
                    category = observationDraft.category,
                    catalogItemId = observationDraft.catalogItemId,
                    rawText = rawText,
                    isPrimary = observationDraft.isPrimary,
                    intensity = observationDraft.intensity,
                    source = source,
                    createdAt = now,
                )
            } else {
                val updated = existing.copy(
                    rawText = rawText,
                    isPrimary = observationDraft.isPrimary,
                    intensity = observationDraft.intensity,
                    source = source,
                )
                if (updated != existing) {
                    observationsToUpdate += updated
                }
            }
        }

        val observationIdsToDelete = existingControlled
            .filterNot { it.logicalKey() in draftByKey }
            .map { it.id }

        val updatedSession = snapshot.session.copy(
            gratitudeText = draft.gratitudeText?.trim()?.ifBlank { null },
            updatedAt = now,
        )
        return meditationRepository.saveSessionReflection(
            SaveSessionReflectionRequest(
                session = updatedSession,
                observationsToInsert = observationsToInsert,
                observationsToUpdate = observationsToUpdate,
                observationIdsToDelete = observationIdsToDelete,
            ),
        )
    }

    private suspend fun loadObservationCatalogItems(): DataResult<List<CatalogItem>> {
        val items = mutableListOf<CatalogItem>()
        for (category in ObservationConceptualCategory.entries.map { it.storageCategory }.distinct()) {
            when (val result = catalogRepository.listByCategory(category)) {
                is DataResult.Failure -> return result
                is DataResult.Success -> items += result.value
            }
        }
        return DataResult.Success(items)
    }

    private fun SessionReflectionDraft.validationError(
        catalogById: Map<CatalogItemId, CatalogItem>,
    ): DataError.InvalidData? {
        val logicalKeys = observations.map { it.logicalKey() }
        if (logicalKeys.distinct().size != logicalKeys.size) {
            return invalidReflection("saveSessionReflection", null, "Duplicate observations in the same category.")
        }
        if (observations.groupBy { it.category }.any { (_, values) -> values.count { it.isPrimary } > 1 }) {
            return invalidReflection("saveSessionReflection", null, "Only one primary observation is allowed per category.")
        }
        for (draft in observations) {
            val catalogItem = catalogById[draft.catalogItemId]
                ?: return invalidReflection("saveSessionReflection", draft.catalogItemId.value, "Observation catalog item does not exist.")
            val conceptual = ObservationCatalogDefaults.conceptualCategoryFor(catalogItem.canonicalKey)
                ?: return invalidReflection("saveSessionReflection", catalogItem.id.value, "Unsupported observation catalog item.")
            if (catalogItem.category != conceptual.storageCategory || draft.category != conceptual.observationCategory) {
                return invalidReflection("saveSessionReflection", catalogItem.id.value, "Observation category does not match catalog item.")
            }
            if (draft.rawText != null && draft.rawText.trim().isBlank()) {
                return invalidReflection("saveSessionReflection", catalogItem.id.value, "Raw text must be null or non-blank.")
            }
        }
        val selectedDifficultyKeys = observations
            .mapNotNull { catalogById[it.catalogItemId]?.canonicalKey }
            .filter { it.startsWith("system.observation.difficulty.") || it.startsWith("user.observation.difficulty.") }
        if (
            ObservationCatalogDefaults.NoneDifficultyKey in selectedDifficultyKeys &&
            selectedDifficultyKeys.size > 1
        ) {
            return invalidReflection("saveSessionReflection", null, "Difficulty none is exclusive.")
        }
        return null
    }

    private fun ObservationDraft.logicalKey(): String =
        "${category.name}:${catalogItemId.value}"

    private fun SessionObservation.logicalKey(): String =
        "${category.name}:${catalogItemId?.value.orEmpty()}"
}

internal fun invalidReflection(
    operation: String,
    technicalId: String?,
    message: String,
): DataError.InvalidData = DataError.InvalidData(
    operation = operation,
    entity = "MeditationSession",
    technicalId = technicalId,
    cause = IllegalArgumentException(message),
)
