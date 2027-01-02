package bo.com.fdx.mindfulnesslocal.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

interface AuthSessionStore {
    fun read(): StoredAuthSession?
    fun write(session: StoredAuthSession)
    fun clear()
}

class InMemoryAuthSessionStore : AuthSessionStore {
    private var current: StoredAuthSession? = null
    override fun read(): StoredAuthSession? = current
    override fun write(session: StoredAuthSession) {
        current = session
    }
    override fun clear() {
        current = null
    }
}

/**
 * Encrypts user auth tokens using Android Keystore AES-256-GCM and stores them atomically
 * inside noBackupFilesDir (excluded from Android Auto Backup and unencrypted backups).
 */
class AndroidKeystoreAuthSessionStore(
    private val context: Context,
) : AuthSessionStore {
    private val lock = Any()
    private val targetFile: File
        get() = File(context.noBackupFilesDir, FILE_NAME)

    override fun read(): StoredAuthSession? = synchronized(lock) {
        val file = targetFile
        if (!file.exists()) return null
        runCatching {
            val payload = file.readBytes()
            if (payload.size <= IV_LENGTH_BYTES) return null
            val buffer = ByteBuffer.wrap(payload)
            val iv = ByteArray(IV_LENGTH_BYTES)
            buffer.get(iv)
            val cipherText = ByteArray(buffer.remaining())
            buffer.get(cipherText)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainText = String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
            SyncJson.decodeFromString<StoredAuthSession>(plainText)
        }.getOrNull()
    }

    override fun write(session: StoredAuthSession) {
        synchronized(lock) {
            val plainBytes = SyncJson.encodeToString(session).toByteArray(StandardCharsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plainBytes)
            val iv = cipher.iv
            val output = ByteBuffer.allocate(iv.size + encrypted.size)
                .put(iv)
                .put(encrypted)
                .array()

            val dest = targetFile
            dest.parentFile?.mkdirs()
            val temp = File(dest.parentFile, "$FILE_NAME.tmp")
            FileOutputStream(temp).use { stream ->
                stream.write(output)
                stream.flush()
                stream.fd.sync()
            }
            try {
                Files.move(
                    temp.toPath(),
                    dest.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    override fun clear() {
        synchronized(lock) {
            val file = targetFile
            if (file.exists()) file.delete()
            val temp = File(file.parentFile, "$FILE_NAME.tmp")
            if (temp.exists()) temp.delete()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ancla_sync_auth_master_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val FILE_NAME = "ancla_sync_session_v1.bin"
    }
}

@Serializable
data class SyncPreferences(
    val networkPolicy: SyncNetworkPolicy = SyncNetworkPolicy.REALTIME_ALWAYS,
    val pendingHabitWeeklyGoalDays: Int? = null,
    val pendingShowGratitudeCapsule: Boolean? = null,
    val pendingHabitUpdatedAtEpochMs: Long? = null,
)

interface SyncPreferencesStore {
    fun read(): SyncPreferences
    fun write(preferences: SyncPreferences)
}

class InMemorySyncPreferencesStore(
    initial: SyncPreferences = SyncPreferences(),
) : SyncPreferencesStore {
    private var current = initial
    override fun read(): SyncPreferences = current
    override fun write(preferences: SyncPreferences) {
        current = preferences
    }
}

class AtomicSyncPreferencesStore(
    private val context: Context,
) : SyncPreferencesStore {
    private val lock = Any()
    private val targetFile: File
        get() = File(context.noBackupFilesDir, PREFS_FILE_NAME)

    override fun read(): SyncPreferences = synchronized(lock) {
        val file = targetFile
        if (!file.exists()) return SyncPreferences()
        runCatching {
            SyncJson.decodeFromString<SyncPreferences>(file.readText(StandardCharsets.UTF_8))
        }.getOrDefault(SyncPreferences())
    }

    override fun write(preferences: SyncPreferences) {
        synchronized(lock) {
            val dest = targetFile
            dest.parentFile?.mkdirs()
            val temp = File(dest.parentFile, "$PREFS_FILE_NAME.tmp")
            val content = SyncJson.encodeToString(preferences).toByteArray(StandardCharsets.UTF_8)
            FileOutputStream(temp).use { stream ->
                stream.write(content)
                stream.flush()
                stream.fd.sync()
            }
            try {
                Files.move(
                    temp.toPath(),
                    dest.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private companion object {
        const val PREFS_FILE_NAME = "ancla_sync_prefs_v1.json"
    }
}
