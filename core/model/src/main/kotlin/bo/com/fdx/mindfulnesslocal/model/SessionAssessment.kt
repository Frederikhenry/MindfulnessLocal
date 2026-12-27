package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class SessionAssessment(
    @SerialName("id")
    val id: SessionAssessmentId,
    @SerialName("sessionId")
    val sessionId: MeditationSessionId,
    @SerialName("moment")
    val moment: AssessmentMoment,
    @SerialName("moodScore")
    val moodScore: Int?,
    @SerialName("stressScore")
    val stressScore: Int?,
    @SerialName("anxietyScore")
    val anxietyScore: Int?,
    @SerialName("energyScore")
    val energyScore: Int?,
    @SerialName("mentalNoiseScore")
    val mentalNoiseScore: Int?,
    @SerialName("focusScore")
    val focusScore: Int?,
    @SerialName("scaleVersion")
    val scaleVersion: Int = 1,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("createdAt")
    val createdAt: Instant,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("updatedAt")
    val updatedAt: Instant,
) {
    init {
        requireScaleScore(moodScore, "moodScore")
        requireScaleScore(stressScore, "stressScore")
        requireScaleScore(anxietyScore, "anxietyScore")
        requireScaleScore(energyScore, "energyScore")
        requireScaleScore(mentalNoiseScore, "mentalNoiseScore")
        requireScaleScore(focusScore, "focusScore")
        requireDomain(scaleVersion >= 1) {
            "scaleVersion must be positive."
        }
        requireDomain(updatedAt >= createdAt) {
            "updatedAt must not be before createdAt."
        }
    }
}
