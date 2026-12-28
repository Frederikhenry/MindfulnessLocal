package bo.com.fdx.mindfulnesslocal.feature.feedback

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class FeedbackKind(
    val label: String,
    val helper: String,
) {
    MISSING("Falta", "Algo que debería existir o falta en esta pantalla"),
    EXCESS("Sobra", "Algo repetido, ruidoso o innecesario aquí"),
    IMPROVEMENT("Mejora", "Ajuste visual, orden o idea de evolución"),
    FRICTION("Fricción", "Algo incómodo, confuso o error de UI"),
}

enum class FeedbackStatus(val label: String) {
    OPEN("Pendiente"),
    REVIEWED("En revisión"),
    RESOLVED("Resuelta"),
}

@Immutable
@Serializable
data class FeedbackCaptureContext(
    val screenKey: String,
    val screenTitle: String,
    val triggerMethod: String,
    val routeDetail: String,
    val focusArea: String = "General",
    val suggestedTargetModules: List<String> = emptyList(),
    val appVersion: String = "0.1.0",
    val schemaVersion: Int = 3,
    val syncConnectionLabel: String = "Local",
    val activeSessionsCount: Int = 0,
)

@Immutable
@Serializable
data class InAppFeedbackEntry(
    val id: String,
    val kind: FeedbackKind,
    val status: FeedbackStatus = FeedbackStatus.OPEN,
    val bodyText: String,
    val createdAtIso: String,
    val localDateTimeLabel: String,
    val zoneId: String,
    val captureContext: FeedbackCaptureContext,
    val escalationNote: String? = null,
    val updatedAtIso: String = createdAtIso,
)

@Serializable
data class InAppFeedbackDocument(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val entries: List<InAppFeedbackEntry> = emptyList(),
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

object InAppFeedbackCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(entries: List<InAppFeedbackEntry>): String =
        json.encodeToString(
            InAppFeedbackDocument(
                formatVersion = InAppFeedbackDocument.CURRENT_FORMAT_VERSION,
                entries = entries,
            ),
        )

    fun decodeOrNull(raw: String): List<InAppFeedbackEntry>? {
        if (raw.isBlank()) return emptyList()
        val decoded = runCatching { json.decodeFromString<InAppFeedbackDocument>(raw) }.getOrNull()
            ?: return null
        if (decoded.formatVersion != InAppFeedbackDocument.CURRENT_FORMAT_VERSION) return null
        return decoded.entries
            .filter { it.id.isNotBlank() && it.bodyText.isNotBlank() }
    }
}

object InAppFeedbackMarkdownFormatter {
    fun formatBacklogMarkdown(entries: List<InAppFeedbackEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("# Ancla In-App Feedback Backlog (Multi-ADE Discovery)")
        sb.appendLine()
        sb.appendLine("- Total notas: ${entries.size}")
        sb.appendLine("- Pendientes: ${entries.count { it.status == FeedbackStatus.OPEN }}")
        sb.appendLine("- En revisión: ${entries.count { it.status == FeedbackStatus.REVIEWED }}")
        sb.appendLine("- Resueltas: ${entries.count { it.status == FeedbackStatus.RESOLVED }}")
        sb.appendLine()

        if (entries.isEmpty()) {
            sb.appendLine("_No hay notas de feedback guardadas todavía._")
            return sb.toString()
        }

        entries.forEachIndexed { idx, entry ->
            val ctx = entry.captureContext
            sb.appendLine("## ${idx + 1}. [${entry.kind.label.uppercase()}] [${entry.status.label}] — ${ctx.screenTitle} (${ctx.screenKey})")
            sb.appendLine("- **ID:** `${entry.id}`")
            sb.appendLine("- **Cuándo:** `${entry.localDateTimeLabel}` (`${entry.createdAtIso}`, `${entry.zoneId}`)")
            sb.appendLine("- **Dónde se tomó:** `${ctx.screenTitle}` (`${ctx.routeDetail}`) · Sub-área: `${ctx.focusArea}`")
            sb.appendLine("- **Cómo se tomó:** `${ctx.triggerMethod}`")
            sb.appendLine("- **Módulos / archivos sugeridos para escalar:** ${ctx.suggestedTargetModules.joinToString(" | ").ifBlank { ":app" }}")
            sb.appendLine("- **Contexto app:** v${ctx.appVersion} · Room v${ctx.schemaVersion} · Sync: ${ctx.syncConnectionLabel} · Sesiones activas: ${ctx.activeSessionsCount}")
            if (!entry.escalationNote.isNullOrBlank()) {
                sb.appendLine("- **Nota de escalado / ADE:** ${entry.escalationNote.trim()}")
            }
            sb.appendLine()
            sb.appendLine("> ${entry.bodyText.trim().replace("\n", "\n> ")}")
            sb.appendLine()
        }
        return sb.toString()
    }
}
