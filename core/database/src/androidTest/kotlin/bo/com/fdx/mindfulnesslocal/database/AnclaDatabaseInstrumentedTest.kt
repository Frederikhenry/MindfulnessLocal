package bo.com.fdx.mindfulnesslocal.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toDomain
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.testing.MindfulnessFixtures
import java.time.Instant
import java.time.LocalDate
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
class AnclaDatabaseInstrumentedTest {
    private lateinit var db: AnclaDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AnclaDatabase::class.java,
        ).allowMainThreadQueries().build()
        assertEquals(1, intPragma("foreign_keys"))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun databaseVersionNameAndExportedSchemaOpen() {
        assertEquals(3, ANCLA_DATABASE_VERSION)
        assertEquals("ancla.db", ANCLA_DATABASE_NAME)

        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("bo.com.fdx.mindfulnesslocal.database.AnclaDatabase/3.json")
            .bufferedReader()
            .use { it.readText() }

        assertTrue(schema.contains("\"version\": 3"))
        assertTrue(schema.contains("\"tableName\": \"meditation_sessions\""))
        assertTrue(schema.contains("\"tableName\": \"session_tags\""))
        assertTrue(schema.contains("\"tableName\": \"legacy_import_batches\""))
        assertTrue(schema.contains("\"tableName\": \"legacy_import_records\""))
        assertTrue(schema.contains("\"tableName\": \"sync_outbox\""))
        assertTrue(schema.contains("\"tableName\": \"sync_metadata\""))
        assertTrue(schema.contains("\"tableName\": \"sync_tombstones\""))
    }

    @Test
    fun dateOnlyAndDateTimeSessionsRoundTripThroughRoom() {
        insertTechnique()
        val dateOnly = MindfulnessFixtures.dateOnlySession()
        val dateTime = MindfulnessFixtures.dateTimeSession()

        db.meditationSessionDao().insert(dateOnly.toEntity())
        db.meditationSessionDao().insert(dateTime.toEntity())

        val dateOnlyEntity = requireNotNull(db.meditationSessionDao().getById(dateOnly.id.value))
        val dateTimeEntity = requireNotNull(db.meditationSessionDao().getById(dateTime.id.value))

        assertEquals(dateOnly, dateOnlyEntity.toDomain())
        assertEquals(dateTime, dateTimeEntity.toDomain())
        assertEquals(dateTime.toEntity(), dateTimeEntity.toDomain().toEntity())
        assertEquals(dateTime.id.value, dateTimeEntity.id)
        assertNull(dateOnlyEntity.startedAt)
        assertNull(dateOnlyEntity.endedAt)
        assertNull(dateOnlyEntity.techniqueId)
        assertEquals("America/La_Paz", dateTimeEntity.zoneId)
        assertEquals(900L, dateTimeEntity.actualDurationSeconds)
        assertEquals("DATE_TIME", dateTimeEntity.timePrecision)
        assertEquals("COMPLETED", dateTimeEntity.status)
        assertEquals("SYNTHETIC_FIXTURE", dateTimeEntity.source)
    }

    @Test
    fun uniqueConstraintsRejectDuplicateContractRows() {
        insertTechnique()
        val session = MindfulnessFixtures.dateTimeSession()
        val before = MindfulnessFixtures.beforeAssessment(session.id).toEntity()
        val duplicateCatalog = MindfulnessFixtures.techniqueCatalogItem().copy(
            id = bo.com.fdx.mindfulnesslocal.model.CatalogItemId("11111111-1111-4111-8111-111111111112"),
        )
        val tag = MindfulnessFixtures.tag()
        val link = SessionTagEntity(
            sessionId = session.id.value,
            tagId = tag.id.value,
            createdAt = "2024-01-01T12:00:00Z",
        )

        db.meditationSessionDao().insert(session.toEntity())
        db.sessionAssessmentDao().insert(before)
        db.tagDao().insert(tag.toEntity())
        db.sessionTagDao().link(link)

        assertConstraintFailure { db.sessionAssessmentDao().insert(before.copy(id = "55555555-5555-4555-8555-555555555556")) }
        assertConstraintFailure { db.catalogItemDao().insert(duplicateCatalog.toEntity()) }
        assertConstraintFailure { db.tagDao().insert(tag.copy(id = bo.com.fdx.mindfulnesslocal.model.TagId("99999999-9999-4999-8999-999999999998")).toEntity()) }
        assertConstraintFailure { db.sessionTagDao().link(link) }
    }

    @Test
    fun foreignKeysCascadeAndSetNullAreReal() {
        insertTechnique()
        val session = MindfulnessFixtures.dateTimeSession()
        val observation = MindfulnessFixtures.observations(session.id).first().copy(
            catalogItemId = MindfulnessFixtures.breathingTechniqueId,
            rawText = "Synthetic catalog-backed observation.",
        )
        val tag = MindfulnessFixtures.tag()

        db.meditationSessionDao().insert(session.toEntity())
        db.sessionAssessmentDao().insert(MindfulnessFixtures.beforeAssessment(session.id).toEntity())
        db.sessionObservationDao().insert(observation.toEntity())
        db.tagDao().insert(tag.toEntity())
        db.sessionTagDao().link(
            SessionTagEntity(
                sessionId = session.id.value,
                tagId = tag.id.value,
                createdAt = "2024-01-01T12:00:00Z",
            ),
        )

        db.openHelper.writableDatabase.execSQL(
            "DELETE FROM catalog_items WHERE id = ?",
            arrayOf(MindfulnessFixtures.breathingTechniqueId.value),
        )
        assertNull(db.meditationSessionDao().getById(session.id.value)?.techniqueId)
        assertNull(db.sessionObservationDao().listBySession(session.id.value).single().catalogItemId)

        assertEquals(1, db.meditationSessionDao().purgeById(session.id.value))
        assertTrue(db.sessionAssessmentDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionObservationDao().listBySession(session.id.value).isEmpty())
        assertTrue(db.sessionTagDao().listTagsForSession(session.id.value).isEmpty())
        assertNotNull(db.tagDao().findByNormalizedName(tag.normalizedName))
    }

    @Test
    fun assessmentForeignKeyRejectsMissingSession() {
        assertConstraintFailure {
            db.sessionAssessmentDao().insert(MindfulnessFixtures.beforeAssessment().toEntity())
        }
    }

    @Test
    fun logicalDeleteTrashRestoreOrderingAndRangeAreDeterministic() {
        insertTechnique()
        val older = MindfulnessFixtures.dateTimeSession().copy(
            id = MeditationSessionId("22222222-2222-4222-8222-222222222223"),
            localDate = LocalDate.parse("2024-01-16"),
            startedAt = Instant.parse("2024-01-16T11:30:00Z"),
            endedAt = Instant.parse("2024-01-16T11:45:00Z"),
        )
        val newest = MindfulnessFixtures.dateOnlySession()
        val middle = MindfulnessFixtures.dateTimeSession()

        db.meditationSessionDao().insert(older.toEntity())
        db.meditationSessionDao().insert(newest.toEntity())
        db.meditationSessionDao().insert(middle.toEntity())

        assertEquals(listOf(newest.id.value, older.id.value, middle.id.value), db.meditationSessionDao().listActive().map { it.id })
        assertEquals(listOf(older.id.value, middle.id.value), db.meditationSessionDao().listActiveByDateRange("2024-01-01", "2024-01-31").map { it.id })

        db.meditationSessionDao().markDeleted(
            id = newest.id.value,
            deletedAt = "2024-03-01T12:00:00Z",
            updatedAt = "2024-03-01T12:00:00Z",
            deletedStatus = "DELETED",
        )

        assertEquals(2, db.meditationSessionDao().countActive())
        assertEquals(1, db.meditationSessionDao().countTrash())
        assertEquals(newest.id.value, db.meditationSessionDao().listTrash().single().id)
        assertFalse(db.meditationSessionDao().listActive().any { it.id == newest.id.value })

        db.meditationSessionDao().restoreFromTrash(
            id = newest.id.value,
            restoredStatus = SessionStatus.INCOMPLETE.name,
            updatedAt = "2024-03-01T12:05:00Z",
        )

        assertEquals(3, db.meditationSessionDao().countActive())
        assertEquals(0, db.meditationSessionDao().countTrash())
        assertNull(db.meditationSessionDao().getById(newest.id.value)?.deletedAt)
    }

    @Test
    fun unknownPersistedEnumValueFailsControlledMapping() {
        val invalid = MindfulnessFixtures.dateOnlySession().toEntity().copy(
            id = "33333333-3333-4333-8333-333333333334",
            status = "UNKNOWN_STATUS",
        )

        db.meditationSessionDao().insert(invalid)
        val stored = requireNotNull(db.meditationSessionDao().getById(invalid.id))

        try {
            stored.toDomain()
            fail("Expected persisted enum mapping to fail")
        } catch (expected: PersistenceMappingException) {
            assertTrue(expected.message.orEmpty().contains("UNKNOWN_STATUS"))
        }
    }

    @Test
    fun databaseModuleDoesNotDependOnAppAndDomainHasNoRoomAnnotations() {
        assertFalse(runCatching { Class.forName("bo.com.fdx.mindfulnesslocal.MainActivity") }.isSuccess)

        val roomAnnotations = MeditationSession::class.java.annotations.filter {
            it.annotationClass.qualifiedName.orEmpty().startsWith("androidx.room")
        }

        assertTrue(roomAnnotations.isEmpty())
    }

    private fun insertTechnique() {
        db.catalogItemDao().insert(MindfulnessFixtures.techniqueCatalogItem().toEntity())
    }

    private fun intPragma(name: String): Int {
        db.openHelper.writableDatabase.query("PRAGMA $name").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }

    private fun assertConstraintFailure(block: () -> Unit) {
        try {
            block()
            fail("Expected SQLite constraint failure")
        } catch (expected: SQLiteConstraintException) {
            // Expected by this test.
        }
    }
}
