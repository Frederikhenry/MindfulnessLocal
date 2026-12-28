package bo.com.fdx.mindfulnesslocal.feature.feedback

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface InAppFeedbackStore {
    fun readEntries(): List<InAppFeedbackEntry>
    fun saveEntries(entries: List<InAppFeedbackEntry>)
    fun markdownBacklogAbsolutePathOrNull(): String? = null
}

class InMemoryInAppFeedbackStore(
    initial: List<InAppFeedbackEntry> = emptyList(),
) : InAppFeedbackStore {
    private var entries: List<InAppFeedbackEntry> = initial

    @Synchronized
    override fun readEntries(): List<InAppFeedbackEntry> = entries

    @Synchronized
    override fun saveEntries(entries: List<InAppFeedbackEntry>) {
        this.entries = entries
    }
}

class AtomicFileInAppFeedbackStore(
    private val jsonFile: File,
    private val markdownMirrorFile: File? = null,
) : InAppFeedbackStore {

    constructor(context: Context) : this(
        jsonFile = File(context.applicationContext.filesDir, JSON_FILE_NAME),
        markdownMirrorFile = File(context.applicationContext.filesDir, MARKDOWN_FILE_NAME),
    )

    @Synchronized
    override fun readEntries(): List<InAppFeedbackEntry> {
        if (!jsonFile.isFile) return emptyList()
        val raw = runCatching { jsonFile.readText(StandardCharsets.UTF_8) }.getOrNull()
            ?: return emptyList()
        return InAppFeedbackCodec.decodeOrNull(raw) ?: emptyList()
    }

    @Synchronized
    override fun saveEntries(entries: List<InAppFeedbackEntry>) {
        val parent = jsonFile.parentFile ?: return
        if (!parent.exists()) {
            parent.mkdirs()
        }
        writeAtomically(
            targetFile = jsonFile,
            content = InAppFeedbackCodec.encode(entries),
        )
        markdownMirrorFile?.let { mdFile ->
            writeAtomically(
                targetFile = mdFile,
                content = InAppFeedbackMarkdownFormatter.formatBacklogMarkdown(entries),
            )
        }
    }

    override fun markdownBacklogAbsolutePathOrNull(): String? =
        markdownMirrorFile?.absolutePath

    private fun writeAtomically(targetFile: File, content: String) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tempFile).use { stream ->
                stream.write(content.toByteArray(StandardCharsets.UTF_8))
                stream.flush()
                runCatching { stream.fd.sync() }
            }
            try {
                Files.move(
                    tempFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    tempFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (_: Exception) {
            runCatching { tempFile.delete() }
        }
    }

    companion object {
        const val JSON_FILE_NAME = "ancla_inapp_feedback_v1.json"
        const val MARKDOWN_FILE_NAME = "ancla_feedback_backlog.md"
    }
}
