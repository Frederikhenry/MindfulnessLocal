package bo.com.fdx.mindfulnesslocal.feature.backup

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupPaths
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.data.continuity.RoomUserDataPresenceSource
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMetadataKeys
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncMetadataEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityOperationCoordinator
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityStateStore
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityWorkScheduler
import bo.com.fdx.mindfulnesslocal.testing.MindfulnessFixtures
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRestoreRoundtripE2ETest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-backup-e2e-test.db"
    private val preferencesName = "ancla-backup-e2e-prefs"
    private var database: AnclaDatabase? = null
    private lateinit var exportZip: File
    private lateinit var tamperedZip: File
    private lateinit var safetyZip: File

    @Before
    fun setUp() {
        cleanTestArtifacts()
        database = AnclaDatabase.build(context, databaseName)
        exportZip = File(context.cacheDir, "ancla-e2e-export.zip")
        tamperedZip = File(context.cacheDir, "ancla-e2e-tampered.zip")
        safetyZip = File(context.cacheDir, "ancla-e2e-safety.zip")
    }

    @After
    fun tearDown() {
        database?.close()
        cleanTestArtifacts()
    }

    @Test
    fun exportTamperRejectSafetyBackupRestoreAndSyncOutboxRoundtrip(): Unit = runBlocking {
        val db = requireNotNull(database)
        val technique = MindfulnessFixtures.techniqueCatalogItem()
        val tag = MindfulnessFixtures.tag()
        val dateTimeSession = MindfulnessFixtures.dateTimeSession()
        val before = MindfulnessFixtures.beforeAssessment()
        val after = MindfulnessFixtures.afterAssessment()
        val observations = MindfulnessFixtures.observations()

        db.catalogItemDao().insert(technique.toEntity())
        db.tagDao().insert(tag.toEntity())
        db.sessionGraphDao().insertSessionGraph(
            session = dateTimeSession.toEntity(),
            assessments = listOf(before.toEntity(), after.toEntity()),
            observations = observations.map { it.toEntity() },
            tagLinks = listOf(
                SessionTagEntity(
                    sessionId = dateTimeSession.id.value,
                    tagId = tag.id.value,
                    createdAt = "2024-01-01T12:00:00Z",
                ),
            ),
        )
        db.syncDao().setMetadata(
            SyncMetadataEntity(
                key = SyncMetadataKeys.OWNER_USER_ID,
                value = "22222222-2222-4222-8222-222222222222",
            ),
        )

        var syncNotifyCount = 0
        val dataSource = RoomPortableBackupDataSource(
            applicationContext = context,
            database = db,
            syncRecorder = SyncMutationRecorder(db) { syncNotifyCount++ },
        )
        val coordinator = BackupRestoreCoordinator(
            applicationContext = context,
            dataSource = dataSource,
            documentGateway = AndroidBackupDocumentGateway(context.contentResolver),
            userDataPresenceSource = RoomUserDataPresenceSource(db),
            stateStore = ContinuityStateStore(context, preferencesName),
            workScheduler = NoOpContinuityWorkScheduler,
            operationCoordinator = ContinuityOperationCoordinator(),
        )

        // 1. Export D7 portable backup ZIP via document gateway
        val written = coordinator.exportTo(Uri.fromFile(exportZip))
        assertTrue(exportZip.exists() && written.archiveByteSize > 0L)
        assertEquals(1, written.manifest.counts.meditationSessions)
        assertEquals(2, written.manifest.counts.sessionAssessments)
        assertEquals(observations.size, written.manifest.counts.sessionObservations)
        assertEquals(1, written.manifest.counts.tags)

        // Inspect archive directly in-memory (no manual extraction required)
        ZipFile(exportZip).use { zip ->
            val entryNames = zip.entries().toList().map { it.name }.toSet()
            assertEquals(
                setOf(PortableBackupPaths.manifest) + PortableBackupPaths.allNonManifest,
                entryNames,
            )
        }
        val exportedPreview = PortableBackupReader.readValidated(exportZip.toPath())

        // 2. Tamper one JSONL entry and verify restore aborts cleanly on SHA-256 mismatch
        ZipFile(exportZip).use { sourceZip ->
            ZipOutputStream(tamperedZip.outputStream().buffered()).use { targetZip ->
                val entries = sourceZip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    targetZip.putNextEntry(ZipEntry(entry.name).apply { time = 0L })
                    if (entry.name == PortableBackupPaths.sessions) {
                        targetZip.write("{\"tampered\":true}\n".toByteArray())
                    } else {
                        sourceZip.getInputStream(entry).use { it.copyTo(targetZip) }
                    }
                    targetZip.closeEntry()
                }
            }
        }
        val tamperAttempt = runCatching { coordinator.prepareRestore(Uri.fromFile(tamperedZip)) }
        val tamperError = tamperAttempt.exceptionOrNull() as? PortableBackupException
        assertEquals(BackupErrorCode.ChecksumMismatch, tamperError?.code)

        // 3. Replace DB content with a distinct temporary state before restoring backup
        db.sessionTagDao().deleteAll()
        db.sessionObservationDao().deleteAll()
        db.sessionAssessmentDao().deleteAll()
        db.meditationSessionDao().deleteAll()
        db.tagDao().deleteAll()
        db.syncDao().clearOutbox()
        val sentinelSession = MindfulnessFixtures.dateOnlySession()
        db.sessionGraphDao().insertSessionGraph(sentinelSession.toEntity(), emptyList(), emptyList(), emptyList())

        // 4. Prepare restore, write safety backup capturing sentinel state, then complete atomic restore
        val prepared = coordinator.prepareRestore(Uri.fromFile(exportZip))
        val safetyWritten = coordinator.createSafetyBackup(prepared, Uri.fromFile(safetyZip))
        assertEquals(1, safetyWritten.manifest.counts.meditationSessions)
        val safetyPreview = PortableBackupReader.readValidated(safetyZip.toPath())
        assertEquals(listOf(sentinelSession.id.value), safetyPreview.data.meditationSessions.map { it.id })

        coordinator.restoreAfterSafetyBackup(prepared)

        // 5. Verify restored database matches exported snapshot identically and enqueued Sync outbox
        assertEquals(exportedPreview.data, dataSource.readCompleteBackupSnapshot())
        assertTrue(syncNotifyCount >= 1)
        val outboxTables = db.syncDao().listOutbox().map { it.entityTable }.toSet()
        assertTrue(SyncTableNames.MEDITATION_SESSIONS in outboxTables)
        assertTrue(SyncTableNames.SESSION_ASSESSMENTS in outboxTables)
        assertTrue(SyncTableNames.SESSION_OBSERVATIONS in outboxTables)
        assertTrue(SyncTableNames.CATALOG_ITEMS in outboxTables)
        assertTrue(SyncTableNames.TAGS in outboxTables)
        assertTrue(SyncTableNames.SESSION_TAGS in outboxTables)
    }

    private fun cleanTestArtifacts() {
        context.deleteDatabase(databaseName)
        context.databaseList()
            .filter { it.startsWith(RoomPortableBackupDataSource.STAGING_PREFIX) }
            .forEach(context::deleteDatabase)
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).edit().clear().commit()
        listOf("ancla-e2e-export.zip", "ancla-e2e-tampered.zip", "ancla-e2e-safety.zip")
            .map { File(context.cacheDir, it) }
            .forEach { it.delete() }
    }

    private object NoOpContinuityWorkScheduler : ContinuityWorkScheduler {
        override fun scheduleDebouncedBackup() = Unit
        override fun scheduleDailyCheck() = Unit
        override fun cancelBackups() = Unit
    }
}
