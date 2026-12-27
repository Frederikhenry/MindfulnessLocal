package bo.com.fdx.mindfulnesslocal.domain.usecase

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
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComputePracticeInsightsUseCaseTest {
    private val useCase = ComputePracticeInsightsUseCase()
    private val zoneId = ZoneId.of("America/La_Paz")
    private val now = Instant.parse("2026-08-15T14:00:00Z")
    private val today = LocalDate.parse("2026-08-15")

    private val techBreath = CatalogItem(
        id = CatalogItemId("11111111-1111-4111-8111-111111111111"),
        category = CatalogCategory.TECHNIQUE,
        canonicalKey = "system.technique.breath_awareness",
        displayName = "Atención a la respiración",
        description = null,
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )
    private val obsCalm = CatalogItem(
        id = CatalogItemId("22222222-2222-4222-8222-222222222221"),
        category = CatalogCategory.EMOTION,
        canonicalKey = "system.observation.emotion.serenity",
        displayName = "Serenidad",
        description = null,
        isSystem = true,
        isActive = true,
        sortOrder = 1,
        createdAt = now,
        updatedAt = now,
    )
    private val obsDistractions = CatalogItem(
        id = CatalogItemId("22222222-2222-4222-8222-222222222222"),
        category = CatalogCategory.DISTRACTION,
        canonicalKey = "system.observation.difficulty.distractions",
        displayName = "Distracciones",
        description = null,
        isSystem = true,
        isActive = true,
        sortOrder = 2,
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun pairedMetricsPreserveZeroDistinctFromNullAndExcludeDeletedSessions() {
        val s1 = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000001")
        val s2 = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000002")
        val s3 = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000003")
        val deletedId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000099")

        val sessions = listOf(
            session(s1, today.minusDays(1), 600L, techBreath.id, TimePrecision.DATE_TIME, note = "Respiré mejor", gratitude = "Pausa"),
            session(s2, today.minusDays(3), 900L, techBreath.id, TimePrecision.DATE_ONLY, note = null, gratitude = null),
            // Session 3 has only AFTER (unpaired)
            session(s3, today.minusDays(5), 300L, null, TimePrecision.DATE_ONLY, note = "Rápida", gratitude = null),
            // Deleted session outside active stats even if assessments exist
            session(deletedId, today, 1200L, techBreath.id, TimePrecision.DATE_TIME, status = SessionStatus.DELETED),
        )

        val assessments = mapOf(
            // s1: stress 6 -> 0 (0 IS valid! delta = -6.0), focus 4 -> 8 (+4.0), energy 5 -> null (unpaired BEFORE only)
            s1 to listOf(
                assessment(s1, AssessmentMoment.BEFORE, stress = 6, focus = 4, energy = 5),
                assessment(s1, AssessmentMoment.AFTER, stress = 0, focus = 8, energy = null),
            ),
            // s2: stress 8 -> 4 (delta = -4.0), focus null -> 7 (afterOnly)
            s2 to listOf(
                assessment(s2, AssessmentMoment.BEFORE, stress = 8, focus = null),
                assessment(s2, AssessmentMoment.AFTER, stress = 4, focus = 7),
            ),
            // s3: unpaired AFTER only
            s3 to listOf(
                assessment(s3, AssessmentMoment.AFTER, stress = 2, focus = 9),
            ),
        )

        val observations = mapOf(
            s1 to listOf(obs(s1, ObservationCategory.EMOTION, obsCalm.id)),
            s2 to listOf(obs(s2, ObservationCategory.DISTRACTION, obsDistractions.id)),
        )

        val snapshot = useCase(
            sessions = sessions,
            assessmentsBySession = assessments,
            observationsBySession = observations,
            catalogItems = listOf(techBreath, obsCalm, obsDistractions),
            today = today,
            range = InsightsRange.DAYS_30,
        )

        assertEquals(3, snapshot.totalActiveSessionsAllTime)
        assertEquals(3, snapshot.totalSessionsInRange)
        assertEquals(30, snapshot.totalMinutesInRange)
        assertEquals(2, snapshot.pairedSessionsAnyMetric)

        val stress = snapshot.metricComparisons.first { it.metric == InsightMetricType.STRESS }
        assertEquals(2, stress.pairedCount) // s1 (6->0) + s2 (8->4), s3 is unpaired
        assertEquals(0, stress.beforeOnlyCount)
        assertEquals(1, stress.afterOnlyCount)
        assertEquals(7.0, requireNotNull(stress.beforeAverage), 0.01)
        assertEquals(2.0, requireNotNull(stress.afterAverage), 0.01) // (0 + 4) / 2 = 2.0 (proves 0 counted!)
        assertEquals(-5.0, requireNotNull(stress.rawDelta), 0.01)
        assertEquals(5.0, requireNotNull(stress.improvementMagnitude), 0.01)

        val focus = snapshot.metricComparisons.first { it.metric == InsightMetricType.FOCUS }
        assertEquals(1, focus.pairedCount)
        assertEquals(2, focus.afterOnlyCount)
        assertEquals(4.0, requireNotNull(focus.beforeAverage), 0.01)
        assertEquals(8.0, requireNotNull(focus.afterAverage), 0.01)

        val energy = snapshot.metricComparisons.first { it.metric == InsightMetricType.ENERGY }
        assertEquals(0, energy.pairedCount)
        assertEquals(1, energy.beforeOnlyCount)

        // Strengths & watch areas populated
        assertTrue(snapshot.strengths.any { it.contains("Estrés") && it.contains("5.0") })
        assertTrue(snapshot.watchAreas.any { it.contains("Distracciones") })

        // Missing data audit reflects s3 missing BEFORE and s1/s2/s3 missing gratitude (1/3 filled, 2/3 missing)
        val gratitudeStat = snapshot.missingFieldStats.first { it.dimension == MissingAuditDimension.GRATITUDE }
        assertEquals(1, gratitudeStat.filledCount)
        assertEquals(2, gratitudeStat.missingCount)
        assertEquals(s3, snapshot.latestSessionMissingPairedAssessmentId)

        // Techniques
        val breathTechStat = snapshot.techniqueBreakdown.first { it.techniqueId == techBreath.id }
        assertEquals(2, breathTechStat.sessionsCount)
        assertEquals(-5.0, requireNotNull(breathTechStat.averageStressDelta), 0.01)

        // Weekly buckets cover 8 weeks
        assertEquals(8, snapshot.weeklyBuckets.size)
        assertFalse(snapshot.weeklyBuckets.all { it.totalMinutes == 0 })
    }

    @Test
    fun rangeFilterRespects7DayWindowAndAllRange() {
        val recentId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000010")
        val oldId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-000000000011")

        val sessions = listOf(
            session(recentId, today.minusDays(2), 600L, techBreath.id, TimePrecision.DATE_ONLY),
            session(oldId, today.minusDays(45), 1200L, null, TimePrecision.DATE_ONLY),
        )

        val snapshot7 = useCase(
            sessions = sessions,
            assessmentsBySession = emptyMap(),
            observationsBySession = emptyMap(),
            catalogItems = listOf(techBreath),
            today = today,
            range = InsightsRange.DAYS_7,
        )
        assertEquals(1, snapshot7.totalSessionsInRange)
        assertEquals(10, snapshot7.totalMinutesInRange)
        assertEquals(2, snapshot7.totalActiveSessionsAllTime)
        assertFalse(snapshot7.hasAnyPairedComparison)
        assertNotNull(snapshot7.latestSessionMissingPairedAssessmentId)

        val snapshotAll = useCase(
            sessions = sessions,
            assessmentsBySession = emptyMap(),
            observationsBySession = emptyMap(),
            catalogItems = listOf(techBreath),
            today = today,
            range = InsightsRange.ALL,
        )
        assertEquals(2, snapshotAll.totalSessionsInRange)
        assertEquals(30, snapshotAll.totalMinutesInRange)
        assertNull(snapshotAll.metricComparisons.first().rawDelta)
    }

    private fun session(
        id: MeditationSessionId,
        date: LocalDate,
        durationSeconds: Long,
        techniqueId: CatalogItemId?,
        timePrecision: TimePrecision,
        note: String? = null,
        gratitude: String? = null,
        status: SessionStatus = SessionStatus.COMPLETED,
    ): MeditationSession = MeditationSession(
        id = id,
        localDate = date,
        startedAt = if (timePrecision == TimePrecision.DATE_TIME) date.atTime(7, 30).atZone(zoneId).toInstant() else null,
        endedAt = null,
        timePrecision = timePrecision,
        zoneId = zoneId,
        plannedDurationSeconds = null,
        actualDurationSeconds = durationSeconds,
        techniqueId = techniqueId,
        status = status,
        shortNote = note,
        gratitudeText = gratitude,
        source = RecordSource.SYNTHETIC_FIXTURE,
        sourceReference = "unit",
        createdAt = now,
        updatedAt = now,
        deletedAt = if (status == SessionStatus.DELETED) now else null,
    )

    private var idSeq = 0

    private fun assessment(
        sessionId: MeditationSessionId,
        moment: AssessmentMoment,
        stress: Int? = null,
        focus: Int? = null,
        energy: Int? = null,
    ): SessionAssessment {
        idSeq++
        return SessionAssessment(
            id = SessionAssessmentId("cccccccc-cccc-4ccc-8ccc-%012d".format(idSeq)),
            sessionId = sessionId,
            moment = moment,
            moodScore = null,
            stressScore = stress,
            anxietyScore = null,
            energyScore = energy,
            mentalNoiseScore = null,
            focusScore = focus,
            scaleVersion = 1,
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun obs(
        sessionId: MeditationSessionId,
        category: ObservationCategory,
        catalogItemId: CatalogItemId,
    ): SessionObservation {
        idSeq++
        return SessionObservation(
            id = SessionObservationId("dddddddd-dddd-4ddd-8ddd-%012d".format(idSeq)),
            sessionId = sessionId,
            category = category,
            catalogItemId = catalogItemId,
            rawText = null,
            isPrimary = false,
            intensity = null,
            source = ObservationSource.CATALOG,
            createdAt = now,
        )
    }
}
