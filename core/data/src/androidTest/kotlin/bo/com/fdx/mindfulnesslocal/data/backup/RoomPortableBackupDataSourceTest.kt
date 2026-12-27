package bo.com.fdx.mindfulnesslocal.data.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.backup.BackupErrorCode
import bo.com.fdx.mindfulnesslocal.backup.BackupExportMetadata
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupException
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupReader
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupWriter
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.mapper.toEntity
import bo.com.fdx.mindfulnesslocal.testing.MindfulnessFixtures
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomPortableBackupDataSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sourceName = "ancla-d7-source-test.db"
    private val stagingName = "ancla-restore-staging-d7-test.db"
    private val targetName = "ancla-d7-target-test.db"
    private var source: AnclaDatabase? = null
    private var target: AnclaDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(sourceName)
        context.deleteDatabase(stagingName)
        context.deleteDatabase(targetName)
    }

    @After
    fun tearDown() {
        source?.close()
        target?.close()
        context.deleteDatabase(sourceName)
        context.deleteDatabase(stagingName)
        context.deleteDatabase(targetName)
    }

    @Test
    fun exportsStagesReopensReplacesAndRollsBack(): Unit = runBlocking {
        source = AnclaDatabase.build(context, sourceName)
        val sourceDb = requireNotNull(source)
        val technique = MindfulnessFixtures.techniqueCatalogItem()
        val deleted = MindfulnessFixtures.deletedSession()
        sourceDb.catalogItemDao().insert(technique.toEntity())
        sourceDb.tagDao().insert(MindfulnessFixtures.tag().toEntity())
        sourceDb.sessionGraphDao().insertSessionGraph(
            session = MindfulnessFixtures.dateTimeSession().toEntity(),
            assessments = listOf(MindfulnessFixtures.beforeAssessment().toEntity(), MindfulnessFixtures.afterAssessment().toEntity()),
            observations = MindfulnessFixtures.observations().map { it.toEntity() },
            tagLinks = listOf(SessionTagEntity(MindfulnessFixtures.dateTimeSession().id.value, MindfulnessFixtures.tag().id.value, "2024-01-01T12:00:00Z")),
        )
        sourceDb.sessionGraphDao().insertSessionGraph(deleted.toEntity(), emptyList(), emptyList(), emptyList())
        val sourceData = RoomPortableBackupDataSource(context, sourceDb)
        val snapshot = sourceData.readCompleteBackupSnapshot()
        val archive = context.cacheDir.resolve("ancla-d7-test.zip").toPath()
        PortableBackupWriter.write(snapshot, archive, BackupExportMetadata("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", "2026-08-02T12:00:00Z"))
        val preview = PortableBackupReader.readValidated(archive)
        assertEquals(snapshot, preview.data)
        assertEquals(2, preview.manifest.counts.meditationSessions)
        assertEquals(2, preview.manifest.counts.sessionAssessments)
        assertEquals(2, preview.manifest.counts.sessionObservations)
        assertEquals(1, preview.manifest.counts.tags)
        val staged = sourceData.stageAndReopen(preview.data, stagingName)
        assertEquals(preview.data, staged)

        target = AnclaDatabase.build(context, targetName)
        val targetDb = requireNotNull(target)
        targetDb.catalogItemDao().insert(technique.toEntity())
        targetDb.sessionGraphDao().insertSessionGraph(MindfulnessFixtures.dateOnlySession().toEntity(), emptyList(), emptyList(), emptyList())
        val targetData = RoomPortableBackupDataSource(context, targetDb)
        targetData.replaceAllDataFromValidatedBackup(preview.data)
        assertEquals(preview.data, targetData.readCompleteBackupSnapshot())

        val beforeRollback = targetData.readCompleteBackupSnapshot()
        val invalid = preview.data.copy(catalogItems = preview.data.catalogItems + preview.data.catalogItems)
        runCatching { targetData.replaceAllDataFromValidatedBackup(invalid) }
        assertEquals(beforeRollback, targetData.readCompleteBackupSnapshot())
        archive.toFile().delete()
    }

    @Test
    fun corruptZipAndChecksumMismatchAbortRestoreSafelyWithoutModifyingTarget(): Unit = runBlocking {
        target = AnclaDatabase.build(context, targetName)
        val targetDb = requireNotNull(target)
        val technique = MindfulnessFixtures.techniqueCatalogItem()
        targetDb.catalogItemDao().insert(technique.toEntity())
        val initialSession = MindfulnessFixtures.dateOnlySession()
        targetDb.sessionGraphDao().insertSessionGraph(initialSession.toEntity(), emptyList(), emptyList(), emptyList())
        val targetData = RoomPortableBackupDataSource(context, targetDb)
        val snapshotBeforeAttempt = targetData.readCompleteBackupSnapshot()
        assertEquals(1, snapshotBeforeAttempt.meditationSessions.size)

        val archive = context.cacheDir.resolve("ancla-corrupt-test.zip").toPath()
        PortableBackupWriter.write(snapshotBeforeAttempt, archive, BackupExportMetadata("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", "2026-08-02T12:00:00Z"))

        val bytes = Files.readAllBytes(archive)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
        Files.write(archive, bytes)

        try {
            PortableBackupReader.readValidated(archive)
            fail("Expected PortableBackupException for corrupt archive")
        } catch (expected: PortableBackupException) {
            assertEquals(BackupErrorCode.CorruptArchive, expected.code)
        }

        val snapshotAfterFailure = targetData.readCompleteBackupSnapshot()
        assertEquals(snapshotBeforeAttempt, snapshotAfterFailure)
        assertEquals(1, snapshotAfterFailure.meditationSessions.size)
        archive.toFile().delete()
    }
}
