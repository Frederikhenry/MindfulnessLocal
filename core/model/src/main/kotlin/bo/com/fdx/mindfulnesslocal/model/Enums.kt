package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TimePrecision {
    @SerialName("DATE_ONLY")
    DATE_ONLY,

    @SerialName("DATE_TIME")
    DATE_TIME,
}

@Serializable
enum class SessionStatus {
    @SerialName("DRAFT")
    DRAFT,

    @SerialName("RUNNING")
    RUNNING,

    @SerialName("PAUSED")
    PAUSED,

    @SerialName("PLANNED")
    PLANNED,

    @SerialName("COMPLETED")
    COMPLETED,

    @SerialName("INTERRUPTED")
    INTERRUPTED,

    @SerialName("CANCELLED")
    CANCELLED,

    @SerialName("INCOMPLETE")
    INCOMPLETE,

    @SerialName("DELETED")
    DELETED,
}

@Serializable
enum class RecordSource {
    @SerialName("MANUAL")
    MANUAL,

    @SerialName("LEGACY_IMPORT")
    LEGACY_IMPORT,

    @SerialName("RESTORE")
    RESTORE,

    @SerialName("SYNTHETIC_FIXTURE")
    SYNTHETIC_FIXTURE,
}

@Serializable
enum class AssessmentMoment {
    @SerialName("BEFORE")
    BEFORE,

    @SerialName("AFTER")
    AFTER,
}

@Serializable
enum class CatalogCategory {
    @SerialName("TECHNIQUE")
    TECHNIQUE,

    @SerialName("EMOTION")
    EMOTION,

    @SerialName("BODY_SENSATION")
    BODY_SENSATION,

    @SerialName("DISTRACTION")
    DISTRACTION,

    @SerialName("CONTEXT")
    CONTEXT,
}

@Serializable
enum class ObservationCategory {
    @SerialName("EMOTION")
    EMOTION,

    @SerialName("BODY_SENSATION")
    BODY_SENSATION,

    @SerialName("DISTRACTION")
    DISTRACTION,

    @SerialName("CONTEXT")
    CONTEXT,

    @SerialName("CUSTOM")
    CUSTOM,
}

@Serializable
enum class ObservationSource {
    @SerialName("CATALOG")
    CATALOG,

    @SerialName("FREE_TEXT")
    FREE_TEXT,

    @SerialName("MIXED")
    MIXED,
}
