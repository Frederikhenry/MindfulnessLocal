package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContinuityBackupServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d7b-service-test.db"
    private val preferencesName = "ancla-d7b-service-test"
    private var database: AnclaDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).edit().clear().commit()
        database = AnclaDatabase.build(context, databaseName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun createsVerifiedD7ZipAndRecordsItsRevision(): Unit = runBlocking {
        val gateway = FakeDirectoryGateway()
        val stateStore = ContinuityStateStore(context, preferencesName)
        stateStore.save(ContinuityState(backupTreeUri = "fake://tree", dataRevision = 3L))
        val service = ContinuityBackupService(
            context = context,
            dataSource = RoomPortableBackupDataSource(context, requireNotNull(database)),
            directoryGateway = gateway,
            stateStore = stateStore,
            operationCoordinator = ContinuityOperationCoordinator(),
        )

        val result = service.createVerifiedBackup("fake://tree")

        assertEquals(3L, result.revisionIncluded)
        assertEquals(1, gateway.documents.size)
        assertEquals(result.written.archiveSha256, stateStore.read().lastVerifiedBackupSha256)
        val saved = gateway.documents.values.single()
        val file = File.createTempFile("ancla-d7b-verified-", ".zip", context.cacheDir)
        file.writeBytes(saved)
        assertNotNull(PortableBackupReader.readValidated(file.toPath()))
        file.delete()
    }

    private class FakeDirectoryGateway : ContinuityBackupDirectoryGateway {
        val documents = linkedMapOf<String, ByteArray>()
        private var nextId = 0

        override suspend fun connect(treeUri: String) = ContinuityFolderConnection(treeUri, "Carpeta sintética")

        override suspend fun checkConnection(treeUri: String) = ContinuityFolderConnection(treeUri, "Carpeta sintética")

        override suspend fun listDirectChildren(treeUri: String, maxEntries: Int): List<ContinuityBackupDocument> =
            documents.entries.map { (name, bytes) -> ContinuityBackupDocument("doc:${name}", name, bytes.size.toLong()) }

        override suspend fun copyDocumentToFile(documentId: String, destination: File): Long {
            val bytes = documents[documentId.removePrefix("doc:")] ?: error("missing document")
            destination.writeBytes(bytes)
            return bytes.size.toLong()
        }

        override suspend fun writeVerified(treeUri: String, source: File, displayName: String): VerifiedExternalBackup {
            val name = if (documents.containsKey(displayName)) "$displayName-${nextId++}" else displayName
            val bytes = source.readBytes()
            documents[name] = bytes
            return VerifiedExternalBackup("doc:$name", name, bytes.size.toLong(), sha256(bytes))
        }

        override suspend fun deleteDocument(documentId: String) {
            documents.remove(documentId.removePrefix("doc:"))
        }

        private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
