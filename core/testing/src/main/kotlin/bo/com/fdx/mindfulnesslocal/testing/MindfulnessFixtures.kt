package bo.com.fdx.mindfulnesslocal.testing

import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object MindfulnessFixtures {
    private val zone: ZoneId = ZoneId.of("America/La_Paz")
    private val createdAt: Instant = Instant.parse("2024-01-01T12:00:00Z")
    val breathingTechniqueId: CatalogItemId = CatalogItemId("11111111-1111-4111-8111-111111111111")

    fun techniqueCatalogItem(): CatalogItem = CatalogItem(
        id = breathingTechniqueId,
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "synthetic_breath_attention",
        displayName = "Synthetic breath attention",
        description = "Fictitious fixture technique.",
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    fun dateTimeSession(): MeditationSession = MeditationSession(
        id = MeditationSessionId("22222222-2222-4222-8222-222222222222"),
        localDate = LocalDate.parse("2024-01-15"),
        startedAt = Instant.parse("2024-01-15T11:30:00Z"),
        endedAt = Instant.parse("2024-01-15T11:45:00Z"),
        timePrecision = TimePrecision.DATE_TIME,
        zoneId = zone,
        plannedDurationSeconds = 900,
        actualDurationSeconds = 900,
        techniqueId = breathingTechniqueId,
        status = SessionStatus.COMPLETED,
        shortNote = "Synthetic note.",
        gratitudeText = "Synthetic gratitude text.",
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "fixture/date-time",
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = null,
    )

    fun dateOnlySession(): MeditationSession = MeditationSession(
        id = MeditationSessionId("33333333-3333-4333-8333-333333333333"),
        localDate = LocalDate.parse("2024-02-20"),
        startedAt = null,
        endedAt = null,
        timePrecision = TimePrecision.DATE_ONLY,
        zoneId = zone,
        plannedDurationSeconds = null,
        actualDurationSeconds = null,
        techniqueId = null,
        status = SessionStatus.INCOMPLETE,
        shortNote = null,
        gratitudeText = null,
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "fixture/date-only",
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = null,
    )

    fun deletedSession(): MeditationSession = dateTimeSession().copy(
        id = MeditationSessionId("44444444-4444-4444-8444-444444444444"),
        status = SessionStatus.DELETED,
        deletedAt = Instant.parse("2024-01-16T12:00:00Z"),
    )

    fun beforeAssessment(sessionId: MeditationSessionId = dateTimeSession().id): SessionAssessment =
        SessionAssessment(
            id = SessionAssessmentId("55555555-5555-4555-8555-555555555555"),
            sessionId = sessionId,
            moment = AssessmentMoment.BEFORE,
            moodScore = 4,
            stressScore = 7,
            anxietyScore = 6,
            energyScore = 5,
            mentalNoiseScore = 8,
            focusScore = null,
            createdAt = createdAt,
            updatedAt = createdAt,
        )

    fun afterAssessment(sessionId: MeditationSessionId = dateTimeSession().id): SessionAssessment =
        SessionAssessment(
            id = SessionAssessmentId("66666666-6666-4666-8666-666666666666"),
            sessionId = sessionId,
            moment = AssessmentMoment.AFTER,
            moodScore = 6,
            stressScore = 3,
            anxietyScore = 2,
            energyScore = 6,
            mentalNoiseScore = 4,
            focusScore = 7,
            createdAt = createdAt,
            updatedAt = createdAt,
        )

    fun observations(sessionId: MeditationSessionId = dateTimeSession().id): List<SessionObservation> =
        listOf(
            SessionObservation(
                id = SessionObservationId("77777777-7777-4777-8777-777777777777"),
                sessionId = sessionId,
                category = ObservationCategory.CONTEXT,
                catalogItemId = null,
                rawText = "Synthetic quiet room.",
                isPrimary = true,
                intensity = 3,
                source = ObservationSource.FREE_TEXT,
                createdAt = createdAt,
            ),
            SessionObservation(
                id = SessionObservationId("88888888-8888-4888-8888-888888888888"),
                sessionId = sessionId,
                category = ObservationCategory.DISTRACTION,
                catalogItemId = null,
                rawText = "Synthetic intermittent thought.",
                isPrimary = false,
                intensity = null,
                source = ObservationSource.FREE_TEXT,
                createdAt = createdAt,
            ),
        )

    fun tag(): Tag = Tag(
        id = TagId("99999999-9999-4999-8999-999999999999"),
        normalizedName = "synthetic",
        displayName = "Synthetic",
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}
