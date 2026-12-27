package bo.com.fdx.mindfulnesslocal.sync

import java.io.IOException
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

sealed interface AuthClientResult {
    data class Authenticated(val session: StoredAuthSession) : AuthClientResult
    data class EmailConfirmationPending(val email: String) : AuthClientResult
}

class SupabaseApiException(
    val statusCode: Int,
    val safeMessage: String,
    val isUnauthorized: Boolean = statusCode == 401,
    val isConflict: Boolean = statusCode == 409,
    cause: Throwable? = null,
) : RuntimeException(safeMessage, cause)

class SupabaseAuthClient(
    private val config: SupabaseConfig,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
) {
    fun signInWithEmail(email: String, password: String): StoredAuthSession {
        requireConfigured()
        val cleanEmail = email.trim()
        val body = SyncJson.encodeToString(AuthCredentialsRequest(cleanEmail, password))
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = baseRequest("${config.normalizedUrl}/auth/v1/token?grant_type=password")
            .post(body)
            .build()
        return executeAuthRequest(request, cleanEmail).let { result ->
            when (result) {
                is AuthClientResult.Authenticated -> result.session
                is AuthClientResult.EmailConfirmationPending ->
                    throw SupabaseApiException(400, "Confirma tu correo antes de iniciar sesión.")
            }
        }
    }

    fun signUpWithEmail(email: String, password: String): AuthClientResult {
        requireConfigured()
        val cleanEmail = email.trim()
        val body = SyncJson.encodeToString(AuthCredentialsRequest(cleanEmail, password))
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = baseRequest("${config.normalizedUrl}/auth/v1/signup")
            .post(body)
            .build()
        return executeAuthRequest(request, cleanEmail)
    }

    fun refreshSession(refreshToken: String): StoredAuthSession {
        requireConfigured()
        val body = SyncJson.encodeToString(AuthRefreshRequest(refreshToken))
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = baseRequest("${config.normalizedUrl}/auth/v1/token?grant_type=refresh_token")
            .post(body)
            .build()
        return executeAuthRequest(request, fallbackEmail = "").let { result ->
            when (result) {
                is AuthClientResult.Authenticated -> result.session
                is AuthClientResult.EmailConfirmationPending ->
                    throw SupabaseApiException(401, "La sesión expiró. Vuelve a iniciar sesión.")
            }
        }
    }

    fun signOutBestEffort(accessToken: String) {
        if (!config.isConfigured || accessToken.isBlank()) return
        val request = baseRequest("${config.normalizedUrl}/auth/v1/logout")
            .header("Authorization", "Bearer $accessToken")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        runCatching { httpClient.newCall(request).execute().close() }
    }

    private fun executeAuthRequest(request: Request, fallbackEmail: String): AuthClientResult {
        val response = try {
            httpClient.newCall(request).execute()
        } catch (io: IOException) {
            throw SupabaseApiException(0, "No se pudo conectar con la nube. Verifica tu conexión.", cause = io)
        }

        response.use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val parsed = runCatching { SyncJson.decodeFromString<SupabaseAuthErrorDto>(raw) }.getOrNull()
                val detail = listOfNotNull(parsed?.errorDescription, parsed?.msg, parsed?.message, parsed?.error)
                    .firstOrNull { it.isNotBlank() }
                    .orEmpty()
                throw SupabaseApiException(res.code, mapFriendlyAuthError(res.code, detail))
            }
            val dto = runCatching { SyncJson.decodeFromString<SupabaseAuthResponseDto>(raw) }
                .getOrElse { throw SupabaseApiException(res.code, "Respuesta de autenticación inválida.", cause = it) }

            val accessToken = dto.accessToken
            val refreshToken = dto.refreshToken
            val user = dto.user
            if (accessToken.isNullOrBlank() || refreshToken.isNullOrBlank() || user == null) {
                return AuthClientResult.EmailConfirmationPending(fallbackEmail)
            }
            val expiresInMs = (dto.expiresIn ?: 3600L).coerceAtLeast(60L) * 1000L
            return AuthClientResult.Authenticated(
                StoredAuthSession(
                    userId = user.id,
                    email = user.email?.takeIf { it.isNotBlank() } ?: fallbackEmail,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochMs = nowEpochMs() + expiresInMs,
                ),
            )
        }
    }

    private fun baseRequest(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("apikey", config.publishableKey.trim())
            .header("Content-Type", "application/json")

    private fun requireConfigured() {
        if (!config.isConfigured) {
            throw SupabaseApiException(0, "Falta configurar SUPABASE_URL y SUPABASE_PUBLISHABLE_KEY.")
        }
    }

    private fun mapFriendlyAuthError(code: Int, detail: String): String {
        val lower = detail.lowercase()
        return when {
            "invalid login credentials" in lower || "invalid_grant" in lower ->
                "Correo o contraseña incorrectos."
            "email not confirmed" in lower ->
                "Confirma tu correo electrónico antes de iniciar sesión."
            "already registered" in lower || "user_already_exists" in lower ->
                "Ese correo ya está registrado. Inicia sesión con tu contraseña."
            "password" in lower && "6" in lower ->
                "La contraseña debe tener al menos 6 caracteres."
            "rate limit" in lower || code == 429 ->
                "Demasiados intentos. Espera un momento antes de reintentar."
            code == 401 -> "Tu sesión expiró. Vuelve a iniciar sesión."
            else -> "No se pudo completar la autenticación (código $code)."
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
