package bo.com.fdx.mindfulnesslocal.sync

import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SupabasePostgrestClient(
    private val config: SupabaseConfig,
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    fun upsertCatalogItem(accessToken: String, dto: RemoteCatalogItemDto) {
        upsertJson(
            accessToken = accessToken,
            table = "catalog_items",
            onConflict = "user_id,id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertTag(accessToken: String, dto: RemoteTagDto) {
        upsertJson(
            accessToken = accessToken,
            table = "tags",
            onConflict = "user_id,id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertMeditationSession(accessToken: String, dto: RemoteMeditationSessionDto) {
        upsertJson(
            accessToken = accessToken,
            table = "meditation_sessions",
            onConflict = "user_id,id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertSessionAssessment(accessToken: String, dto: RemoteSessionAssessmentDto) {
        upsertJson(
            accessToken = accessToken,
            table = "session_assessments",
            onConflict = "user_id,id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertSessionObservation(accessToken: String, dto: RemoteSessionObservationDto) {
        upsertJson(
            accessToken = accessToken,
            table = "session_observations",
            onConflict = "user_id,id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertSessionTag(accessToken: String, dto: RemoteSessionTagDto) {
        upsertJson(
            accessToken = accessToken,
            table = "session_tags",
            onConflict = "user_id,session_id,tag_id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun upsertTombstone(accessToken: String, dto: RemoteSyncTombstoneDto) {
        upsertJson(
            accessToken = accessToken,
            table = "sync_tombstones",
            onConflict = "user_id,entity_table,record_id",
            json = SyncJson.encodeToString(dto),
        )
    }

    fun deleteRemoteRecord(accessToken: String, table: String, queryFilter: String) {
        val url = "${config.normalizedUrl}/rest/v1/$table?$queryFilter"
        val request = Request.Builder()
            .url(url)
            .header("apikey", config.publishableKey.trim())
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        execute(request)
    }

    fun findCatalogItemByCanonicalKey(
        accessToken: String,
        category: String,
        canonicalKey: String,
    ): RemoteCatalogItemDto? {
        val encodedCat = urlEncode(category)
        val encodedKey = urlEncode(canonicalKey)
        val url = "${config.normalizedUrl}/rest/v1/catalog_items?select=*&category=eq.$encodedCat&canonical_key=eq.$encodedKey&limit=1"
        val body = executeGet(accessToken, url)
        return SyncJson.decodeFromString<List<RemoteCatalogItemDto>>(body).firstOrNull()
    }

    fun findTagByNormalizedName(
        accessToken: String,
        normalizedName: String,
    ): RemoteTagDto? {
        val encodedName = urlEncode(normalizedName)
        val url = "${config.normalizedUrl}/rest/v1/tags?select=*&normalized_name=eq.$encodedName&limit=1"
        val body = executeGet(accessToken, url)
        return SyncJson.decodeFromString<List<RemoteTagDto>>(body).firstOrNull()
    }

    fun findAssessmentBySessionAndMoment(
        accessToken: String,
        sessionId: String,
        moment: String,
    ): RemoteSessionAssessmentDto? {
        val url = "${config.normalizedUrl}/rest/v1/session_assessments?select=*&session_id=eq.${urlEncode(sessionId)}&moment=eq.${urlEncode(moment)}&limit=1"
        val body = executeGet(accessToken, url)
        return SyncJson.decodeFromString<List<RemoteSessionAssessmentDto>>(body).firstOrNull()
    }

    fun pullCatalogItems(accessToken: String, sinceCursor: String?): List<RemoteCatalogItemDto> =
        pullPaged(accessToken, "catalog_items", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullTags(accessToken: String, sinceCursor: String?): List<RemoteTagDto> =
        pullPaged(accessToken, "tags", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullMeditationSessions(accessToken: String, sinceCursor: String?): List<RemoteMeditationSessionDto> =
        pullPaged(accessToken, "meditation_sessions", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullSessionAssessments(accessToken: String, sinceCursor: String?): List<RemoteSessionAssessmentDto> =
        pullPaged(accessToken, "session_assessments", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullSessionObservations(accessToken: String, sinceCursor: String?): List<RemoteSessionObservationDto> =
        pullPaged(accessToken, "session_observations", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullSessionTags(accessToken: String, sinceCursor: String?): List<RemoteSessionTagDto> =
        pullPaged(accessToken, "session_tags", sinceCursor) { SyncJson.decodeFromString(it) }

    fun pullTombstones(accessToken: String, sinceCursor: String?): List<RemoteSyncTombstoneDto> =
        pullPaged(accessToken, "sync_tombstones", sinceCursor) { SyncJson.decodeFromString(it) }

    private inline fun <T> pullPaged(
        accessToken: String,
        table: String,
        sinceCursor: String?,
        decodeList: (String) -> List<T>,
    ): List<T> {
        val results = mutableListOf<T>()
        var offset = 0
        while (true) {
            val cursorPart = sinceCursor?.takeIf { it.isNotBlank() }?.let {
                "&server_updated_at=gt.${urlEncode(it)}"
            }.orEmpty()
            val url = "${config.normalizedUrl}/rest/v1/$table?select=*$cursorPart&order=server_updated_at.asc&limit=$PAGE_SIZE&offset=$offset"
            val body = executeGet(accessToken, url)
            val page = decodeList(body)
            results += page
            if (page.size < PAGE_SIZE) break
            offset += page.size
        }
        return results
    }

    private fun upsertJson(
        accessToken: String,
        table: String,
        onConflict: String,
        json: String,
    ) {
        val url = "${config.normalizedUrl}/rest/v1/$table?on_conflict=$onConflict"
        val request = Request.Builder()
            .url(url)
            .header("apikey", config.publishableKey.trim())
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(json.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        execute(request)
    }

    private fun executeGet(accessToken: String, url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("apikey", config.publishableKey.trim())
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return execute(request)
    }

    private fun execute(request: Request): String {
        if (!config.isConfigured) {
            throw SupabaseApiException(0, "Falta configurar las credenciales públicas de Supabase.")
        }
        val response = try {
            httpClient.newCall(request).execute()
        } catch (io: IOException) {
            throw SupabaseApiException(0, "Sin conexión con el servidor de sincronización.", cause = io)
        }
        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw SupabaseApiException(
                    statusCode = res.code,
                    safeMessage = "Error de sincronización (HTTP ${res.code}).",
                )
            }
            return raw
        }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private companion object {
        const val PAGE_SIZE = 500
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
