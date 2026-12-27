package bo.com.fdx.mindfulnesslocal.data.sync

import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.SyncOutboxEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncTombstoneEntity
import java.time.Instant
import java.util.UUID

object SyncTableNames {
    const val CATALOG_ITEMS = "catalog_items"
    const val TAGS = "tags"
    const val MEDITATION_SESSIONS = "meditation_sessions"
    const val SESSION_ASSESSMENTS = "session_assessments"
    const val SESSION_OBSERVATIONS = "session_observations"
    const val SESSION_TAGS = "session_tags"
}

object SyncMetadataKeys {
    const val OWNER_USER_ID = "owner_user_id"
    const val LAST_PULL_CURSOR = "last_pull_cursor"
    const val LAST_SYNCED_EPOCH_MS = "last_synced_epoch_ms"
    const val INITIAL_UPLOAD_USER_ID = "initial_upload_user_id"
}

class SyncMutationRecorder(
    private val database: AnclaDatabase,
    private val onMutationCommitted: () -> Unit = {},
) {
    private fun isSyncBound(): Boolean =
        database.syncDao().getMetadata(SyncMetadataKeys.OWNER_USER_ID) != null

    fun recordUpsertInTransaction(
        entityTable: String,
        entityId: String,
        updatedAt: Instant = Instant.now(),
    ) {
        if (!isSyncBound()) return
        val timestamp = updatedAt.toString()
        val syncDao = database.syncDao()
        syncDao.deleteTombstone(entityTable, entityId)
        val existingId = syncDao.findOutboxByEntity(entityTable, entityId)?.id ?: UUID.randomUUID().toString()
        syncDao.upsertOutbox(
            SyncOutboxEntity(
                id = existingId,
                entityTable = entityTable,
                entityId = entityId,
                operation = OP_UPSERT,
                updatedAt = timestamp,
                createdAt = timestamp,
                attempts = 0,
                lastError = null,
            ),
        )
    }

    fun recordUpsertsInTransaction(
        entries: List<Pair<String, String>>,
        updatedAt: Instant = Instant.now(),
    ) {
        if (entries.isEmpty() || !isSyncBound()) return
        val timestamp = updatedAt.toString()
        val syncDao = database.syncDao()
        val outboxEntries = entries.distinct().map { (table, id) ->
            syncDao.deleteTombstone(table, id)
            val existingId = syncDao.findOutboxByEntity(table, id)?.id ?: UUID.randomUUID().toString()
            SyncOutboxEntity(
                id = existingId,
                entityTable = table,
                entityId = id,
                operation = OP_UPSERT,
                updatedAt = timestamp,
                createdAt = timestamp,
                attempts = 0,
                lastError = null,
            )
        }
        if (outboxEntries.isNotEmpty()) {
            syncDao.upsertOutboxAll(outboxEntries)
        }
    }

    fun recordDeleteInTransaction(
        entityTable: String,
        recordId: String,
        deletedAt: Instant = Instant.now(),
    ) {
        if (!isSyncBound()) return
        val timestamp = deletedAt.toString()
        val syncDao = database.syncDao()
        syncDao.deleteOutboxByEntity(entityTable, recordId)
        val existingId = syncDao.findTombstone(entityTable, recordId)?.id ?: UUID.randomUUID().toString()
        syncDao.upsertTombstone(
            SyncTombstoneEntity(
                id = existingId,
                entityTable = entityTable,
                recordId = recordId,
                deletedAt = timestamp,
                synced = false,
            ),
        )
    }

    fun notifyCommitted() {
        onMutationCommitted()
    }

    companion object {
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"
    }
}
