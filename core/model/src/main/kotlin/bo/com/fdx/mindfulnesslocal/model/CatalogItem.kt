package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class CatalogItem(
    @SerialName("id")
    val id: CatalogItemId,
    @SerialName("category")
    val category: CatalogCategory,
    @SerialName("canonicalKey")
    val canonicalKey: String,
    @SerialName("displayName")
    val displayName: String,
    @SerialName("description")
    val description: String?,
    @SerialName("isSystem")
    val isSystem: Boolean,
    @SerialName("isActive")
    val isActive: Boolean,
    @SerialName("sortOrder")
    val sortOrder: Int,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("createdAt")
    val createdAt: Instant,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("updatedAt")
    val updatedAt: Instant,
) {
    init {
        requireDomain(canonicalKey.isNotBlank()) {
            "canonicalKey must not be blank."
        }
        requireDomain(displayName.isNotBlank()) {
            "displayName must not be blank."
        }
        requireDomain(sortOrder >= 0) {
            "sortOrder must be non-negative."
        }
        requireDomain(updatedAt >= createdAt) {
            "updatedAt must not be before createdAt."
        }
    }
}
