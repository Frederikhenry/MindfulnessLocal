package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class Tag(
    @SerialName("id")
    val id: TagId,
    @SerialName("normalizedName")
    val normalizedName: String,
    @SerialName("displayName")
    val displayName: String,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("createdAt")
    val createdAt: Instant,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("updatedAt")
    val updatedAt: Instant,
) {
    init {
        requireDomain(normalizedName.isNotBlank()) {
            "normalizedName must not be blank."
        }
        requireDomain(displayName.isNotBlank()) {
            "displayName must not be blank."
        }
        requireDomain(updatedAt >= createdAt) {
            "updatedAt must not be before createdAt."
        }
    }
}
