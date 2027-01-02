package bo.com.fdx.mindfulnesslocal.sync

import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

class SupabaseClientsTest {
    private lateinit var server: MockWebServer
    private lateinit var testConfig: SupabaseConfig

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        testConfig = SupabaseConfig(
            url = server.url("/").toString().trimEnd('/'),
            publishableKey = "sb_publishable_test_key_only",
            allowInsecureForTests = true,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun configRequiresHttpsInProductionAndBuildsWebSocketUrl() {
        assertFalse(SupabaseConfig("", "").isConfigured)
        assertFalse(SupabaseConfig("http://insecure.example.com", "key").isConfigured)
        val prod = SupabaseConfig("https://example.supabase.co/", "pub_123")
        assertTrue(prod.isConfigured)
        assertEquals(
            "wss://example.supabase.co/realtime/v1/websocket?apikey=pub_123&vsn=1.0.0",
            prod.realtimeWebSocketUrl(),
        )
    }

    @Test
    fun networkPolicyGatesWifiOnlyVsRealtimeAlways() {
        val offline = NetworkAvailability(hasInternet = false, isWifiOrUnmetered = false)
        val cellular = NetworkAvailability(hasInternet = true, isWifiOrUnmetered = false)
        val wifi = NetworkAvailability(hasInternet = true, isWifiOrUnmetered = true)

        assertFalse(offline.isSyncAllowed(SyncNetworkPolicy.REALTIME_ALWAYS))
        assertFalse(offline.isSyncAllowed(SyncNetworkPolicy.WIFI_ONLY))
        assertTrue(cellular.isSyncAllowed(SyncNetworkPolicy.REALTIME_ALWAYS))
        assertFalse(cellular.isSyncAllowed(SyncNetworkPolicy.WIFI_ONLY))
        assertTrue(wifi.isSyncAllowed(SyncNetworkPolicy.REALTIME_ALWAYS))
        assertTrue(wifi.isSyncAllowed(SyncNetworkPolicy.WIFI_ONLY))
    }

    @Test
    fun authClientSignsInRefreshesAndMapsFriendlyErrors() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"tok_1","refresh_token":"ref_1","expires_in":3600,"user":{"id":"u-1","email":"user@example.com"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"tok_2","refresh_token":"ref_2","expires_in":3600,"user":{"id":"u-1","email":"user@example.com"}}""",
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":"invalid_grant","error_description":"Invalid login credentials"}""",
            ),
        )

        val auth = SupabaseAuthClient(testConfig)
        val signedIn = auth.signInWithEmail("user@example.com", "secret123")
        assertEquals("u-1", signedIn.userId)
        assertEquals("tok_1", signedIn.accessToken)

        val refreshed = auth.refreshSession("ref_1")
        assertEquals("tok_2", refreshed.accessToken)
        assertEquals("ref_2", refreshed.refreshToken)

        val error = assertFailsWith<SupabaseApiException> {
            auth.signInWithEmail("user@example.com", "wrongpass")
        }
        assertTrue(error.safeMessage.contains("incorrectos", ignoreCase = true))
        assertFalse(error.safeMessage.contains("tok_"))
    }

    @Test
    fun postgrestClientUpsertsAndPullsDeltaPages() {
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"user_id":"u-1","id":"s-1","local_date":"2026-08-01","started_at":null,"ended_at":null,"time_precision":"DATE_ONLY","zone_id":"America/La_Paz","planned_duration_seconds":null,"actual_duration_seconds":300,"technique_id":null,"status":"COMPLETED","short_note":"Hola","gratitude_text":null,"source":"MANUAL","source_reference":null,"created_at":"2026-08-01T12:00:00+00:00","updated_at":"2026-08-01T12:00:00+00:00","deleted_at":null,"schema_version":"1.0.0","server_updated_at":"2026-08-01T12:00:01+00:00"}]""",
            ),
        )

        val postgrest = SupabasePostgrestClient(testConfig)
        postgrest.upsertMeditationSession(
            accessToken = "tok_1",
            dto = RemoteMeditationSessionDto(
                userId = "u-1",
                id = "s-1",
                localDate = "2026-08-01",
                timePrecision = "DATE_ONLY",
                zoneId = "America/La_Paz",
                actualDurationSeconds = 300L,
                status = "COMPLETED",
                shortNote = "Hola",
                source = "MANUAL",
                createdAt = "2026-08-01T12:00:00Z",
                updatedAt = "2026-08-01T12:00:00Z",
                schemaVersion = "1.0.0",
            ),
        )

        val pulled = postgrest.pullMeditationSessions("tok_1", sinceCursor = null)
        assertEquals(1, pulled.size)
        assertEquals("s-1", pulled.single().id)
        assertEquals("2026-08-01T12:00:00Z", normalizePgTimestamp(pulled.single().updatedAt))
    }

    @Test
    fun timestampNormalizerConvertsPostgresOffsetsToCanonicalUtcInstant() {
        assertEquals("2026-08-01T12:00:00Z", normalizePgTimestamp("2026-08-01T12:00:00+00:00"))
        assertEquals("2026-08-01T16:00:00Z", normalizePgTimestamp("2026-08-01T12:00:00-04:00"))
        assertEquals("2026-08-01T12:00:00.500Z", normalizePgTimestamp("2026-08-01T12:00:00.500Z"))
    }

    @Test
    fun pullMeditationSessionsPaginatesWithDeterministicTieBreakOrderAndBatchUpserts() {
        val sessionJson1 = """{"user_id":"u-1","id":"s-1","local_date":"2026-08-01","started_at":null,"ended_at":null,"time_precision":"DATE_ONLY","zone_id":"America/La_Paz","planned_duration_seconds":null,"actual_duration_seconds":300,"technique_id":null,"status":"COMPLETED","short_note":"1","gratitude_text":null,"source":"MANUAL","source_reference":null,"created_at":"2026-08-01T12:00:00+00:00","updated_at":"2026-08-01T12:00:00+00:00","deleted_at":null,"schema_version":"1.0.0","server_updated_at":"2026-08-01T12:00:01+00:00"}"""
        val sessionJson2 = """{"user_id":"u-1","id":"s-2","local_date":"2026-08-01","started_at":null,"ended_at":null,"time_precision":"DATE_ONLY","zone_id":"America/La_Paz","planned_duration_seconds":null,"actual_duration_seconds":300,"technique_id":null,"status":"COMPLETED","short_note":"2","gratitude_text":null,"source":"MANUAL","source_reference":null,"created_at":"2026-08-01T12:00:00+00:00","updated_at":"2026-08-01T12:00:00+00:00","deleted_at":null,"schema_version":"1.0.0","server_updated_at":"2026-08-01T12:00:01+00:00"}"""
        val sessionJson3 = """{"user_id":"u-1","id":"s-3","local_date":"2026-08-02","started_at":null,"ended_at":null,"time_precision":"DATE_ONLY","zone_id":"America/La_Paz","planned_duration_seconds":null,"actual_duration_seconds":420,"technique_id":null,"status":"COMPLETED","short_note":"3","gratitude_text":null,"source":"MANUAL","source_reference":null,"created_at":"2026-08-02T12:00:00+00:00","updated_at":"2026-08-02T12:00:00+00:00","deleted_at":null,"schema_version":"1.0.0","server_updated_at":"2026-08-02T12:00:01+00:00"}"""

        server.enqueue(MockResponse().setResponseCode(200).setBody("[$sessionJson1,$sessionJson2]"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("[$sessionJson3]"))
        server.enqueue(MockResponse().setResponseCode(201))

        val postgrest = SupabasePostgrestClient(testConfig, pageSize = 2)
        val pulled = postgrest.pullMeditationSessions("tok_1", sinceCursor = "2026-07-01T00:00:00Z")
        assertEquals(listOf("s-1", "s-2", "s-3"), pulled.map { it.id })

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertTrue(req1.path!!.contains("order=server_updated_at.asc,id.asc"))
        assertTrue(req1.path!!.contains("limit=2&offset=0"))
        assertTrue(req2.path!!.contains("limit=2&offset=2"))

        postgrest.upsertMeditationSessionsBatch(
            accessToken = "tok_1",
            dtos = listOf(
                RemoteMeditationSessionDto(
                    userId = "u-1",
                    id = "s-1",
                    localDate = "2026-08-01",
                    timePrecision = "DATE_ONLY",
                    zoneId = "America/La_Paz",
                    actualDurationSeconds = 300L,
                    status = "COMPLETED",
                    source = "MANUAL",
                    createdAt = "2026-08-01T12:00:00Z",
                    updatedAt = "2026-08-01T12:00:00Z",
                    schemaVersion = "1.0.0",
                ),
                RemoteMeditationSessionDto(
                    userId = "u-1",
                    id = "s-2",
                    localDate = "2026-08-01",
                    timePrecision = "DATE_ONLY",
                    zoneId = "America/La_Paz",
                    actualDurationSeconds = 300L,
                    status = "COMPLETED",
                    source = "MANUAL",
                    createdAt = "2026-08-01T12:00:00Z",
                    updatedAt = "2026-08-01T12:00:00Z",
                    schemaVersion = "1.0.0",
                ),
            ),
        )
        val batchReq = server.takeRequest()
        assertTrue(batchReq.path!!.contains("on_conflict=user_id,id"))
        assertTrue(batchReq.body.readUtf8().trimStart().startsWith("["))
    }

    @Test
    fun userPreferencesUpsertsPullsAndHandles404BackwardsCompatibility() {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"user_id":"u-1","weekly_goal_days":6,"show_gratitude_capsule":false,"updated_at":"2027-01-01T15:00:00+00:00"}]""",
            ),
        )

        val postgrest = SupabasePostgrestClient(testConfig)
        assertEquals(null, postgrest.pullUserPreferences("tok_1"))

        val upserted = postgrest.upsertUserPreferences(
            accessToken = "tok_1",
            dto = RemoteUserPreferencesDto(
                userId = "u-1",
                weeklyGoalDays = 6,
                showGratitudeCapsule = false,
                updatedAt = "2027-01-01T15:00:00Z",
            ),
        )
        assertTrue(upserted)

        val pulled = postgrest.pullUserPreferences("tok_1")
        assertEquals(6, pulled?.weeklyGoalDays)
        assertEquals(false, pulled?.showGratitudeCapsule)
    }
}
