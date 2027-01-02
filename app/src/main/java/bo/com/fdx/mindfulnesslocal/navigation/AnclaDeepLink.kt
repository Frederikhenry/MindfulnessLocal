package bo.com.fdx.mindfulnesslocal.navigation

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

enum class AnclaRootTab {
    HOME,
    HISTORY,
    INSIGHTS,
    SETTINGS,
}

sealed interface AnclaExternalRoute {
    data class RegisterSessionPrefill(
        val durationMinutes: Int?,
        val techniqueQuery: String?,
        val shortNote: String?,
        val gratitudeText: String?,
        val sourceLabel: String?,
    ) : AnclaExternalRoute

    data class OpenTab(val tab: AnclaRootTab) : AnclaExternalRoute
}

data class PendingExternalRoute(
    val requestId: Long,
    val route: AnclaExternalRoute,
)

/**
 * Pure Kotlin parser for the `ancla://` inter-app integration URI contract.
 * Supports external voice timers, shortcuts, Tasker/MacroDroid automations, and MCP helpers
 * without exposing `ancla.db` directly to other apps.
 */
object AnclaDeepLinkParser {
    private const val SCHEME_ANCLA = "ancla"
    private const val MIN_MINUTES = 1
    private const val MAX_MINUTES = 1440
    private const val MAX_TECHNIQUE_CHARS = 80
    private const val MAX_NOTE_CHARS = 500
    private const val MAX_GRATITUDE_CHARS = 1000
    private const val MAX_SOURCE_CHARS = 64

    fun parse(rawUri: String?): AnclaExternalRoute? {
        val trimmed = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!SCHEME_ANCLA.equals(uri.scheme, ignoreCase = true)) return null

        val host = uri.host?.lowercase()?.trim().orEmpty()
        val path = uri.path?.lowercase()?.trim('/').orEmpty()
        val routeKey = when {
            host == "register" || (host == "session" && path == "new") -> "register"
            host == "open" -> "open"
            host in setOf("home", "history", "insights", "settings") -> host
            else -> return null
        }

        val params = parseQueryParams(uri.rawQuery)
        if (routeKey == "open" || routeKey in setOf("home", "history", "insights", "settings")) {
            val tabRaw = if (routeKey == "open") params["tab"] ?: "home" else routeKey
            val tab = when (tabRaw.trim().lowercase()) {
                "home", "inicio" -> AnclaRootTab.HOME
                "history", "historial" -> AnclaRootTab.HISTORY
                "insights", "analisis", "análisis" -> AnclaRootTab.INSIGHTS
                "settings", "ajustes" -> AnclaRootTab.SETTINGS
                else -> return null
            }
            return AnclaExternalRoute.OpenTab(tab)
        }

        val durationMinutes = resolveDurationMinutes(params)
        val technique = sanitizeText(params["technique"] ?: params["tech"], MAX_TECHNIQUE_CHARS)
        val shortNote = sanitizeText(params["note"] ?: params["short_note"], MAX_NOTE_CHARS)
        val gratitude = sanitizeText(params["gratitude"] ?: params["gratitude_text"], MAX_GRATITUDE_CHARS)
        val source = sanitizeText(params["source"] ?: params["app"], MAX_SOURCE_CHARS)

        return AnclaExternalRoute.RegisterSessionPrefill(
            durationMinutes = durationMinutes,
            techniqueQuery = technique,
            shortNote = shortNote,
            gratitudeText = gratitude,
            sourceLabel = source,
        )
    }

    private fun resolveDurationMinutes(params: Map<String, String>): Int? {
        val rawMinutes = (params["minutes"] ?: params["min"])?.trim()
        if (!rawMinutes.isNullOrEmpty()) {
            val parsed = rawMinutes.toIntOrNull()
            if (parsed != null && parsed > 0) {
                return parsed.coerceIn(MIN_MINUTES, MAX_MINUTES)
            }
        }
        val rawSeconds = (params["durationSeconds"] ?: params["seconds"] ?: params["duration_seconds"])?.trim()
        if (!rawSeconds.isNullOrEmpty()) {
            val parsedSeconds = rawSeconds.toLongOrNull()
            if (parsedSeconds != null && parsedSeconds > 0L) {
                val roundedMinutes = ((parsedSeconds + 59L) / 60L).toInt()
                return roundedMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
            }
        }
        return null
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val sep = pair.indexOf('=')
            val key = decodeComponent(if (sep >= 0) pair.substring(0, sep) else pair).trim()
            if (key.isEmpty()) continue
            val value = if (sep >= 0) decodeComponent(pair.substring(sep + 1)) else ""
            result[key] = value
        }
        return result
    }

    private fun decodeComponent(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)

    private fun sanitizeText(raw: String?, maxLen: Int): String? {
        if (raw == null) return null
        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                if (ch == '\n' || ch == '\r' || ch == '\t' || !ch.isISOControl()) {
                    append(ch)
                }
            }
        }.trim()
        return cleaned.takeIf { it.isNotEmpty() }?.take(maxLen)
    }
}
