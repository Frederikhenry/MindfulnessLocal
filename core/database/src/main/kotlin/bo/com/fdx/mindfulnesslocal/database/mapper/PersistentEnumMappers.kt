package bo.com.fdx.mindfulnesslocal.database.mapper

import bo.com.fdx.mindfulnesslocal.database.PersistenceMappingException
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision

fun TimePrecision.toPersistentValue(): String = when (this) {
    TimePrecision.DATE_ONLY -> "DATE_ONLY"
    TimePrecision.DATE_TIME -> "DATE_TIME"
}

fun String.toTimePrecision(): TimePrecision = when (this) {
    "DATE_ONLY" -> TimePrecision.DATE_ONLY
    "DATE_TIME" -> TimePrecision.DATE_TIME
    else -> unknown("TimePrecision", this)
}

fun SessionStatus.toPersistentValue(): String = when (this) {
    SessionStatus.DRAFT -> "DRAFT"
    SessionStatus.RUNNING -> "RUNNING"
    SessionStatus.PAUSED -> "PAUSED"
    SessionStatus.PLANNED -> "PLANNED"
    SessionStatus.COMPLETED -> "COMPLETED"
    SessionStatus.INTERRUPTED -> "INTERRUPTED"
    SessionStatus.CANCELLED -> "CANCELLED"
    SessionStatus.INCOMPLETE -> "INCOMPLETE"
    SessionStatus.DELETED -> "DELETED"
}

fun String.toSessionStatus(): SessionStatus = when (this) {
    "DRAFT" -> SessionStatus.DRAFT
    "RUNNING" -> SessionStatus.RUNNING
    "PAUSED" -> SessionStatus.PAUSED
    "PLANNED" -> SessionStatus.PLANNED
    "COMPLETED" -> SessionStatus.COMPLETED
    "INTERRUPTED" -> SessionStatus.INTERRUPTED
    "CANCELLED" -> SessionStatus.CANCELLED
    "INCOMPLETE" -> SessionStatus.INCOMPLETE
    "DELETED" -> SessionStatus.DELETED
    else -> unknown("SessionStatus", this)
}

fun RecordSource.toPersistentValue(): String = when (this) {
    RecordSource.MANUAL -> "MANUAL"
    RecordSource.LEGACY_IMPORT -> "LEGACY_IMPORT"
    RecordSource.RESTORE -> "RESTORE"
    RecordSource.SYNTHETIC_FIXTURE -> "SYNTHETIC_FIXTURE"
}

fun String.toRecordSource(): RecordSource = when (this) {
    "MANUAL" -> RecordSource.MANUAL
    "LEGACY_IMPORT" -> RecordSource.LEGACY_IMPORT
    "RESTORE" -> RecordSource.RESTORE
    "SYNTHETIC_FIXTURE" -> RecordSource.SYNTHETIC_FIXTURE
    else -> unknown("RecordSource", this)
}

fun AssessmentMoment.toPersistentValue(): String = when (this) {
    AssessmentMoment.BEFORE -> "BEFORE"
    AssessmentMoment.AFTER -> "AFTER"
}

fun String.toAssessmentMoment(): AssessmentMoment = when (this) {
    "BEFORE" -> AssessmentMoment.BEFORE
    "AFTER" -> AssessmentMoment.AFTER
    else -> unknown("AssessmentMoment", this)
}

fun CatalogCategory.toPersistentValue(): String = when (this) {
    CatalogCategory.TECHNIQUE -> "TECHNIQUE"
    CatalogCategory.EMOTION -> "EMOTION"
    CatalogCategory.BODY_SENSATION -> "BODY_SENSATION"
    CatalogCategory.DISTRACTION -> "DISTRACTION"
    CatalogCategory.CONTEXT -> "CONTEXT"
}

fun String.toCatalogCategory(): CatalogCategory = when (this) {
    "TECHNIQUE" -> CatalogCategory.TECHNIQUE
    "EMOTION" -> CatalogCategory.EMOTION
    "BODY_SENSATION" -> CatalogCategory.BODY_SENSATION
    "DISTRACTION" -> CatalogCategory.DISTRACTION
    "CONTEXT" -> CatalogCategory.CONTEXT
    else -> unknown("CatalogCategory", this)
}

fun ObservationCategory.toPersistentValue(): String = when (this) {
    ObservationCategory.EMOTION -> "EMOTION"
    ObservationCategory.BODY_SENSATION -> "BODY_SENSATION"
    ObservationCategory.DISTRACTION -> "DISTRACTION"
    ObservationCategory.CONTEXT -> "CONTEXT"
    ObservationCategory.CUSTOM -> "CUSTOM"
}

fun String.toObservationCategory(): ObservationCategory = when (this) {
    "EMOTION" -> ObservationCategory.EMOTION
    "BODY_SENSATION" -> ObservationCategory.BODY_SENSATION
    "DISTRACTION" -> ObservationCategory.DISTRACTION
    "CONTEXT" -> ObservationCategory.CONTEXT
    "CUSTOM" -> ObservationCategory.CUSTOM
    else -> unknown("ObservationCategory", this)
}

fun ObservationSource.toPersistentValue(): String = when (this) {
    ObservationSource.CATALOG -> "CATALOG"
    ObservationSource.FREE_TEXT -> "FREE_TEXT"
    ObservationSource.MIXED -> "MIXED"
}

fun String.toObservationSource(): ObservationSource = when (this) {
    "CATALOG" -> ObservationSource.CATALOG
    "FREE_TEXT" -> ObservationSource.FREE_TEXT
    "MIXED" -> ObservationSource.MIXED
    else -> unknown("ObservationSource", this)
}

private fun <T> unknown(typeName: String, value: String): T {
    throw PersistenceMappingException("Unknown persisted $typeName value: $value")
}
