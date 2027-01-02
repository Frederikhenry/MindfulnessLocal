package bo.com.fdx.mindfulnesslocal.sync

import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val SyncJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
    isLenient = true
}

internal fun normalizePgTimestamp(raw: String): String =
    runCatching { OffsetDateTime.parse(raw).toInstant().toString() }
        .recoverCatching { Instant.parse(raw).toString() }
        .getOrDefault(raw)

internal fun normalizePgTimestampOrNull(raw: String?): String? =
    raw?.takeIf { it.isNotBlank() }?.let(::normalizePgTimestamp)

@Serializable
data class AuthCredentialsRequest(
    val email: String,
    val password: String,
)

@Serializable
data class AuthRefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class SupabaseAuthUserDto(
    val id: String,
    val email: String? = null,
)

@Serializable
data class SupabaseAuthResponseDto(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    val user: SupabaseAuthUserDto? = null,
)

@Serializable
data class SupabaseAuthErrorDto(
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val msg: String? = null,
    val message: String? = null,
)

@Serializable
data class StoredAuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
)

@Serializable
data class RemoteCatalogItemDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    val category: String,
    @SerialName("canonical_key") val canonicalKey: String,
    @SerialName("display_name") val displayName: String,
    val description: String? = null,
    @SerialName("is_system") val isSystem: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteTagDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    @SerialName("normalized_name") val normalizedName: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteMeditationSessionDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    @SerialName("local_date") val localDate: String,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("time_precision") val timePrecision: String,
    @SerialName("zone_id") val zoneId: String,
    @SerialName("planned_duration_seconds") val plannedDurationSeconds: Long? = null,
    @SerialName("actual_duration_seconds") val actualDurationSeconds: Long? = null,
    @SerialName("technique_id") val techniqueId: String? = null,
    val status: String,
    @SerialName("short_note") val shortNote: String? = null,
    @SerialName("gratitude_text") val gratitudeText: String? = null,
    val source: String,
    @SerialName("source_reference") val sourceReference: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteSessionAssessmentDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    @SerialName("session_id") val sessionId: String,
    val moment: String,
    @SerialName("mood_score") val moodScore: Int? = null,
    @SerialName("stress_score") val stressScore: Int? = null,
    @SerialName("anxiety_score") val anxietyScore: Int? = null,
    @SerialName("energy_score") val energyScore: Int? = null,
    @SerialName("mental_noise_score") val mentalNoiseScore: Int? = null,
    @SerialName("focus_score") val focusScore: Int? = null,
    @SerialName("scale_version") val scaleVersion: Int,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteSessionObservationDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    @SerialName("session_id") val sessionId: String,
    val category: String,
    @SerialName("catalog_item_id") val catalogItemId: String? = null,
    @SerialName("raw_text") val rawText: String? = null,
    @SerialName("is_primary") val isPrimary: Boolean = false,
    val intensity: Int? = null,
    val source: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteSessionTagDto(
    @SerialName("user_id") val userId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("tag_id") val tagId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteSyncTombstoneDto(
    @SerialName("user_id") val userId: String,
    val id: String,
    @SerialName("entity_table") val entityTable: String,
    @SerialName("record_id") val recordId: String,
    @SerialName("deleted_at") val deletedAt: String,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
)

@Serializable
data class RemoteUserPreferencesDto(
    @SerialName("user_id") val userId: String,
    @SerialName("weekly_goal_days") val weeklyGoalDays: Int,
    @SerialName("show_gratitude_capsule") val showGratitudeCapsule: Boolean = true,
    @SerialName("updated_at") val updatedAt: String,
)
