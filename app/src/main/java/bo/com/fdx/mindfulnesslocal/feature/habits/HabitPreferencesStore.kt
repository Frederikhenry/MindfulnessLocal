package bo.com.fdx.mindfulnesslocal.feature.habits

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface HabitPreferencesStore {
    fun read(): HabitPreferences
    fun save(preferences: HabitPreferences)
}

object NoOpHabitPreferencesStore : HabitPreferencesStore {
    override fun read(): HabitPreferences = HabitPreferences()
    override fun save(preferences: HabitPreferences) = Unit
}

class AtomicFileHabitPreferencesStore(
    private val prefsFile: File,
) : HabitPreferencesStore {

    constructor(context: Context) : this(
        File(context.applicationContext.noBackupFilesDir, PREFS_FILE_NAME),
    )

    @Synchronized
    override fun read(): HabitPreferences {
        if (!prefsFile.isFile) return HabitPreferences()
        val raw = runCatching { prefsFile.readText(StandardCharsets.UTF_8) }.getOrNull()
            ?: return HabitPreferences()
        val decoded = HabitPreferencesCodec.decodeOrNull(raw)
        if (decoded == null) {
            runCatching { prefsFile.delete() }
            return HabitPreferences()
        }
        return decoded
    }

    @Synchronized
    override fun save(preferences: HabitPreferences) {
        val parent = prefsFile.parentFile ?: return
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${prefsFile.name}.tmp")
        val payload = HabitPreferencesCodec.encode(preferences.normalized())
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

    companion object {
        const val PREFS_FILE_NAME = "ancla_habit_preferences_v1.json"
    }
}
