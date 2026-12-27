package bo.com.fdx.mindfulnesslocal.database.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["entityTable", "entityId"], unique = true),
        Index(value = ["createdAt"]),
    ],
)
data class SyncOutboxEntity(
    @androidx.room.PrimaryKey val id: String,
    val entityTable: String,
    val entityId: String,
    val operation: String,
    val updatedAt: String,
    val createdAt: String,
    val attempts: Int,
    val lastError: String?,
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @androidx.room.PrimaryKey val key: String,
    val value: String,
)

@Entity(
    tableName = "sync_tombstones",
    indices = [
        Index(value = ["entityTable", "recordId"], unique = true),
        Index(value = ["synced"]),
    ],
)
data class SyncTombstoneEntity(
    @androidx.room.PrimaryKey val id: String,
    val entityTable: String,
    val recordId: String,
    val deletedAt: String,
    val synced: Boolean,
)
