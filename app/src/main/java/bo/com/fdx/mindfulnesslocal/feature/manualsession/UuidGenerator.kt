package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId

fun interface UuidGenerator {
    fun newSessionId(): MeditationSessionId

    fun newAssessmentId(): SessionAssessmentId = SessionAssessmentId.new()

    fun newObservationId(): SessionObservationId = SessionObservationId.new()

    fun newCatalogItemId(): CatalogItemId = CatalogItemId.new()

    object Random : UuidGenerator {
        override fun newSessionId(): MeditationSessionId = MeditationSessionId.new()
    }
}
