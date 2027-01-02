package bo.com.fdx.mindfulnesslocal.sync

import bo.com.fdx.mindfulnesslocal.data.sync.SyncMetadataKeys
import bo.com.fdx.mindfulnesslocal.data.sync.SyncTableNames
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncMetadataEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncOutboxEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncTombstoneEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

class RoomSyncMergeEngine(
    private val database: AnclaDatabase,
    private val postgrest: SupabasePostgrestClient,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
    private val pushBatchSize: Int = DEFAULT_PUSH_BATCH_SIZE,
) {
    fun ensureInitialUserLink(userId: String) {
        database.runInTransaction(Runnable {
            val syncDao = database.syncDao()
            val prevOwner = syncDao.getMetadata(SyncMetadataKeys.OWNER_USER_ID)
            val prevInitialUser = syncDao.getMetadata(SyncMetadataKeys.INITIAL_UPLOAD_USER_ID)
            if (prevOwner != userId) {
                syncDao.deleteMetadata(SyncMetadataKeys.LAST_PULL_CURSOR)
                syncDao.setMetadata(SyncMetadataEntity(SyncMetadataKeys.OWNER_USER_ID, userId))
            }
            if (prevInitialUser != userId) {
                enqueueAllExistingRowsLocked()
                syncDao.setMetadata(SyncMetadataEntity(SyncMetadataKeys.INITIAL_UPLOAD_USER_ID, userId))
            }
        })
    }

    fun clearSyncBinding() {
        database.runInTransaction(Runnable {
            val syncDao = database.syncDao()
            syncDao.clearOutbox()
            syncDao.clearTombstones()
            syncDao.clearMetadata()
        })
    }

    fun pushPendingMutations(
        userId: String,
        accessToken: String,
    ) {
        val pendingOutbox = database.syncDao().listOutbox()
            .sortedWith(compareBy<SyncOutboxEntity> { tablePushPriority(it.entityTable) }.thenBy { it.createdAt }.thenBy { it.id })

        val effectiveBatchSize = pushBatchSize.coerceAtLeast(1)
        var idx = 0
        while (idx < pendingOutbox.size) {
            val table = pendingOutbox[idx].entityTable
            val tableGroup = mutableListOf<SyncOutboxEntity>()
            while (idx < pendingOutbox.size && pendingOutbox[idx].entityTable == table) {
                tableGroup += pendingOutbox[idx]
                idx += 1
            }
            tableGroup.chunked(effectiveBatchSize).forEach { chunk ->
                if (chunk.size == 1) {
                    pushOutboxEntry(userId, accessToken, chunk.single())
                } else {
                    pushOutboxChunk(userId, accessToken, table, chunk)
                }
            }
        }

        val pendingTombstones = database.syncDao().listUnsyncedTombstones()
        for (tombstone in pendingTombstones) {
            pushTombstone(userId, accessToken, tombstone)
        }
    }

    private fun pushOutboxChunk(
        userId: String,
        accessToken: String,
        table: String,
        chunk: List<SyncOutboxEntity>,
    ) {
        val syncDao = database.syncDao()
        try {
            when (table) {
                SyncTableNames.CATALOG_ITEMS -> {
                    val dtos = chunk.mapNotNull { database.catalogItemDao().getById(it.entityId)?.toRemoteDto(userId) }
                    postgrest.upsertCatalogItemsBatch(accessToken, dtos)
                }
                SyncTableNames.TAGS -> {
                    val dtos = chunk.mapNotNull { database.tagDao().getById(it.entityId)?.toRemoteDto(userId) }
                    postgrest.upsertTagsBatch(accessToken, dtos)
                }
                SyncTableNames.MEDITATION_SESSIONS -> {
                    val dtos = chunk.mapNotNull { database.meditationSessionDao().getById(it.entityId)?.toRemoteDto(userId) }
                    postgrest.upsertMeditationSessionsBatch(accessToken, dtos)
                }
                SyncTableNames.SESSION_ASSESSMENTS -> {
                    val dtos = chunk.mapNotNull { database.sessionAssessmentDao().getById(it.entityId)?.toRemoteDto(userId) }
                    postgrest.upsertSessionAssessmentsBatch(accessToken, dtos)
                }
                SyncTableNames.SESSION_OBSERVATIONS -> {
                    val dtos = chunk.mapNotNull { database.sessionObservationDao().getById(it.entityId)?.toRemoteDto(userId) }
                    postgrest.upsertSessionObservationsBatch(accessToken, dtos)
                }
                SyncTableNames.SESSION_TAGS -> {
                    val dtos = chunk.mapNotNull { entry ->
                        val parts = entry.entityId.split('|')
                        if (parts.size == 2 && database.sessionTagDao().exists(parts[0], parts[1])) {
                            database.sessionTagDao().listByTagId(parts[1])
                                .firstOrNull { it.sessionId == parts[0] }
                                ?.toRemoteDto(userId)
                        } else {
                            null
                        }
                    }
                    postgrest.upsertSessionTagsBatch(accessToken, dtos)
                }
                else -> {
                    chunk.forEach { pushOutboxEntry(userId, accessToken, it) }
                    return
                }
            }
            database.runInTransaction(Runnable {
                chunk.forEach { syncDao.deleteOutboxById(it.id) }
            })
        } catch (conflict: SupabaseApiException) {
            if (conflict.isConflict) {
                chunk.forEach { pushOutboxEntry(userId, accessToken, it) }
                return
            }
            chunk.forEach { syncDao.recordOutboxFailure(it.id, conflict.safeMessage) }
            throw conflict
        }
    }

    fun pullIncremental(
        accessToken: String,
    ) {
        val cursor = database.syncDao().getMetadata(SyncMetadataKeys.LAST_PULL_CURSOR)
        val catalogs = postgrest.pullCatalogItems(accessToken, cursor)
        val tags = postgrest.pullTags(accessToken, cursor)
        val sessions = postgrest.pullMeditationSessions(accessToken, cursor)
        val assessments = postgrest.pullSessionAssessments(accessToken, cursor)
        val observations = postgrest.pullSessionObservations(accessToken, cursor)
        val sessionTags = postgrest.pullSessionTags(accessToken, cursor)
        val tombstones = postgrest.pullTombstones(accessToken, cursor)

        var maxServerCursor = cursor
        fun observeCursor(candidate: String?) {
            val normalized = normalizePgTimestampOrNull(candidate) ?: return
            if (maxServerCursor == null || parseInstantSafe(normalized) > parseInstantSafe(maxServerCursor!!)) {
                maxServerCursor = normalized
            }
        }

        database.runInTransaction(Runnable {
            catalogs.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteCatalogItemLocked(it.toEntity())
            }
            tags.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteTagLocked(it.toEntity())
            }
            sessions.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteSessionLocked(it.toEntity())
            }
            assessments.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteAssessmentLocked(it.toEntity())
            }
            observations.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteObservationLocked(it.toEntity())
            }
            sessionTags.forEach {
                observeCursor(it.serverUpdatedAt)
                mergeRemoteSessionTagLocked(it.toEntity())
            }
            tombstones.forEach {
                observeCursor(it.serverUpdatedAt)
                applyRemoteTombstoneLocked(it)
            }
            if (maxServerCursor != null) {
                database.syncDao().setMetadata(
                    SyncMetadataEntity(SyncMetadataKeys.LAST_PULL_CURSOR, maxServerCursor!!),
                )
            }
            database.syncDao().setMetadata(
                SyncMetadataEntity(SyncMetadataKeys.LAST_SYNCED_EPOCH_MS, nowEpochMs().toString()),
            )
        })
    }

    fun applyRealtimeEvent(event: RealtimeDatabaseEvent) {
        val record = event.record ?: event.oldRecord ?: return
        database.runInTransaction(Runnable {
            when (event.table) {
                SyncTableNames.CATALOG_ITEMS -> {
                    if (event.eventType == "DELETE") {
                        val id = record["id"]?.toString()?.trim('"') ?: return@Runnable
                        database.catalogItemDao().deleteById(id)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteCatalogItemDto>(record)
                        mergeRemoteCatalogItemLocked(dto.toEntity())
                    }
                }
                SyncTableNames.TAGS -> {
                    if (event.eventType == "DELETE") {
                        val id = record["id"]?.toString()?.trim('"') ?: return@Runnable
                        database.tagDao().deleteById(id)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteTagDto>(record)
                        mergeRemoteTagLocked(dto.toEntity())
                    }
                }
                SyncTableNames.MEDITATION_SESSIONS -> {
                    if (event.eventType == "DELETE") {
                        val id = record["id"]?.toString()?.trim('"') ?: return@Runnable
                        database.meditationSessionDao().purgeById(id)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteMeditationSessionDto>(record)
                        mergeRemoteSessionLocked(dto.toEntity())
                    }
                }
                SyncTableNames.SESSION_ASSESSMENTS -> {
                    if (event.eventType == "DELETE") {
                        val id = record["id"]?.toString()?.trim('"') ?: return@Runnable
                        database.sessionAssessmentDao().deleteById(id)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteSessionAssessmentDto>(record)
                        mergeRemoteAssessmentLocked(dto.toEntity())
                    }
                }
                SyncTableNames.SESSION_OBSERVATIONS -> {
                    if (event.eventType == "DELETE") {
                        val id = record["id"]?.toString()?.trim('"') ?: return@Runnable
                        database.sessionObservationDao().deleteById(id)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteSessionObservationDto>(record)
                        mergeRemoteObservationLocked(dto.toEntity())
                    }
                }
                SyncTableNames.SESSION_TAGS -> {
                    val sessionId = record["session_id"]?.toString()?.trim('"') ?: return@Runnable
                    val tagId = record["tag_id"]?.toString()?.trim('"') ?: return@Runnable
                    if (event.eventType == "DELETE") {
                        database.sessionTagDao().unlink(sessionId, tagId)
                    } else {
                        val dto = SyncJson.decodeFromJsonElement<RemoteSessionTagDto>(record)
                        mergeRemoteSessionTagLocked(dto.toEntity())
                    }
                }
                "sync_tombstones" -> {
                    if (event.eventType != "DELETE") {
                        val dto = SyncJson.decodeFromJsonElement<RemoteSyncTombstoneDto>(record)
                        applyRemoteTombstoneLocked(dto)
                    }
                }
            }
            database.syncDao().setMetadata(
                SyncMetadataEntity(SyncMetadataKeys.LAST_SYNCED_EPOCH_MS, nowEpochMs().toString()),
            )
        })
    }

    private fun pushOutboxEntry(
        userId: String,
        accessToken: String,
        entry: SyncOutboxEntity,
    ) {
        val syncDao = database.syncDao()
        try {
            when (entry.entityTable) {
                SyncTableNames.CATALOG_ITEMS -> {
                    val local = database.catalogItemDao().getById(entry.entityId)
                    if (local != null) {
                        try {
                            postgrest.upsertCatalogItem(accessToken, local.toRemoteDto(userId))
                        } catch (conflict: SupabaseApiException) {
                            if (!conflict.isConflict) throw conflict
                            val existingRemote = postgrest.findCatalogItemByCanonicalKey(
                                accessToken = accessToken,
                                category = local.category,
                                canonicalKey = local.canonicalKey,
                            ) ?: throw conflict
                            val mergedEntity = database.runInTransaction(Callable {
                                mergeRemoteCatalogItemLocked(existingRemote.toEntity(), preferLocalIfNewer = local)
                                database.catalogItemDao().getById(existingRemote.id)
                            })
                            if (mergedEntity != null && parseInstantSafe(local.updatedAt) > parseInstantSafe(existingRemote.updatedAt)) {
                                postgrest.upsertCatalogItem(accessToken, mergedEntity.toRemoteDto(userId))
                            }
                        }
                    }
                }
                SyncTableNames.TAGS -> {
                    val local = database.tagDao().getById(entry.entityId)
                    if (local != null) {
                        try {
                            postgrest.upsertTag(accessToken, local.toRemoteDto(userId))
                        } catch (conflict: SupabaseApiException) {
                            if (!conflict.isConflict) throw conflict
                            val existingRemote = postgrest.findTagByNormalizedName(
                                accessToken = accessToken,
                                normalizedName = local.normalizedName,
                            ) ?: throw conflict
                            database.runInTransaction(Runnable {
                                mergeRemoteTagLocked(existingRemote.toEntity())
                            })
                        }
                    }
                }
                SyncTableNames.MEDITATION_SESSIONS -> {
                    val local = database.meditationSessionDao().getById(entry.entityId)
                    if (local != null) {
                        postgrest.upsertMeditationSession(accessToken, local.toRemoteDto(userId))
                    }
                }
                SyncTableNames.SESSION_ASSESSMENTS -> {
                    val local = database.sessionAssessmentDao().getById(entry.entityId)
                    if (local != null) {
                        try {
                            postgrest.upsertSessionAssessment(accessToken, local.toRemoteDto(userId))
                        } catch (conflict: SupabaseApiException) {
                            if (!conflict.isConflict) throw conflict
                            val existingRemote = postgrest.findAssessmentBySessionAndMoment(
                                accessToken = accessToken,
                                sessionId = local.sessionId,
                                moment = local.moment,
                            ) ?: throw conflict
                            val canonical = local.copy(id = existingRemote.id)
                            database.runInTransaction(Runnable {
                                database.sessionAssessmentDao().deleteById(local.id)
                                if (database.sessionAssessmentDao().getById(canonical.id) == null) {
                                    database.sessionAssessmentDao().insert(canonical)
                                } else {
                                    database.sessionAssessmentDao().update(canonical)
                                }
                            })
                            postgrest.upsertSessionAssessment(accessToken, canonical.toRemoteDto(userId))
                        }
                    }
                }
                SyncTableNames.SESSION_OBSERVATIONS -> {
                    val local = database.sessionObservationDao().getById(entry.entityId)
                    if (local != null) {
                        postgrest.upsertSessionObservation(accessToken, local.toRemoteDto(userId))
                    }
                }
                SyncTableNames.SESSION_TAGS -> {
                    val parts = entry.entityId.split('|')
                    if (parts.size == 2) {
                        val (sessionId, tagId) = parts
                        if (database.sessionTagDao().exists(sessionId, tagId)) {
                            val link = database.sessionTagDao().listByTagId(tagId)
                                .firstOrNull { it.sessionId == sessionId }
                            if (link != null) {
                                postgrest.upsertSessionTag(accessToken, link.toRemoteDto(userId))
                            }
                        }
                    }
                }
            }
            syncDao.deleteOutboxById(entry.id)
        } catch (ex: SupabaseApiException) {
            syncDao.recordOutboxFailure(entry.id, ex.safeMessage)
            throw ex
        }
    }

    private fun pushTombstone(
        userId: String,
        accessToken: String,
        tombstone: SyncTombstoneEntity,
    ) {
        val dto = RemoteSyncTombstoneDto(
            userId = userId,
            id = tombstone.id,
            entityTable = tombstone.entityTable,
            recordId = tombstone.recordId,
            deletedAt = tombstone.deletedAt,
        )
        postgrest.upsertTombstone(accessToken, dto)
        when (tombstone.entityTable) {
            SyncTableNames.MEDITATION_SESSIONS ->
                postgrest.deleteRemoteRecord(accessToken, "meditation_sessions", "id=eq.${tombstone.recordId}")
            SyncTableNames.SESSION_OBSERVATIONS ->
                postgrest.deleteRemoteRecord(accessToken, "session_observations", "id=eq.${tombstone.recordId}")
            SyncTableNames.SESSION_ASSESSMENTS ->
                postgrest.deleteRemoteRecord(accessToken, "session_assessments", "id=eq.${tombstone.recordId}")
            SyncTableNames.SESSION_TAGS -> {
                val parts = tombstone.recordId.split('|')
                if (parts.size == 2) {
                    postgrest.deleteRemoteRecord(
                        accessToken,
                        "session_tags",
                        "session_id=eq.${parts[0]}&tag_id=eq.${parts[1]}",
                    )
                }
            }
        }
        database.syncDao().markTombstoneSynced(tombstone.id)
    }

    private fun enqueueAllExistingRowsLocked() {
        val now = Instant.ofEpochMilli(nowEpochMs()).toString()
        val syncDao = database.syncDao()
        val entries = mutableListOf<SyncOutboxEntity>()

        fun addEntry(table: String, id: String, updatedAt: String) {
            if (syncDao.findOutboxByEntity(table, id) != null) return
            entries += SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityTable = table,
                entityId = id,
                operation = "UPSERT",
                updatedAt = updatedAt,
                createdAt = now,
                attempts = 0,
                lastError = null,
            )
        }

        database.catalogItemDao().listAll().forEach { addEntry(SyncTableNames.CATALOG_ITEMS, it.id, it.updatedAt) }
        database.tagDao().list().forEach { addEntry(SyncTableNames.TAGS, it.id, it.updatedAt) }
        database.meditationSessionDao().listAll().forEach { addEntry(SyncTableNames.MEDITATION_SESSIONS, it.id, it.updatedAt) }
        database.sessionAssessmentDao().listAll().forEach { addEntry(SyncTableNames.SESSION_ASSESSMENTS, it.id, it.updatedAt) }
        database.sessionObservationDao().listAll().forEach { addEntry(SyncTableNames.SESSION_OBSERVATIONS, it.id, it.createdAt) }
        database.sessionTagDao().listAll().forEach { addEntry(SyncTableNames.SESSION_TAGS, "${it.sessionId}|${it.tagId}", it.createdAt) }

        if (entries.isNotEmpty()) {
            syncDao.upsertOutboxAll(entries)
        }
    }

    private fun mergeRemoteCatalogItemLocked(
        remote: CatalogItemEntity,
        preferLocalIfNewer: CatalogItemEntity? = null,
    ) {
        val catalogDao = database.catalogItemDao()
        val byId = catalogDao.getById(remote.id)
        if (byId != null) {
            if (shouldApplyRemote(SyncTableNames.CATALOG_ITEMS, remote.id, remote.updatedAt, byId.updatedAt)) {
                val conflicting = catalogDao.findByCanonicalKey(remote.category, remote.canonicalKey)
                if (conflicting != null && conflicting.id != remote.id) {
                    catalogDao.update(conflicting.copy(canonicalKey = "__rebind_${conflicting.id}"))
                    database.meditationSessionDao().rebindTechniqueId(conflicting.id, remote.id)
                    database.sessionObservationDao().rebindCatalogItemId(conflicting.id, remote.id)
                    database.syncDao().deleteOutboxByEntity(SyncTableNames.CATALOG_ITEMS, conflicting.id)
                    catalogDao.deleteById(conflicting.id)
                }
                catalogDao.update(remote)
            }
            return
        }

        val byNaturalKey = catalogDao.findByCanonicalKey(remote.category, remote.canonicalKey)
        if (byNaturalKey != null && byNaturalKey.id != remote.id) {
            val localNewer = preferLocalIfNewer ?: byNaturalKey
            val resolved = if (parseInstantSafe(localNewer.updatedAt) > parseInstantSafe(remote.updatedAt)) {
                localNewer.copy(id = remote.id)
            } else {
                remote
            }
            // Libera la clave única antes de insertar la fila canónica remota para no disparar ON DELETE CASCADE.
            catalogDao.update(byNaturalKey.copy(canonicalKey = "__rebind_${byNaturalKey.id}"))
            catalogDao.insert(resolved)
            database.meditationSessionDao().rebindTechniqueId(byNaturalKey.id, remote.id)
            database.sessionObservationDao().rebindCatalogItemId(byNaturalKey.id, remote.id)
            database.syncDao().deleteOutboxByEntity(SyncTableNames.CATALOG_ITEMS, byNaturalKey.id)
            catalogDao.deleteById(byNaturalKey.id)
            return
        }

        catalogDao.insert(remote)
    }

    private fun mergeRemoteTagLocked(remote: TagEntity) {
        val tagDao = database.tagDao()
        val byId = tagDao.getById(remote.id)
        if (byId != null) {
            if (shouldApplyRemote(SyncTableNames.TAGS, remote.id, remote.updatedAt, byId.updatedAt)) {
                val conflicting = tagDao.findByNormalizedName(remote.normalizedName)
                if (conflicting != null && conflicting.id != remote.id) {
                    tagDao.update(conflicting.copy(normalizedName = "__rebind_${conflicting.id}"))
                    rebindTagChildrenLocked(fromTagId = conflicting.id, toTagId = remote.id)
                    database.syncDao().deleteOutboxByEntity(SyncTableNames.TAGS, conflicting.id)
                    tagDao.deleteById(conflicting.id)
                }
                tagDao.update(remote)
            }
            return
        }

        val byNormalized = tagDao.findByNormalizedName(remote.normalizedName)
        if (byNormalized != null && byNormalized.id != remote.id) {
            val winner = if (parseInstantSafe(byNormalized.updatedAt) > parseInstantSafe(remote.updatedAt)) {
                byNormalized.copy(id = remote.id)
            } else {
                remote
            }
            // Libera normalizedName antes de insertar el tag remoto para reasignar enlaces sin cascade delete.
            tagDao.update(byNormalized.copy(normalizedName = "__rebind_${byNormalized.id}"))
            tagDao.insert(winner)
            rebindTagChildrenLocked(fromTagId = byNormalized.id, toTagId = remote.id)
            database.syncDao().deleteOutboxByEntity(SyncTableNames.TAGS, byNormalized.id)
            tagDao.deleteById(byNormalized.id)
            return
        }

        tagDao.insert(remote)
    }

    private fun rebindTagChildrenLocked(fromTagId: String, toTagId: String) {
        val sessionTagDao = database.sessionTagDao()
        sessionTagDao.listByTagId(fromTagId).forEach { oldLink ->
            sessionTagDao.linkIgnore(oldLink.copy(tagId = toTagId))
            sessionTagDao.unlink(oldLink.sessionId, fromTagId)
        }
    }

    private fun mergeRemoteSessionLocked(remote: MeditationSessionEntity) {
        val tombstone = database.syncDao().findTombstone(SyncTableNames.MEDITATION_SESSIONS, remote.id)
        if (tombstone != null && parseInstantSafe(tombstone.deletedAt) >= parseInstantSafe(remote.updatedAt)) {
            return
        }
        val sessionDao = database.meditationSessionDao()
        val remoteTechId = remote.techniqueId
        val safeRemote = if (remoteTechId != null && database.catalogItemDao().getById(remoteTechId) == null) {
            remote.copy(techniqueId = null)
        } else {
            remote
        }
        val existing = sessionDao.getById(safeRemote.id)
        if (existing == null) {
            sessionDao.insert(safeRemote)
        } else if (shouldApplyRemote(SyncTableNames.MEDITATION_SESSIONS, safeRemote.id, safeRemote.updatedAt, existing.updatedAt)) {
            sessionDao.update(safeRemote)
        }
    }

    private fun mergeRemoteAssessmentLocked(remote: SessionAssessmentEntity) {
        if (!database.meditationSessionDao().existsById(remote.sessionId)) return
        val assessmentDao = database.sessionAssessmentDao()
        val byId = assessmentDao.getById(remote.id)
        if (byId != null) {
            if (shouldApplyRemote(SyncTableNames.SESSION_ASSESSMENTS, remote.id, remote.updatedAt, byId.updatedAt)) {
                assessmentDao.update(remote)
            }
            return
        }
        val byNatural = assessmentDao.getBySessionAndMoment(remote.sessionId, remote.moment)
        if (byNatural != null) {
            if (parseInstantSafe(remote.updatedAt) >= parseInstantSafe(byNatural.updatedAt)) {
                assessmentDao.deleteById(byNatural.id)
                assessmentDao.insert(remote)
            }
            return
        }
        assessmentDao.insert(remote)
    }

    private fun mergeRemoteObservationLocked(remote: SessionObservationEntity) {
        val tombstone = database.syncDao().findTombstone(SyncTableNames.SESSION_OBSERVATIONS, remote.id)
        if (tombstone != null && parseInstantSafe(tombstone.deletedAt) >= parseInstantSafe(remote.createdAt)) {
            return
        }
        if (!database.meditationSessionDao().existsById(remote.sessionId)) return
        val remoteCatalogId = remote.catalogItemId
        val safeRemote = if (remoteCatalogId != null && database.catalogItemDao().getById(remoteCatalogId) == null) {
            remote.copy(catalogItemId = null)
        } else {
            remote
        }
        val obsDao = database.sessionObservationDao()
        val existing = obsDao.getById(safeRemote.id)
        if (existing == null) {
            obsDao.insert(safeRemote)
        } else if (database.syncDao().findOutboxByEntity(SyncTableNames.SESSION_OBSERVATIONS, safeRemote.id) == null) {
            obsDao.update(safeRemote)
        }
    }

    private fun mergeRemoteSessionTagLocked(remote: SessionTagEntity) {
        val tombstone = database.syncDao().findTombstone(SyncTableNames.SESSION_TAGS, "${remote.sessionId}|${remote.tagId}")
        if (tombstone != null && parseInstantSafe(tombstone.deletedAt) >= parseInstantSafe(remote.createdAt)) {
            return
        }
        if (!database.meditationSessionDao().existsById(remote.sessionId)) return
        if (database.tagDao().getById(remote.tagId) == null) return
        database.sessionTagDao().linkIgnore(remote)
    }

    private fun applyRemoteTombstoneLocked(dto: RemoteSyncTombstoneDto) {
        val deletedAt = normalizePgTimestamp(dto.deletedAt)
        val outbox = database.syncDao().findOutboxByEntity(dto.entityTable, dto.recordId)
        if (outbox != null && parseInstantSafe(outbox.updatedAt) > parseInstantSafe(deletedAt)) {
            return
        }
        when (dto.entityTable) {
            SyncTableNames.MEDITATION_SESSIONS -> database.meditationSessionDao().purgeById(dto.recordId)
            SyncTableNames.SESSION_OBSERVATIONS -> database.sessionObservationDao().deleteById(dto.recordId)
            SyncTableNames.SESSION_ASSESSMENTS -> database.sessionAssessmentDao().deleteById(dto.recordId)
            SyncTableNames.SESSION_TAGS -> {
                val parts = dto.recordId.split('|')
                if (parts.size == 2) {
                    database.sessionTagDao().unlink(parts[0], parts[1])
                }
            }
        }
        database.syncDao().deleteOutboxByEntity(dto.entityTable, dto.recordId)
    }

    private fun shouldApplyRemote(
        table: String,
        id: String,
        remoteUpdatedAt: String,
        localUpdatedAt: String,
    ): Boolean {
        val pendingLocal = database.syncDao().findOutboxByEntity(table, id)
        if (pendingLocal != null && parseInstantSafe(localUpdatedAt) >= parseInstantSafe(remoteUpdatedAt)) {
            return false
        }
        return parseInstantSafe(remoteUpdatedAt) >= parseInstantSafe(localUpdatedAt)
    }

    private fun parseInstantSafe(iso: String): Instant =
        runCatching { Instant.parse(normalizePgTimestamp(iso)) }.getOrDefault(Instant.EPOCH)

    private fun tablePushPriority(table: String): Int = when (table) {
        SyncTableNames.CATALOG_ITEMS -> 0
        SyncTableNames.TAGS -> 1
        SyncTableNames.MEDITATION_SESSIONS -> 2
        SyncTableNames.SESSION_ASSESSMENTS -> 3
        SyncTableNames.SESSION_OBSERVATIONS -> 4
        SyncTableNames.SESSION_TAGS -> 5
        else -> 6
    }

    private fun RemoteCatalogItemDto.toEntity() = CatalogItemEntity(
        id = id,
        category = category,
        canonicalKey = canonicalKey,
        displayName = displayName,
        description = description,
        isSystem = isSystem,
        isActive = isActive,
        sortOrder = sortOrder,
        createdAt = normalizePgTimestamp(createdAt),
        updatedAt = normalizePgTimestamp(updatedAt),
    )

    private fun RemoteTagDto.toEntity() = TagEntity(
        id = id,
        normalizedName = normalizedName,
        displayName = displayName,
        createdAt = normalizePgTimestamp(createdAt),
        updatedAt = normalizePgTimestamp(updatedAt),
    )

    private fun RemoteMeditationSessionDto.toEntity() = MeditationSessionEntity(
        id = id,
        localDate = localDate,
        startedAt = normalizePgTimestampOrNull(startedAt),
        endedAt = normalizePgTimestampOrNull(endedAt),
        timePrecision = timePrecision,
        zoneId = zoneId,
        plannedDurationSeconds = plannedDurationSeconds,
        actualDurationSeconds = actualDurationSeconds,
        techniqueId = techniqueId,
        status = status,
        shortNote = shortNote,
        gratitudeText = gratitudeText,
        source = source,
        sourceReference = sourceReference,
        createdAt = normalizePgTimestamp(createdAt),
        updatedAt = normalizePgTimestamp(updatedAt),
        deletedAt = normalizePgTimestampOrNull(deletedAt),
        schemaVersion = schemaVersion,
    )

    private fun RemoteSessionAssessmentDto.toEntity() = SessionAssessmentEntity(
        id = id,
        sessionId = sessionId,
        moment = moment,
        moodScore = moodScore,
        stressScore = stressScore,
        anxietyScore = anxietyScore,
        energyScore = energyScore,
        mentalNoiseScore = mentalNoiseScore,
        focusScore = focusScore,
        scaleVersion = scaleVersion,
        createdAt = normalizePgTimestamp(createdAt),
        updatedAt = normalizePgTimestamp(updatedAt),
    )

    private fun RemoteSessionObservationDto.toEntity() = SessionObservationEntity(
        id = id,
        sessionId = sessionId,
        category = category,
        catalogItemId = catalogItemId,
        rawText = rawText,
        isPrimary = isPrimary,
        intensity = intensity,
        source = source,
        createdAt = normalizePgTimestamp(createdAt),
    )

    private fun RemoteSessionTagDto.toEntity() = SessionTagEntity(
        sessionId = sessionId,
        tagId = tagId,
        createdAt = normalizePgTimestamp(createdAt),
    )

    private fun CatalogItemEntity.toRemoteDto(userId: String) = RemoteCatalogItemDto(
        userId = userId,
        id = id,
        category = category,
        canonicalKey = canonicalKey,
        displayName = displayName,
        description = description,
        isSystem = isSystem,
        isActive = isActive,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun TagEntity.toRemoteDto(userId: String) = RemoteTagDto(
        userId = userId,
        id = id,
        normalizedName = normalizedName,
        displayName = displayName,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun MeditationSessionEntity.toRemoteDto(userId: String) = RemoteMeditationSessionDto(
        userId = userId,
        id = id,
        localDate = localDate,
        startedAt = startedAt,
        endedAt = endedAt,
        timePrecision = timePrecision,
        zoneId = zoneId,
        plannedDurationSeconds = plannedDurationSeconds,
        actualDurationSeconds = actualDurationSeconds,
        techniqueId = techniqueId,
        status = status,
        shortNote = shortNote,
        gratitudeText = gratitudeText,
        source = source,
        sourceReference = sourceReference,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        schemaVersion = schemaVersion,
    )

    private fun SessionAssessmentEntity.toRemoteDto(userId: String) = RemoteSessionAssessmentDto(
        userId = userId,
        id = id,
        sessionId = sessionId,
        moment = moment,
        moodScore = moodScore,
        stressScore = stressScore,
        anxietyScore = anxietyScore,
        energyScore = energyScore,
        mentalNoiseScore = mentalNoiseScore,
        focusScore = focusScore,
        scaleVersion = scaleVersion,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun SessionObservationEntity.toRemoteDto(userId: String) = RemoteSessionObservationDto(
        userId = userId,
        id = id,
        sessionId = sessionId,
        category = category,
        catalogItemId = catalogItemId,
        rawText = rawText,
        isPrimary = isPrimary,
        intensity = intensity,
        source = source,
        createdAt = createdAt,
    )

    private fun SessionTagEntity.toRemoteDto(userId: String) = RemoteSessionTagDto(
        userId = userId,
        sessionId = sessionId,
        tagId = tagId,
        createdAt = createdAt,
    )

    companion object {
        const val DEFAULT_PUSH_BATCH_SIZE = 100
    }
}
