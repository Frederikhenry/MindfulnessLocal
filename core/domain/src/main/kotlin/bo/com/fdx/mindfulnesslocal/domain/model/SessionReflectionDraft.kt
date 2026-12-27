package bo.com.fdx.mindfulnesslocal.domain.model

import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId

data class SessionReflectionDraft(
    val gratitudeText: String?,
    val observations: List<ObservationDraft>,
)

data class ObservationDraft(
    val newObservationId: SessionObservationId,
    val category: ObservationCategory,
    val catalogItemId: CatalogItemId,
    val rawText: String? = null,
    val isPrimary: Boolean = false,
    val intensity: Int? = null,
)

data class SaveSessionReflectionRequest(
    val session: bo.com.fdx.mindfulnesslocal.model.MeditationSession,
    val observationsToInsert: List<SessionObservation>,
    val observationsToUpdate: List<SessionObservation>,
    val observationIdsToDelete: List<SessionObservationId>,
)
