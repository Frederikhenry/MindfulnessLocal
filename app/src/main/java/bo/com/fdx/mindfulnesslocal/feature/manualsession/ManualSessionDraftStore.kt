package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface ManualSessionDraftStore {
    fun read(): ManualSessionDraft?
    fun save(draft: ManualSessionDraft)
    fun clear()
}

object NoOpManualSessionDraftStore : ManualSessionDraftStore {
    override fun read(): ManualSessionDraft? = null
    override fun save(draft: ManualSessionDraft) = Unit
    override fun clear() = Unit
}

class AtomicFileManualSessionDraftStore(
    private val draftFile: File,
) : ManualSessionDraftStore {

    constructor(context: Context) : this(
        File(context.applicationContext.noBackupFilesDir, DRAFT_FILE_NAME),
    )

    @Synchronized
    override fun read(): ManualSessionDraft? {
        if (!draftFile.isFile) return null
        val raw = runCatching { draftFile.readText(StandardCharsets.UTF_8) }.getOrNull() ?: return null
        val decoded = ManualSessionDraftCodec.decodeOrNull(raw)
        if (decoded == null) {
            runCatching { draftFile.delete() }
        }
        return decoded
    }

    @Synchronized
    override fun save(draft: ManualSessionDraft) {
        val parent = draftFile.parentFile ?: return
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${draftFile.name}.tmp")
        val payload = ManualSessionDraftCodec.encode(draft)
        runCatching {
            FileOutputStream(tmpFile).use { out ->
                out.write(payload.toByteArray(StandardCharsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    draftFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    draftFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }.onFailure {
            runCatching { tmpFile.delete() }
        }
    }

    @Synchronized
    override fun clear() {
        runCatching { draftFile.delete() }
        draftFile.parentFile?.let { parent ->
            runCatching { File(parent, "${draftFile.name}.tmp").delete() }
        }
    }

    companion object {
        const val DRAFT_FILE_NAME = "ancla_manual_session_draft_v1.json"
    }
}
