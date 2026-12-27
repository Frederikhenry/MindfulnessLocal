package bo.com.fdx.mindfulnesslocal.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import bo.com.fdx.mindfulnesslocal.database.ANCLA_DATABASE_VERSION
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataFlowException
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionAssessmentId
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionObservationId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TagId
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.MindfulnessFixtures
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomRepositoryInstrumentedTest {
    private lateinit var db: AnclaDatabase
    private lateinit var meditationRepository: MeditationRepository
    private lateinit var catalogRepository: CatalogRepository
    private lateinit var tagRepository: TagRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AnclaDatabase::class.java,
        ).allowMainThreadQueries().build()
        val container = AnclaDataContainer(db)
        meditationRepository = container.meditationRepository
        catalogRepository = container.catalogRepository
        tagRepository = container.tagRepository
        assertEquals(1, intPragma("foreign_keys"))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun createAggregateAndReadSnapshotPreservesDomainValues() = runBlocking {
        insertTechnique()
        val tag = MindfulnessFixtures.tag()
        assertSuccess(tagRepository.insert(tag))

        val session = MindfulnessFixtures.dateTimeSession()
        val before = MindfulnessFixtures.beforeAssessment(session.id)
        val after = MindfulnessFixtures.afterAssessment(session.id)
        val observations = MindfulnessFixtures.observations(session.id)

        val snapshot = assertSuccess(
            meditationRepository.createSessionAggregate(
                CreateSessionAggregate(
                    session = session,
                    assessments = listOf(before, after),
                    observations = observations,
                    tagIds = listOf(tag.id),
                ),
            ),
        )

        assertSnapshotMatches(snapshot, session, 2, 2, 1)
        assertEquals(before, assertSuccess(meditationRepository.getAssessment(session.id, AssessmentMoment.BEFORE)))
        assertEquals(after, assertSuccess(meditationRepository.getAssessment(session.id, AssessmentMoment.AFTER)))

        val readOnce = assertSuccess(meditationRepository.getSession(session.id))
        assertEquals(session.id, readOnce.session.id)
        assertEquals(session.zoneId, readOnce.session.zoneId)
        assertEquals(900L, readOnce.session.actualDurationSeconds)
        assertEquals(TimePrecision.DATE_TIME, readOnce.session.timePrecision)
        assertEquals(SessionStatus.COMPLETED, readOnce.session.status)
        assertEquals(observations.map { it.id }, readOnce.observations.map { it.id })
        assertEquals(tag.id, readOnce.tags.single().id)
    }

    @Test
    fun createAggregateRollsBackWhenTagLinkFails() = runBlocking {
        insertTechnique()
        val session = MindfulnessFixtures.dateTimeSession()
        val missingTagId = TagId("99999999-9999-4999-8999-999999999991")

        val result = meditationRepository.createSessionAggregate(
            CreateSessionAggregate(
                session = session,
                assessments = listOf(MindfulnessFixtures.beforeAssessment(session.id)),
                observations = MindfulnessFixtures.observations(session.id),
                tagIds = listOf(missingTagId),
            ),
        )

        assertFailure<DataError.ConstraintViolation>(result)
        assertNull(db.meditationSessionDao().getById(session.id.value))
        assertTrue(db.sessionAssessmentDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionObservationDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionTagDao().listTagsForSession(session.id.value).isEmpty())
    }

    @Test
    fun activeTrashFlowsSoftDeleteRestoreOrderingAndRangeWork() = runBlocking {
        val emissions = mutableListOf<List<MeditationSession>>()
        val collector = launch {
            meditationRepository.observeActiveSessions().take(2).toList(emissions)
        }
        waitUntil { emissions.size == 1 }

        val newest = MindfulnessFixtures.dateOnlySession()
        assertSuccess(meditationRepository.createSessionAggregate(CreateSessionAggregate(newest)))

        withTimeout(2_000) { collector.join() }
        assertTrue(emissions.first().isEmpty())
        assertEquals(listOf(newest.id), emissions.last().map { it.id })

        insertTechnique()
        val middle = MindfulnessFixtures.dateTimeSession()
        val older = MindfulnessFixtures.dateTimeSession().copy(
            id = MeditationSessionId("22222222-2222-4222-8222-222222222223"),
            localDate = LocalDate.parse("2024-01-16"),
            startedAt = Instant.parse("2024-01-16T11:30:00Z"),
            endedAt = Instant.parse("2024-01-16T11:45:00Z"),
        )
        assertSuccess(meditationRepository.createSessionAggregate(CreateSessionAggregate(middle)))
        assertSuccess(meditationRepository.createSessionAggregate(CreateSessionAggregate(older)))

        assertEquals(3, assertSuccess(meditationRepository.countActive()))
        assertEquals(listOf(newest.id, older.id, middle.id), meditationRepository.observeActiveSessions().first().map { it.id })
        assertEquals(
            listOf(older.id, middle.id),
            assertSuccess(
                meditationRepository.findActiveByDateRange(
                    LocalDate.parse("2024-01-01"),
                    LocalDate.parse("2024-01-31"),
                ),
            ).map { it.id },
        )

        assertSuccess(
            meditationRepository.moveToTrash(
                id = newest.id,
                deletedAt = Instant.parse("2024-03-01T12:00:00Z"),
                updatedAt = Instant.parse("2024-03-01T12:00:00Z"),
            ),
        )
        assertEquals(2, assertSuccess(meditationRepository.countActive()))
        assertEquals(1, assertSuccess(meditationRepository.countTrash()))
        assertEquals(newest.id, meditationRepository.observeTrash().first().single().id)

        assertSuccess(
            meditationRepository.restoreFromTrash(
                id = newest.id,
                restoredStatus = SessionStatus.INCOMPLETE,
                updatedAt = Instant.parse("2024-03-01T12:05:00Z"),
            ),
        )
        assertEquals(3, assertSuccess(meditationRepository.countActive()))
        assertEquals(0, assertSuccess(meditationRepository.countTrash()))
        assertNull(assertSuccess(meditationRepository.getSession(newest.id)).session.deletedAt)
    }

    @Test
    fun purgePermanentlyCascadesOwnedRowsAndPreservesIndependentTag() = runBlocking {
        insertTechnique()
        val tag = MindfulnessFixtures.tag()
        assertSuccess(tagRepository.insert(tag))
        val session = MindfulnessFixtures.dateTimeSession()
        assertSuccess(
            meditationRepository.createSessionAggregate(
                CreateSessionAggregate(
                    session = session,
                    assessments = listOf(MindfulnessFixtures.beforeAssessment(session.id)),
                    observations = MindfulnessFixtures.observations(session.id),
                    tagIds = listOf(tag.id),
                ),
            ),
        )

        assertSuccess(meditationRepository.purgePermanently(session.id))

        assertFailure<DataError.NotFound>(meditationRepository.getSession(session.id))
        assertTrue(db.sessionAssessmentDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionObservationDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionTagDao().listTagsForSession(session.id.value).isEmpty())
        assertEquals(tag.id, assertSuccess(tagRepository.getById(tag.id)).id)
    }

    @Test
    fun updateSessionAndSaveAssessmentDoNotReplaceTheAggregate() = runBlocking {
        insertTechnique()
        val tag = MindfulnessFixtures.tag()
        assertSuccess(tagRepository.insert(tag))
        val session = MindfulnessFixtures.dateTimeSession()
        assertSuccess(
            meditationRepository.createSessionAggregate(
                CreateSessionAggregate(
                    session = session,
                    assessments = listOf(
                        MindfulnessFixtures.beforeAssessment(session.id),
                        MindfulnessFixtures.afterAssessment(session.id),
                    ),
                    observations = MindfulnessFixtures.observations(session.id),
                    tagIds = listOf(tag.id),
                ),
            ),
        )

        val updated = session.copy(
            shortNote = "Synthetic updated note.",
            updatedAt = Instant.parse("2024-01-01T12:10:00Z"),
        )
        assertEquals(updated, assertSuccess(meditationRepository.updateSession(updated)))
        val snapshot = assertSuccess(meditationRepository.getSession(session.id))
        assertSnapshotMatches(snapshot, updated, 2, 2, 1)

        val changedBefore = MindfulnessFixtures.beforeAssessment(session.id).copy(
            moodScore = 5,
            updatedAt = Instant.parse("2024-01-01T12:11:00Z"),
        )
        assertEquals(changedBefore, assertSuccess(meditationRepository.saveAssessment(changedBefore)))
        assertEquals(AssessmentMoment.AFTER, assertSuccess(meditationRepository.getAssessment(session.id, AssessmentMoment.AFTER)).moment)

        val duplicateBefore = changedBefore.copy(
            id = SessionAssessmentId("55555555-5555-4555-8555-555555555556"),
        )
        assertFailure<DataError.ConstraintViolation>(meditationRepository.saveAssessment(duplicateBefore))
        assertFailure<DataError.NotFound>(meditationRepository.updateSession(updated.copy(id = missingSessionId())))
    }

    @Test
    fun observationsAndTagLinksAreExplicitAndNonDestructive() = runBlocking {
        val session = MindfulnessFixtures.dateOnlySession()
        val tag = MindfulnessFixtures.tag()
        val observations = MindfulnessFixtures.observations(session.id)
        assertSuccess(tagRepository.insert(tag))
        assertSuccess(meditationRepository.createSessionAggregate(CreateSessionAggregate(session)))

        assertSuccess(meditationRepository.addObservation(observations[0]))
        assertSuccess(meditationRepository.addObservation(observations[1]))
        assertEquals(2, assertSuccess(meditationRepository.getSession(session.id)).observations.size)

        assertSuccess(meditationRepository.removeObservation(observations[0].id))
        val afterRemoval = assertSuccess(meditationRepository.getSession(session.id))
        assertEquals(listOf(observations[1].id), afterRemoval.observations.map { it.id })

        assertSuccess(meditationRepository.attachTag(session.id, tag.id, Instant.parse("2024-01-01T12:12:00Z")))
        assertFailure<DataError.ConstraintViolation>(
            meditationRepository.attachTag(session.id, tag.id, Instant.parse("2024-01-01T12:13:00Z")),
        )
        assertEquals(tag.id, assertSuccess(meditationRepository.getSession(session.id)).tags.single().id)

        assertSuccess(meditationRepository.detachTag(session.id, tag.id))
        assertTrue(assertSuccess(meditationRepository.getSession(session.id)).tags.isEmpty())
        assertFailure<DataError.NotFound>(meditationRepository.detachTag(session.id, tag.id))
        assertFailure<DataError.NotFound>(
            meditationRepository.removeObservation(SessionObservationId("77777777-7777-4777-8777-777777777771")),
        )
    }

    @Test
    fun catalogAndTagRepositoriesExposeDomainOnlyAndTranslateConflicts() = runBlocking {
        val technique = MindfulnessFixtures.techniqueCatalogItem()
        assertSuccess(catalogRepository.insert(technique))
        assertEquals(technique.id, catalogRepository.observeCatalogItems(CatalogCategory.TECHNIQUE).first().single().id)
        assertEquals(technique.id, catalogRepository.observeActiveCatalogItems().first().single().id)
        assertEquals(technique.id, assertSuccess(catalogRepository.listByCategory(CatalogCategory.TECHNIQUE)).single().id)
        assertEquals(technique.id, assertSuccess(catalogRepository.getById(technique.id)).id)
        assertEquals(
            technique.id,
            assertSuccess(catalogRepository.findByCanonicalKey(CatalogCategory.TECHNIQUE, technique.canonicalKey)).id,
        )

        val duplicateTechnique = technique.copy(
            id = CatalogItemId("11111111-1111-4111-8111-111111111112"),
        )
        assertFailure<DataError.ConstraintViolation>(catalogRepository.insert(duplicateTechnique))

        assertSuccess(catalogRepository.deactivate(technique.id, Instant.parse("2024-01-01T12:20:00Z")))
        assertFalse(assertSuccess(catalogRepository.getById(technique.id)).isActive)
        assertSuccess(catalogRepository.setActive(technique.id, true, Instant.parse("2024-01-01T12:20:30Z")))
        assertTrue(assertSuccess(catalogRepository.getById(technique.id)).isActive)

        val tag = MindfulnessFixtures.tag()
        assertSuccess(tagRepository.insert(tag))
        assertEquals(tag.id, tagRepository.observeTags().first().single().id)
        assertEquals(tag.id, assertSuccess(tagRepository.findByNormalizedName(tag.normalizedName)).id)
        assertEquals(tag.id, assertSuccess(tagRepository.getById(tag.id)).id)
        val updatedTag = tag.copy(displayName = "Synthetic Updated", updatedAt = Instant.parse("2024-01-01T12:21:00Z"))
        assertEquals("Synthetic Updated", assertSuccess(tagRepository.update(updatedTag)).displayName)

        assertFailure<DataError.ConstraintViolation>(
            tagRepository.insert(updatedTag.copy(id = TagId("99999999-9999-4999-8999-999999998888"))),
        )
        assertFailure<DataError.NotFound>(catalogRepository.deactivate(CatalogItemId("11111111-1111-4111-8111-111111111119"), Instant.parse("2024-01-01T12:22:00Z")))
        assertFailure<DataError.NotFound>(tagRepository.getById(TagId("99999999-9999-4999-8999-999999999111")))
    }

    @Test
    fun invalidMappingNotFoundAndInvalidDataUseTypedBoundaries() = runBlocking {
        val invalid = MindfulnessFixtures.dateOnlySession().toEntity().copy(
            id = "33333333-3333-4333-8333-333333333334",
            status = "UNKNOWN_STATUS",
        )
        db.meditationSessionDao().insert(invalid)

        assertFailure<DataError.MappingFailure>(
            meditationRepository.getSession(MeditationSessionId(invalid.id)),
        )

        try {
            meditationRepository.observeActiveSessions().first()
            fail("Expected mapping failure from Flow")
        } catch (expected: DataFlowException) {
            assertTrue(expected.error is DataError.MappingFailure)
        }

        assertFailure<DataError.NotFound>(meditationRepository.getSession(missingSessionId()))
        assertFailure<DataError.InvalidData>(
            meditationRepository.restoreFromTrash(
                id = missingSessionId(),
                restoredStatus = SessionStatus.DELETED,
                updatedAt = Instant.parse("2024-01-01T12:30:00Z"),
            ),
        )
    }

    @Test
    fun schemaVersionAndExportedSchemaHashesMatchCanonicalSchemas() {
        assertEquals(3, ANCLA_DATABASE_VERSION)
        val schemaV1Bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/1.json")
            .use { it.readBytes() }
        val schemaV2Bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/2.json")
            .use { it.readBytes() }
        val schemaV3Bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/3.json")
            .use { it.readBytes() }

        assertEquals(SCHEMA_V1_SHA256, schemaV1Bytes.sha256())
        assertEquals(SCHEMA_V2_SHA256, schemaV2Bytes.sha256())
        assertEquals(SCHEMA_V3_SHA256, schemaV3Bytes.sha256())
    }

    @Test
    fun rawDaoStillRejectsDuplicateSessionTagsAtStorageLevel() {
        val session = MindfulnessFixtures.dateOnlySession()
        val tag = MindfulnessFixtures.tag()
        db.meditationSessionDao().insert(session.toEntity())
        db.tagDao().insert(tag.toEntity())
        val link = SessionTagEntity(session.id.value, tag.id.value, "2024-01-01T12:00:00Z")

        db.sessionTagDao().link(link)
        try {
            db.sessionTagDao().link(link)
            fail("Expected duplicate session_tags to fail")
        } catch (expected: SQLiteConstraintException) {
            assertNotNull(expected)
        }
    }

    private suspend fun insertTechnique() {
        assertSuccess(catalogRepository.insert(MindfulnessFixtures.techniqueCatalogItem()))
    }

    private fun assertSnapshotMatches(
        snapshot: SessionSnapshot,
        session: MeditationSession,
        assessmentCount: Int,
        observationCount: Int,
        tagCount: Int,
    ) {
        assertEquals(session, snapshot.session)
        assertEquals(assessmentCount, snapshot.assessments.size)
        assertEquals(observationCount, snapshot.observations.size)
        assertEquals(tagCount, snapshot.tags.size)
    }

    private fun <T> assertSuccess(result: DataResult<T>): T = when (result) {
        is DataResult.Success -> result.value
        is DataResult.Failure -> throw AssertionError(result.error.safeMessage)
    }

    private inline fun <reified E : DataError> assertFailure(result: DataResult<*>) {
        when (result) {
            is DataResult.Success -> fail("Expected ${E::class.java.simpleName}, got success.")
            is DataResult.Failure -> assertTrue(
                "Expected ${E::class.java.simpleName}, got ${result.error::class.java.simpleName}.",
                result.error is E,
            )
        }
    }

    private suspend fun waitUntil(predicate: () -> Boolean) {
        withTimeout(2_000) {
            while (!predicate()) {
                delay(10)
            }
        }
    }

    private fun missingSessionId(): MeditationSessionId =
        MeditationSessionId("00000000-0000-4000-8000-000000000001")

    private fun intPragma(name: String): Int {
        db.openHelper.writableDatabase.query("PRAGMA $name").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(this)
            .joinToString(separator = "") { "%02X".format(it) }

    private companion object {
        const val SCHEMA_V1_SHA256 = "CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6"
        const val SCHEMA_V2_SHA256 = "2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC"
        const val SCHEMA_V3_SHA256 = "B57028CDF8E5EAAEA38018EF5436BF2B61EE6801CABE5F0ADD843A656BF84116"
    }
}
