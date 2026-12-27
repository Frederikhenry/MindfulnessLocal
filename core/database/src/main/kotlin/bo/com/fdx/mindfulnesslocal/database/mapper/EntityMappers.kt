package bo.com.fdx.mindfulnesslocal.database.mapper

import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.DataContractVersion
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun MeditationSession.toEntity(): MeditationSessionEntity = MeditationSessionEntity(
    id = id.value,
    localDate = localDate.toString(),
    startedAt = startedAt?.toString(),
    endedAt = endedAt?.toString(),
    timePrecision = timePrecision.toPersistentValue(),
    zoneId = zoneId.id,
    plannedDurationSeconds = plannedDurationSeconds,
    actualDurationSeconds = actualDurationSeconds,
    techniqueId = techniqueId?.value,
    status = status.toPersistentValue(),
    shortNote = shortNote,
    gratitudeText = gratitudeText,
    source = source.toPersistentValue(),
    sourceReference = sourceReference,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
    deletedAt = deletedAt?.toString(),
    schemaVersion = schemaVersion.value,
)

fun MeditationSessionEntity.toDomain(): MeditationSession = MeditationSession(
    id = MeditationSessionId(id),
    localDate = LocalDate.parse(localDate),
    startedAt = startedAt?.let(Instant::parse),
    endedAt = endedAt?.let(Instant::parse),
    timePrecision = timePrecision.toTimePrecision(),
    zoneId = ZoneId.of(zoneId),
    plannedDurationSeconds = plannedDurationSeconds,
    actualDurationSeconds = actualDurationSeconds,
    techniqueId = techniqueId?.let(::CatalogItemId),
    status = status.toSessionStatus(),
    shortNote = shortNote,
    gratitudeText = gratitudeText,
    source = source.toRecordSource(),
    sourceReference = sourceReference,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
    deletedAt = deletedAt?.let(Instant::parse),
    schemaVersion = DataContractVersion(schemaVersion),
)

fun SessionAssessment.toEntity(): SessionAssessmentEntity = SessionAssessmentEntity(
    id = id.value,
    sessionId = sessionId.value,
    moment = moment.toPersistentValue(),
    moodScore = moodScore,
    stressScore = stressScore,
    anxietyScore = anxietyScore,
    energyScore = energyScore,
    mentalNoiseScore = mentalNoiseScore,
    focusScore = focusScore,
    scaleVersion = scaleVersion,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

fun SessionAssessmentEntity.toDomain(): SessionAssessment = SessionAssessment(
    id = SessionAssessmentId(id),
    sessionId = MeditationSessionId(sessionId),
    moment = moment.toAssessmentMoment(),
    moodScore = moodScore,
    stressScore = stressScore,
    anxietyScore = anxietyScore,
    energyScore = energyScore,
    mentalNoiseScore = mentalNoiseScore,
    focusScore = focusScore,
    scaleVersion = scaleVersion,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
)

fun CatalogItem.toEntity(): CatalogItemEntity = CatalogItemEntity(
    id = id.value,
    category = category.toPersistentValue(),
    canonicalKey = canonicalKey,
    displayName = displayName,
    description = description,
    isSystem = isSystem,
    isActive = isActive,
    sortOrder = sortOrder,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

fun CatalogItemEntity.toDomain(): CatalogItem = CatalogItem(
    id = CatalogItemId(id),
    category = category.toCatalogCategory(),
    canonicalKey = canonicalKey,
    displayName = displayName,
    description = description,
    isSystem = isSystem,
    isActive = isActive,
    sortOrder = sortOrder,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
)

fun SessionObservation.toEntity(): SessionObservationEntity = SessionObservationEntity(
    id = id.value,
    sessionId = sessionId.value,
    category = category.toPersistentValue(),
    catalogItemId = catalogItemId?.value,
    rawText = rawText,
    isPrimary = isPrimary,
    intensity = intensity,
    source = source.toPersistentValue(),
    createdAt = createdAt.toString(),
)

fun SessionObservationEntity.toDomain(): SessionObservation = SessionObservation(
    id = SessionObservationId(id),
    sessionId = MeditationSessionId(sessionId),
    category = category.toObservationCategory(),
    catalogItemId = catalogItemId?.let(::CatalogItemId),
    rawText = rawText,
    isPrimary = isPrimary,
    intensity = intensity,
    source = source.toObservationSource(),
    createdAt = Instant.parse(createdAt),
)

fun Tag.toEntity(): TagEntity = TagEntity(
    id = id.value,
    normalizedName = normalizedName,
    displayName = displayName,
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

fun TagEntity.toDomain(): Tag = Tag(
    id = TagId(id),
    normalizedName = normalizedName,
    displayName = displayName,
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt),
)
