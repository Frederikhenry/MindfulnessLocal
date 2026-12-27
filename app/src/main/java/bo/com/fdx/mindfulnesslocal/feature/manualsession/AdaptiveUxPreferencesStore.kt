package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface AdaptiveUxPreferencesStore {
    fun read(): AdaptiveUxPreferences
    fun save(preferences: AdaptiveUxPreferences)
    fun reset(): AdaptiveUxPreferences
}

object NoOpAdaptiveUxPreferencesStore : AdaptiveUxPreferencesStore {
    override fun read(): AdaptiveUxPreferences = AdaptiveUxPreferences()
    override fun save(preferences: AdaptiveUxPreferences) = Unit
    override fun reset(): AdaptiveUxPreferences = AdaptiveUxPreferences()
}

class AtomicFileAdaptiveUxPreferencesStore(
    private val prefsFile: File,
) : AdaptiveUxPreferencesStore {

    constructor(context: Context) : this(
        File(context.applicationContext.noBackupFilesDir, PREFS_FILE_NAME),
    )

    @Synchronized
    override fun read(): AdaptiveUxPreferences {
        if (!prefsFile.isFile) return AdaptiveUxPreferences()
        val raw = runCatching { prefsFile.readText(StandardCharsets.UTF_8) }.getOrNull()
            ?: return AdaptiveUxPreferences()
        val decoded = AdaptiveUxPreferencesCodec.decodeOrNull(raw)
        if (decoded == null) {
            runCatching { prefsFile.delete() }
            return AdaptiveUxPreferences()
        }
        return decoded
    }

    @Synchronized
    override fun save(preferences: AdaptiveUxPreferences) {
        val parent = prefsFile.parentFile ?: return
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${prefsFile.name}.tmp")
        val payload = AdaptiveUxPreferencesCodec.encode(preferences.normalized())
        runCatching {
            FileOutputStream(tmpFile).use { out ->
                out.write(payload.toByteArray(StandardCharsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            try {
                Files.move(
                    tmpFile.toPath(),
                    prefsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    tmpFile.toPath(),
                    prefsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }.onFailure {
            runCatching { tmpFile.delete() }
        }
    }

    @Synchronized
    override fun reset(): AdaptiveUxPreferences {
        runCatching { prefsFile.delete() }
        prefsFile.parentFile?.let { parent ->
            runCatching { File(parent, "${prefsFile.name}.tmp").delete() }
        }
        return AdaptiveUxPreferences()
    }

    companion object {
        const val PREFS_FILE_NAME = "ancla_ux_preferences_v1.json"
    }
}
