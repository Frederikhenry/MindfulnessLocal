package bo.com.fdx.mindfulnesslocal.data.backup

import android.content.Context
import androidx.room.RoomDatabase
import bo.com.fdx.mindfulnesslocal.backup.BackupCatalogItemV1
import bo.com.fdx.mindfulnesslocal.backup.BackupMeditationSessionV1
import bo.com.fdx.mindfulnesslocal.backup.BackupSessionAssessmentV1
import bo.com.fdx.mindfulnesslocal.backup.BackupSessionObservationV1
import bo.com.fdx.mindfulnesslocal.backup.BackupSessionTagV1
import bo.com.fdx.mindfulnesslocal.backup.BackupTagV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupDataV1
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMetadataKeys
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RoomPortableBackupDataSource(
    private val applicationContext: Context,
    private val database: AnclaDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncRecorder: SyncMutationRecorder = SyncMutationRecorder(database),
) {
    suspend fun readCompleteBackupSnapshot(): PortableBackupDataV1 = withContext(ioDispatcher) {
        database.runInTransaction(Callable { readRawSnapshot(database) })
    }

    suspend fun stageAndReopen(
        data: PortableBackupDataV1,
        databaseName: String,
    ): PortableBackupDataV1 = withContext(ioDispatcher) {
        cleanupDatabase(databaseName)
        var staging: AnclaDatabase? = null
        var completed = false
        try {
            val stagingDatabase = AnclaDatabase.build(applicationContext, databaseName)
            staging = stagingDatabase
            stagingDatabase.runInTransaction(Callable {
                insertAll(stagingDatabase, data)
                readRawSnapshot(stagingDatabase)
            })
            stagingDatabase.close()
            staging = null
            val reopenedSnapshot = AnclaDatabase.build(applicationContext, databaseName).use { reopened ->
                reopened.runInTransaction(Callable { readRawSnapshot(reopened) })
            }
            completed = true
            reopenedSnapshot
        } finally {
            staging?.close()
            if (!completed) cleanupDatabase(databaseName)
        }
    }

    suspend fun replaceAllDataFromValidatedBackup(data: PortableBackupDataV1): PortableBackupDataV1 {
        val snapshot = withContext(ioDispatcher) {
            database.runInTransaction(Callable {
                deleteAll(database)
                insertAll(database, data)
                database.syncDao().clearOutbox()
                database.syncDao().clearTombstones()
                if (database.syncDao().getMetadata(SyncMetadataKeys.OWNER_USER_ID) != null) {
                    val outboxEntries = buildList {
                        data.catalogItems.forEach { add(SyncTableNames.CATALOG_ITEMS to it.id) }
                        data.tags.forEach { add(SyncTableNames.TAGS to it.id) }
                        data.meditationSessions.forEach { add(SyncTableNames.MEDITATION_SESSIONS to it.id) }
                        data.sessionAssessments.forEach { add(SyncTableNames.SESSION_ASSESSMENTS to it.id) }
                        data.sessionObservations.forEach { add(SyncTableNames.SESSION_OBSERVATIONS to it.id) }
                        data.sessionTags.forEach { add(SyncTableNames.SESSION_TAGS to "${it.sessionId}|${it.tagId}") }
                    }
                    syncRecorder.recordUpsertsInTransaction(outboxEntries)
                }
                readRawSnapshot(database)
            })
        }
        syncRecorder.notifyCommitted()
        return snapshot
    }

    fun cleanupDatabase(databaseName: String) {
        require(databaseName.startsWith(STAGING_PREFIX)) { "Only Ancla staging databases may be deleted." }
        applicationContext.deleteDatabase(databaseName)
    }

    private fun insertAll(target: AnclaDatabase, data: PortableBackupDataV1) {
        if (data.catalogItems.isNotEmpty()) target.catalogItemDao().insertAll(data.catalogItems.map { it.toEntity() })
        if (data.tags.isNotEmpty()) target.tagDao().insertAll(data.tags.map { it.toEntity() })
        if (data.meditationSessions.isNotEmpty()) target.meditationSessionDao().insertAll(data.meditationSessions.map { it.toEntity() })
        if (data.sessionAssessments.isNotEmpty()) target.sessionAssessmentDao().insertAll(data.sessionAssessments.map { it.toEntity() })
        if (data.sessionObservations.isNotEmpty()) target.sessionObservationDao().insertAll(data.sessionObservations.map { it.toEntity() })
        if (data.sessionTags.isNotEmpty()) target.sessionTagDao().linkAll(data.sessionTags.map { it.toEntity() })
    }

    private fun deleteAll(target: AnclaDatabase) {
        target.legacyImportDao().deleteAllRecords()
        target.legacyImportDao().deleteAllBatches()
        target.sessionTagDao().deleteAll()
        target.sessionObservationDao().deleteAll()
        target.sessionAssessmentDao().deleteAll()
        target.meditationSessionDao().deleteAll()
        target.tagDao().deleteAll()
        target.catalogItemDao().deleteAll()
    }

    private fun readRawSnapshot(source: AnclaDatabase): PortableBackupDataV1 = PortableBackupDataV1(
        meditationSessions = source.meditationSessionDao().listAll().map { it.toBackup() },
        sessionAssessments = source.sessionAssessmentDao().listAll().map { it.toBackup() },
        catalogItems = source.catalogItemDao().listAll().map { it.toBackup() },
        sessionObservations = source.sessionObservationDao().listAll().map { it.toBackup() },
        tags = source.tagDao().list().map { it.toBackup() },
        sessionTags = source.sessionTagDao().listAll().map { it.toBackup() },
    )

    private fun MeditationSessionEntity.toBackup() = BackupMeditationSessionV1(id, localDate, startedAt, endedAt, timePrecision, zoneId, plannedDurationSeconds, actualDurationSeconds, techniqueId, status, shortNote, gratitudeText, source, sourceReference, createdAt, updatedAt, deletedAt, schemaVersion)
    private fun SessionAssessmentEntity.toBackup() = BackupSessionAssessmentV1(id, sessionId, moment, moodScore, stressScore, anxietyScore, energyScore, mentalNoiseScore, focusScore, scaleVersion, createdAt, updatedAt)
    private fun CatalogItemEntity.toBackup() = BackupCatalogItemV1(id, category, canonicalKey, displayName, description, isSystem, isActive, sortOrder, createdAt, updatedAt)
    private fun SessionObservationEntity.toBackup() = BackupSessionObservationV1(id, sessionId, category, catalogItemId, rawText, isPrimary, intensity, source, createdAt)
    private fun TagEntity.toBackup() = BackupTagV1(id, normalizedName, displayName, createdAt, updatedAt)
    private fun SessionTagEntity.toBackup() = BackupSessionTagV1(sessionId, tagId, createdAt)

    private fun BackupMeditationSessionV1.toEntity() = MeditationSessionEntity(id, localDate, startedAt, endedAt, timePrecision, zoneId, plannedDurationSeconds, actualDurationSeconds, techniqueId, status, shortNote, gratitudeText, source, sourceReference, createdAt, updatedAt, deletedAt, schemaVersion)
    private fun BackupSessionAssessmentV1.toEntity() = SessionAssessmentEntity(id, sessionId, moment, moodScore, stressScore, anxietyScore, energyScore, mentalNoiseScore, focusScore, scaleVersion, createdAt, updatedAt)
    private fun BackupCatalogItemV1.toEntity() = CatalogItemEntity(id, category, canonicalKey, displayName, description, isSystem, isActive, sortOrder, createdAt, updatedAt)
    private fun BackupSessionObservationV1.toEntity() = SessionObservationEntity(id, sessionId, category, catalogItemId, rawText, isPrimary, intensity, source, createdAt)
    private fun BackupTagV1.toEntity() = TagEntity(id, normalizedName, displayName, createdAt, updatedAt)
    private fun BackupSessionTagV1.toEntity() = SessionTagEntity(sessionId, tagId, createdAt)

    companion object {
        const val STAGING_PREFIX = "ancla-restore-staging-"
    }
}

private fun <T : RoomDatabase> T.use(block: (T) -> PortableBackupDataV1): PortableBackupDataV1 = try {
    block(this)
} finally {
    close()
}
