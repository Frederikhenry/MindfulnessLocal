package bo.com.fdx.mindfulnesslocal.domain.model

import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.TagId
import java.time.Instant

data class CreateSessionAggregate(
    val session: MeditationSession,
    val assessments: List<SessionAssessment> = emptyList(),
    val observations: List<SessionObservation> = emptyList(),
    val tagIds: List<TagId> = emptyList(),
    val tagLinkedAt: Instant = session.createdAt,
)
