package bo.com.fdx.mindfulnesslocal.domain.model

import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.Tag

data class SessionSnapshot(
    val session: MeditationSession,
    val assessments: List<SessionAssessment>,
    val observations: List<SessionObservation>,
    val tags: List<Tag>,
)
