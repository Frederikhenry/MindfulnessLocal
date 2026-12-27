package bo.com.fdx.mindfulnesslocal.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS legacy_import_batches (
                id TEXT NOT NULL,
                packageId TEXT NOT NULL,
                packageSha256 TEXT NOT NULL,
                sourceFileName TEXT NOT NULL,
                sourceFileSha256 TEXT NOT NULL,
                sourceFormat TEXT NOT NULL,
                legacyImportFormatVersion INTEGER NOT NULL,
                importerVersion TEXT NOT NULL,
                profileId TEXT NOT NULL,
                profileVersion INTEGER NOT NULL,
                sourceZoneId TEXT NOT NULL,
                sourceSheetCount INTEGER NOT NULL,
                sourceRowCount INTEGER NOT NULL,
                newSessionCount INTEGER NOT NULL,
                linkedSessionCount INTEGER NOT NULL,
                skippedRowCount INTEGER NOT NULL,
                rejectedRowCount INTEGER NOT NULL,
                importedAt TEXT NOT NULL,
                createdAt TEXT NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_legacy_import_batches_packageId ON legacy_import_batches (packageId)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_legacy_import_batches_sourceFileSha256 ON legacy_import_batches (sourceFileSha256)")
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS legacy_import_records (
                id TEXT NOT NULL,
                batchId TEXT NOT NULL,
                sourceReference TEXT NOT NULL,
                sheetName TEXT NOT NULL,
                sheetIndex INTEGER NOT NULL,
                excelRowNumber INTEGER NOT NULL,
                sourceIndexValue TEXT,
                rowSha256 TEXT NOT NULL,
                rawRowJson TEXT,
                normalizedRowJson TEXT,
                mappingDecisionsJson TEXT,
                warningsJson TEXT,
                disposition TEXT NOT NULL,
                sessionId TEXT,
                createdAt TEXT NOT NULL,
                PRIMARY KEY(id),
                FOREIGN KEY(batchId) REFERENCES legacy_import_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(sessionId) REFERENCES meditation_sessions(id) ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        database.execSQL("CREATE INDEX IF NOT EXISTS index_legacy_import_records_batchId ON legacy_import_records (batchId)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_legacy_import_records_sessionId ON legacy_import_records (sessionId)")
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_legacy_import_records_sourceReference ON legacy_import_records (sourceReference)")
        database.execSQL(
            """
            CREATE TRIGGER IF NOT EXISTS delete_legacy_import_payload_after_session_purge
            AFTER DELETE ON meditation_sessions
            BEGIN
                DELETE FROM legacy_import_records WHERE sessionId = OLD.id;
            END
            """.trimIndent(),
        )
    }
}

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_outbox (
                id TEXT NOT NULL,
                entityTable TEXT NOT NULL,
                entityId TEXT NOT NULL,
                operation TEXT NOT NULL,
                updatedAt TEXT NOT NULL,
                createdAt TEXT NOT NULL,
                attempts INTEGER NOT NULL,
                lastError TEXT,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sync_outbox_entityTable_entityId ON sync_outbox (entityTable, entityId)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_createdAt ON sync_outbox (createdAt)")
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_metadata (
                key TEXT NOT NULL,
                value TEXT NOT NULL,
                PRIMARY KEY(key)
            )
            """.trimIndent(),
        )
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_tombstones (
                id TEXT NOT NULL,
                entityTable TEXT NOT NULL,
                recordId TEXT NOT NULL,
                deletedAt TEXT NOT NULL,
                synced INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sync_tombstones_entityTable_recordId ON sync_tombstones (entityTable, recordId)")
        database.execSQL("CREATE INDEX IF NOT EXISTS index_sync_tombstones_synced ON sync_tombstones (synced)")
    }
}
