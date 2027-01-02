package bo.com.fdx.mindfulnesslocal.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncOutboxEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomSyncMergeEngineInstrumentedTest {
    private lateinit var db: AnclaDatabase
    private lateinit var engine: RoomSyncMergeEngine

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AnclaDatabase::class.java,
        ).allowMainThreadQueries().build()
        val client = SupabasePostgrestClient(SupabaseConfig("https://example.supabase.co", "pub_key"))
        engine = RoomSyncMergeEngine(db, client)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun firstUserLinkEnqueuesAllExistingLocalRowsWithoutDataLoss() {
        db.catalogItemDao().insert(
            CatalogItemEntity(
                id = "cat-local-1",
                category = "TECHNIQUE",
                canonicalKey = "system.technique.breath_awareness",
                displayName = "Atención a la respiración",
                description = null,
                isSystem = true,
                isActive = true,
                sortOrder = 10,
                createdAt = "2026-08-01T00:00:00Z",
                updatedAt = "2026-08-01T00:00:00Z",
            ),
        )
        db.meditationSessionDao().insert(
            MeditationSessionEntity(
                id = "sess-local-1",
                localDate = "2026-08-01",
                startedAt = null,
                endedAt = null,
                timePrecision = "DATE_ONLY",
                zoneId = "America/La_Paz",
                plannedDurationSeconds = null,
                actualDurationSeconds = 300,
                techniqueId = "cat-local-1",
                status = "COMPLETED",
                shortNote = "Local session preserved",
                gratitudeText = null,
                source = "MANUAL",
                sourceReference = null,
                createdAt = "2026-08-01T12:00:00Z",
                updatedAt = "2026-08-01T12:00:00Z",
                deletedAt = null,
                schemaVersion = "1.0.0",
            ),
        )

        engine.ensureInitialUserLink("user-123")

        val outbox = db.syncDao().listOutbox()
        assertEquals(2, outbox.size)
        assertTrue(outbox.any { it.entityTable == "catalog_items" && it.entityId == "cat-local-1" })
        assertTrue(outbox.any { it.entityTable == "meditation_sessions" && it.entityId == "sess-local-1" })
        assertEquals(1, db.meditationSessionDao().countActive())
    }

    @Test
    fun realtimeCatalogCanonicalConflictRebindsChildrenWithoutCascadeDelete() {
        db.catalogItemDao().insert(
            CatalogItemEntity(
                id = "local-obs-id",
                category = "BODY_SENSATION",
                canonicalKey = "system.observation.body_sensation.calm",
                displayName = "Calma",
                description = null,
                isSystem = true,
                isActive = true,
                sortOrder = 1020,
                createdAt = "2026-08-01T00:00:00Z",
                updatedAt = "2026-08-01T00:00:00Z",
            ),
        )
        db.meditationSessionDao().insert(
            MeditationSessionEntity(
                id = "sess-1",
                localDate = "2026-08-01",
                startedAt = null,
                endedAt = null,
                timePrecision = "DATE_ONLY",
                zoneId = "America/La_Paz",
                plannedDurationSeconds = null,
                actualDurationSeconds = 300,
                techniqueId = null,
                status = "COMPLETED",
                shortNote = null,
                gratitudeText = null,
                source = "MANUAL",
                sourceReference = null,
                createdAt = "2026-08-01T12:00:00Z",
                updatedAt = "2026-08-01T12:00:00Z",
                deletedAt = null,
                schemaVersion = "1.0.0",
            ),
        )
        db.sessionObservationDao().insert(
            SessionObservationEntity(
                id = "obs-1",
                sessionId = "sess-1",
                category = "BODY_SENSATION",
                catalogItemId = "local-obs-id",
                rawText = null,
                isPrimary = false,
                intensity = null,
                source = "CATALOG",
                createdAt = "2026-08-01T12:00:00Z",
            ),
        )

        engine.applyRealtimeEvent(
            RealtimeDatabaseEvent(
                table = "catalog_items",
                eventType = "INSERT",
                record = buildJsonObject {
                    put("user_id", "user-1")
                    put("id", "remote-canonical-obs-id")
                    put("category", "BODY_SENSATION")
                    put("canonical_key", "system.observation.body_sensation.calm")
                    put("display_name", "Calma")
                    put("is_system", true)
                    put("is_active", true)
                    put("sort_order", 1020)
                    put("created_at", "2026-08-01T00:00:00+00:00")
                    put("updated_at", "2026-08-01T01:00:00+00:00")
                },
                oldRecord = null,
            ),
        )

        assertNull(db.catalogItemDao().getById("local-obs-id"))
        assertNotNull(db.catalogItemDao().getById("remote-canonical-obs-id"))
        val obs = db.sessionObservationDao().getById("obs-1")
        assertNotNull(obs)
        assertEquals("remote-canonical-obs-id", obs!!.catalogItemId)
    }

    @Test
    fun realtimeSessionInsertAndTombstoneDeletePropagateCleanly() {
        engine.applyRealtimeEvent(
            RealtimeDatabaseEvent(
                table = "meditation_sessions",
                eventType = "INSERT",
                record = buildJsonObject {
                    put("user_id", "user-1")
                    put("id", "remote-sess-1")
                    put("local_date", "2026-08-02")
                    put("time_precision", "DATE_ONLY")
                    put("zone_id", "America/La_Paz")
                    put("actual_duration_seconds", 420L)
                    put("status", "COMPLETED")
                    put("short_note", "Synced from phone A")
                    put("source", "MANUAL")
                    put("created_at", "2026-08-02T09:00:00+00:00")
                    put("updated_at", "2026-08-02T09:00:00+00:00")
                    put("schema_version", "1.0.0")
                },
                oldRecord = null,
            ),
        )
        assertEquals("Synced from phone A", db.meditationSessionDao().getById("remote-sess-1")?.shortNote)

        engine.applyRealtimeEvent(
            RealtimeDatabaseEvent(
                table = "sync_tombstones",
                eventType = "INSERT",
                record = buildJsonObject {
                    put("user_id", "user-1")
                    put("id", "tomb-1")
                    put("entity_table", "meditation_sessions")
                    put("record_id", "remote-sess-1")
                    put("deleted_at", "2026-08-02T10:00:00+00:00")
                },
                oldRecord = null,
            ),
        )
        assertNull(db.meditationSessionDao().getById("remote-sess-1"))
    }

    @Test
    fun pushPendingMutationsChunksLargeSessionBatchesAndFallsBackOnConflict() {
        val capturedBodies = mutableListOf<String>()
        val capturedUrls = mutableListOf<String>()
        var failNextBatchWith409 = false

        val okHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                val bodyStr = buf.readUtf8()
                capturedUrls += req.url.toString()
                capturedBodies += bodyStr

                val code = if (failNextBatchWith409 && bodyStr.trimStart().startsWith("[")) {
                    failNextBatchWith409 = false
                    409
                } else {
                    201
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body("".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = SupabasePostgrestClient(
            config = SupabaseConfig(
                url = "https://example.supabase.co",
                publishableKey = "sb_publishable_test_only",
            ),
            httpClient = okHttp,
        )
        val batchedEngine = RoomSyncMergeEngine(
            database = db,
            postgrest = client,
            pushBatchSize = 2,
        )

        for (i in 1..5) {
            val id = "batch-sess-$i"
            db.meditationSessionDao().insert(
                MeditationSessionEntity(
                    id = id,
                    localDate = "2026-08-03",
                    startedAt = null,
                    endedAt = null,
                    timePrecision = "DATE_ONLY",
                    zoneId = "America/La_Paz",
                    plannedDurationSeconds = null,
                    actualDurationSeconds = 300L,
                    techniqueId = null,
                    status = "COMPLETED",
                    shortNote = "Batch $i",
                    gratitudeText = null,
                    source = "MANUAL",
                    sourceReference = null,
                    createdAt = "2026-08-03T10:00:0${i}Z",
                    updatedAt = "2026-08-03T10:00:0${i}Z",
                    deletedAt = null,
                    schemaVersion = "1.0.0",
                ),
            )
            db.syncDao().upsertOutbox(
                SyncOutboxEntity(
                    id = "outbox-$i",
                    entityTable = "meditation_sessions",
                    entityId = id,
                    operation = "UPSERT",
                    updatedAt = "2026-08-03T10:00:0${i}Z",
                    createdAt = "2026-08-03T10:00:0${i}Z",
                    attempts = 0,
                    lastError = null,
                ),
            )
        }

        batchedEngine.pushPendingMutations("user-batch", "tok-batch")

        assertEquals(3, capturedBodies.size)
        assertTrue(capturedBodies[0].trimStart().startsWith("["))
        assertTrue(capturedBodies[1].trimStart().startsWith("["))
        assertEquals(0, db.syncDao().countOutbox())

        // Verify 409 conflict on a batch falls back safely to item-by-item upserts
        capturedBodies.clear()
        for (i in 6..7) {
            val id = "batch-sess-$i"
            db.meditationSessionDao().insert(
                MeditationSessionEntity(
                    id = id,
                    localDate = "2026-08-04",
                    startedAt = null,
                    endedAt = null,
                    timePrecision = "DATE_ONLY",
                    zoneId = "America/La_Paz",
                    plannedDurationSeconds = null,
                    actualDurationSeconds = 300L,
                    techniqueId = null,
                    status = "COMPLETED",
                    shortNote = "Fallback $i",
                    gratitudeText = null,
                    source = "MANUAL",
                    sourceReference = null,
                    createdAt = "2026-08-04T10:00:0${i}Z",
                    updatedAt = "2026-08-04T10:00:0${i}Z",
                    deletedAt = null,
                    schemaVersion = "1.0.0",
                ),
            )
            db.syncDao().upsertOutbox(
                SyncOutboxEntity(
                    id = "outbox-$i",
                    entityTable = "meditation_sessions",
                    entityId = id,
                    operation = "UPSERT",
                    updatedAt = "2026-08-04T10:00:0${i}Z",
                    createdAt = "2026-08-04T10:00:0${i}Z",
                    attempts = 0,
                    lastError = null,
                ),
            )
        }

        failNextBatchWith409 = true
        batchedEngine.pushPendingMutations("user-batch", "tok-batch")

        assertEquals(3, capturedBodies.size) // 1 batch 409 + 2 individual fallbacks
        assertEquals(0, db.syncDao().countOutbox())
    }
}
