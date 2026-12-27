package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class SessionObservation(
    @SerialName("id")
    val id: SessionObservationId,
    @SerialName("sessionId")
    val sessionId: MeditationSessionId,
    @SerialName("category")
    val category: ObservationCategory,
    @SerialName("catalogItemId")
    val catalogItemId: CatalogItemId?,
    @SerialName("rawText")
    val rawText: String?,
    @SerialName("isPrimary")
    val isPrimary: Boolean,
    @SerialName("intensity")
    val intensity: Int?,
    @SerialName("source")
    val source: ObservationSource,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("createdAt")
    val createdAt: Instant,
) {
    init {
        requireScaleScore(intensity, "intensity")
        requireDomain(catalogItemId != null || rawText != null) {
            "SessionObservation requires catalogItemId or rawText."
        }
        requireDomain(rawText == null || rawText.isNotBlank()) {
            "rawText must be null or non-blank."
        }
    }
}
