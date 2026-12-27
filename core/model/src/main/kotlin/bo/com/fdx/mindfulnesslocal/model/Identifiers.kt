package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@JvmInline
value class MeditationSessionId(
    @SerialName("value")
    val value: String,
) {
    init {
        requireUuid(value, "MeditationSessionId")
    }

    override fun toString(): String = value

    companion object {
        fun new(): MeditationSessionId = MeditationSessionId(UUID.randomUUID().toString())
    }
}

@Serializable
@JvmInline
value class SessionAssessmentId(
    @SerialName("value")
    val value: String,
) {
    init {
        requireUuid(value, "SessionAssessmentId")
    }

    override fun toString(): String = value

    companion object {
        fun new(): SessionAssessmentId = SessionAssessmentId(UUID.randomUUID().toString())
    }
}

@Serializable
@JvmInline
value class CatalogItemId(
    @SerialName("value")
    val value: String,
) {
    init {
        requireUuid(value, "CatalogItemId")
    }

    override fun toString(): String = value

    companion object {
        fun new(): CatalogItemId = CatalogItemId(UUID.randomUUID().toString())
    }
}

@Serializable
@JvmInline
value class SessionObservationId(
    @SerialName("value")
    val value: String,
) {
    init {
        requireUuid(value, "SessionObservationId")
    }

    override fun toString(): String = value

    companion object {
        fun new(): SessionObservationId = SessionObservationId(UUID.randomUUID().toString())
    }
}

@Serializable
@JvmInline
value class TagId(
    @SerialName("value")
    val value: String,
) {
    init {
        requireUuid(value, "TagId")
    }

    override fun toString(): String = value

    companion object {
        fun new(): TagId = TagId(UUID.randomUUID().toString())
    }
}

private fun requireUuid(value: String, typeName: String) {
    requireDomain(runCatching { UUID.fromString(value) }.isSuccess) {
        "$typeName must contain a portable UUID string."
    }
}
