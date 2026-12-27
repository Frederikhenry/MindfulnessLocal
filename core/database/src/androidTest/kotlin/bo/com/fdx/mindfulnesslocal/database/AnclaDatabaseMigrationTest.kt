package bo.com.fdx.mindfulnesslocal.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnclaDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AnclaDatabase::class.java.canonicalName!!,
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migration1To2PreservesV1RowsAndCreatesEmptyProvenanceTables() {
        val databaseName = "ancla-d8-v1-migration-test.db"
        helper.createDatabase(databaseName, 1).apply {
            execSQL("INSERT INTO catalog_items VALUES ('11111111-1111-4111-8111-111111111111','TECHNIQUE','user.technique.11111111-1111-4111-8111-111111111111','Synthetic',NULL,0,0,0,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z')")
            execSQL("INSERT INTO meditation_sessions VALUES ('22222222-2222-4222-8222-222222222222','2026-08-03',NULL,NULL,'DATE_ONLY','America/La_Paz',NULL,600,'11111111-1111-4111-8111-111111111111','COMPLETED',NULL,'synthetic gratitude','MANUAL',NULL,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z',NULL,'1.0.0')")
            execSQL("INSERT INTO session_assessments VALUES ('33333333-3333-4333-8333-333333333333','22222222-2222-4222-8222-222222222222','BEFORE',0,NULL,NULL,NULL,NULL,NULL,1,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z')")
            execSQL("INSERT INTO session_observations VALUES ('44444444-4444-4444-8444-444444444444','22222222-2222-4222-8222-222222222222','CONTEXT',NULL,'synthetic',1,NULL,'FREE_TEXT','2026-08-03T00:00:00Z')")
            execSQL("INSERT INTO tags VALUES ('55555555-5555-4555-8555-555555555555','synthetic','Synthetic','2026-08-03T00:00:00Z','2026-08-03T00:00:00Z')")
            execSQL("INSERT INTO session_tags VALUES ('22222222-2222-4222-8222-222222222222','55555555-5555-4555-8555-555555555555','2026-08-03T00:00:00Z')")
            close()
        }
        val migrated = helper.runMigrationsAndValidate(databaseName, 2, true, MIGRATION_1_2)
        try {
            val database = migrated
            assertEquals(1, database.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, database.query("SELECT COUNT(*) FROM session_assessments").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, database.query("SELECT COUNT(*) FROM session_observations").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, database.query("SELECT COUNT(*) FROM session_tags").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, database.query("SELECT COUNT(*) FROM legacy_import_batches").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, database.query("SELECT COUNT(*) FROM legacy_import_records").use { it.moveToFirst(); it.getInt(0) })
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migration1To2PreservesComprehensiveRepresentativeV1FixtureAndEnablesV2Operations() {
        val databaseName = "ancla-representative-v1-migration-test.db"

        // 1. Create v1 database and insert representative fixture
        val longNote = "Esta es una nota sintética extensa de prueba para verificar que el almacenamiento de texto multilínea sobrevive sin truncamiento ni corrupción durante el proceso de migración de esquema Room de versión 1 a versión 2. Contiene saltos de línea y múltiples párrafos."

        val unicodeNote = "Atención plena y calma profunda 🧘 ✨ Ñandú en el río Paraná"

        helper.createDatabase(databaseName, 1).apply {
            // Catalog items: system technique and user-created technique
            execSQL("INSERT INTO catalog_items VALUES ('10000000-0000-4000-8000-000000000001','TECHNIQUE','system.technique.mindfulness','Respiración consciente','Técnica base de respiración',1,1,1,'2026-08-01T08:00:00Z','2026-08-01T08:00:00Z')")
            execSQL("INSERT INTO catalog_items VALUES ('10000000-0000-4000-8000-000000000002','TECHNIQUE','user.technique.10000000-0000-4000-8000-000000000002','Escaneo corporal personalizado','Atención a sensaciones',0,1,2,'2026-08-01T08:00:00Z','2026-08-01T08:00:00Z')")

            // Session 1: DATE_ONLY, techniqueId = NULL, note = NULL, active
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000001','2026-08-01',NULL,NULL,'DATE_ONLY','America/La_Paz',NULL,300,NULL,'COMPLETED',NULL,NULL,'MANUAL',NULL,'2026-08-01T12:00:00Z','2026-08-01T12:00:00Z',NULL,'1.0.0')")

            // Session 2: DATE_TIME, system technique, empty note, before/after assessments
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000002','2026-08-02','2026-08-02T09:00:00Z','2026-08-02T09:10:00Z','DATE_TIME','UTC',600,600,'10000000-0000-4000-8000-000000000001','COMPLETED','','Gratitud matutina','MANUAL',NULL,'2026-08-02T09:10:00Z','2026-08-02T09:10:00Z',NULL,'1.0.0')")

            // Session 3: DATE_TIME, user technique, unicode note, America/Buenos_Aires
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000003','2026-08-02','2026-08-02T15:00:00Z','2026-08-02T15:20:00Z','DATE_TIME','America/Buenos_Aires',1200,1200,'10000000-0000-4000-8000-000000000002','COMPLETED','$unicodeNote',NULL,'MANUAL',NULL,'2026-08-02T15:20:00Z','2026-08-02T15:20:00Z',NULL,'1.0.0')")

            // Session 4: Soft-deleted / in trash (deletedAt != NULL), long note
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000004','2026-08-03','2026-08-03T18:00:00Z','2026-08-03T18:30:00Z','DATE_TIME','America/La_Paz',1800,1800,'10000000-0000-4000-8000-000000000001','DELETED','$longNote',NULL,'MANUAL',NULL,'2026-08-03T18:30:00Z','2026-08-03T18:30:00Z','2026-08-03T19:00:00Z','1.0.0')")

            // Session 5: DATE_ONLY, planned 900, actual 900, techniqueId = NULL
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000005','2026-08-04',NULL,NULL,'DATE_ONLY','America/La_Paz',900,900,NULL,'COMPLETED','Sesión de prueba 5',NULL,'MANUAL',NULL,'2026-08-04T12:00:00Z','2026-08-04T12:00:00Z',NULL,'1.0.0')")

            // Assessments for Session 2: before (edge 0) and after (edge 10)
            execSQL("INSERT INTO session_assessments VALUES ('30000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002','BEFORE',0,2,3,4,5,6,1,'2026-08-02T09:00:00Z','2026-08-02T09:00:00Z')")
            execSQL("INSERT INTO session_assessments VALUES ('30000000-0000-4000-8000-000000000002','20000000-0000-4000-8000-000000000002','AFTER',10,1,0,8,1,9,1,'2026-08-02T09:10:00Z','2026-08-02T09:10:00Z')")

            // Observations
            execSQL("INSERT INTO session_observations VALUES ('40000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000003','SENSATION',NULL,'Sensación de calor en las manos',1,3,'FREE_TEXT','2026-08-02T15:20:00Z')")
            execSQL("INSERT INTO session_observations VALUES ('40000000-0000-4000-8000-000000000002','20000000-0000-4000-8000-000000000005','CONTEXT',NULL,'Silencio matutino en sala',1,NULL,'FREE_TEXT','2026-08-04T12:00:00Z')")

            // Tags and SessionTags
            execSQL("INSERT INTO tags VALUES ('50000000-0000-4000-8000-000000000001','respiracion','Respiración','2026-08-01T08:00:00Z','2026-08-01T08:00:00Z')")
            execSQL("INSERT INTO tags VALUES ('50000000-0000-4000-8000-000000000002','manana','Mañana','2026-08-01T08:00:00Z','2026-08-01T08:00:00Z')")
            execSQL("INSERT INTO session_tags VALUES ('20000000-0000-4000-8000-000000000002','50000000-0000-4000-8000-000000000001','2026-08-02T09:10:00Z')")
            execSQL("INSERT INTO session_tags VALUES ('20000000-0000-4000-8000-000000000003','50000000-0000-4000-8000-000000000002','2026-08-02T15:20:00Z')")

            close()
        }

        // 2. Execute MIGRATION_1_2 and validate schema 2
        val migrated = helper.runMigrationsAndValidate(databaseName, 2, true, MIGRATION_1_2)

        try {
            // Verify counts
            assertEquals(5, migrated.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM catalog_items").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM session_assessments").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM session_observations").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM tags").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM session_tags").use { it.moveToFirst(); it.getInt(0) })

            // Verify new tables created empty
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM legacy_import_batches").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM legacy_import_records").use { it.moveToFirst(); it.getInt(0) })

            // Verify null techniqueId preservation on session 1
            migrated.query("SELECT techniqueId, shortNote, actualDurationSeconds, deletedAt FROM meditation_sessions WHERE id = '20000000-0000-4000-8000-000000000001'").use {
                assertTrue(it.moveToFirst())
                assertTrue(it.isNull(0)) // techniqueId is null
                assertTrue(it.isNull(1)) // shortNote is null
                assertEquals(300L, it.getLong(2))
                assertTrue(it.isNull(3)) // active
            }

            // Verify Unicode note preservation on session 3
            migrated.query("SELECT shortNote, zoneId, actualDurationSeconds FROM meditation_sessions WHERE id = '20000000-0000-4000-8000-000000000003'").use {
                assertTrue(it.moveToFirst())
                assertEquals(unicodeNote, it.getString(0))
                assertEquals("America/Buenos_Aires", it.getString(1))
                assertEquals(1200L, it.getLong(2))
            }

            // Verify long note and soft delete on session 4
            migrated.query("SELECT shortNote, status, deletedAt FROM meditation_sessions WHERE id = '20000000-0000-4000-8000-000000000004'").use {
                assertTrue(it.moveToFirst())
                assertEquals(longNote, it.getString(0))
                assertEquals("DELETED", it.getString(1))
                assertEquals("2026-08-03T19:00:00Z", it.getString(2))
            }

            // Verify assessment scores 0 and 10 on session 2
            migrated.query("SELECT moment, moodScore FROM session_assessments WHERE sessionId = '20000000-0000-4000-8000-000000000002' ORDER BY moment DESC").use {
                assertTrue(it.moveToFirst())
                assertEquals("BEFORE", it.getString(0))
                assertEquals(0, it.getInt(1))
                assertTrue(it.moveToNext())
                assertEquals("AFTER", it.getString(0))
                assertEquals(10, it.getInt(1))
            }

            // Verify observations
            migrated.query("SELECT rawText, intensity FROM session_observations WHERE id = '40000000-0000-4000-8000-000000000001'").use {
                assertTrue(it.moveToFirst())
                assertEquals("Sensación de calor en las manos", it.getString(0))
                assertEquals(3, it.getInt(1))
            }

            // 3. Posterior write in v2: Insert a new session and verify
            migrated.execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000006','2026-08-05','2026-08-05T08:00:00Z','2026-08-05T08:15:00Z','DATE_TIME','America/La_Paz',900,900,NULL,'COMPLETED','Sesión posterior v2',NULL,'MANUAL',NULL,'2026-08-05T08:15:00Z','2026-08-05T08:15:00Z',NULL,'1.0.0')")

            assertEquals(6, migrated.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })

            // 4. Verify trigger delete_legacy_import_payload_after_session_purge
            migrated.execSQL("INSERT INTO legacy_import_batches VALUES ('b1','pkg-1','hash-p','test.xlsx','hash-f','XLSX',1,'0.1.0','prof',1,'UTC',1,1,1,0,0,0,'2026-08-05T00:00:00Z','2026-08-05T00:00:00Z')")
            migrated.execSQL("INSERT INTO legacy_import_records VALUES ('r1','b1','ref:1','Sheet1',0,2,'0','hash-r',NULL,NULL,NULL,NULL,'IMPORTED_NEW','20000000-0000-4000-8000-000000000006','2026-08-05T00:00:00Z')")

            assertEquals(1, migrated.query("SELECT COUNT(*) FROM legacy_import_records WHERE sessionId = '20000000-0000-4000-8000-000000000006'").use { it.moveToFirst(); it.getInt(0) })

            // Purge the session permanently
            migrated.execSQL("DELETE FROM meditation_sessions WHERE id = '20000000-0000-4000-8000-000000000006'")

            // Trigger should have cleaned up legacy_import_records
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM legacy_import_records WHERE sessionId = '20000000-0000-4000-8000-000000000006'").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(5, migrated.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })

        } finally {
            migrated.close()
        }
    }

    @Test
    fun migration2To3PreservesV2RowsAndCreatesEmptySyncTables() {
        val databaseName = "ancla-v2-to-v3-migration-test.db"
        helper.createDatabase(databaseName, 2).apply {
            execSQL("INSERT INTO catalog_items VALUES ('11111111-1111-4111-8111-111111111111','TECHNIQUE','user.technique.11111111-1111-4111-8111-111111111111','Synthetic v2',NULL,0,1,0,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z')")
            execSQL("INSERT INTO meditation_sessions VALUES ('22222222-2222-4222-8222-222222222222','2026-08-03',NULL,NULL,'DATE_ONLY','America/La_Paz',NULL,600,'11111111-1111-4111-8111-111111111111','COMPLETED','Nota v2','Gratitud v2','MANUAL',NULL,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z',NULL,'1.0.0')")
            execSQL("INSERT INTO session_assessments VALUES ('33333333-3333-4333-8333-333333333333','22222222-2222-4222-8222-222222222222','BEFORE',0,NULL,NULL,NULL,NULL,NULL,1,'2026-08-03T00:00:00Z','2026-08-03T00:00:00Z')")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(databaseName, 3, true, MIGRATION_2_3)
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM catalog_items").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM session_assessments").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM sync_outbox").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM sync_metadata").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM sync_tombstones").use { it.moveToFirst(); it.getInt(0) })

            migrated.execSQL("INSERT INTO sync_outbox VALUES ('out-1','meditation_sessions','22222222-2222-4222-8222-222222222222','UPSERT','2026-08-03T00:00:00Z','2026-08-03T00:00:00Z',0,NULL)")
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM sync_outbox").use { it.moveToFirst(); it.getInt(0) })
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migration1To3ChainedPreservesAllDataAndEnablesSyncTables() {
        val databaseName = "ancla-v1-to-v3-chained-migration-test.db"
        helper.createDatabase(databaseName, 1).apply {
            execSQL("INSERT INTO catalog_items VALUES ('10000000-0000-4000-8000-000000000001','TECHNIQUE','system.technique.breath_awareness','Atención a la respiración',NULL,1,1,10,'2026-08-01T08:00:00Z','2026-08-01T08:00:00Z')")
            execSQL("INSERT INTO meditation_sessions VALUES ('20000000-0000-4000-8000-000000000001','2026-08-01',NULL,NULL,'DATE_ONLY','America/La_Paz',NULL,300,'10000000-0000-4000-8000-000000000001','COMPLETED','Nota v1',NULL,'MANUAL',NULL,'2026-08-01T12:00:00Z','2026-08-01T12:00:00Z',NULL,'1.0.0')")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(databaseName, 3, true, MIGRATION_1_2, MIGRATION_2_3)
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM meditation_sessions").use { it.moveToFirst(); it.getInt(0) })
            migrated.query("SELECT shortNote, actualDurationSeconds FROM meditation_sessions WHERE id = '20000000-0000-4000-8000-000000000001'").use {
                assertTrue(it.moveToFirst())
                assertEquals("Nota v1", it.getString(0))
                assertEquals(300L, it.getLong(1))
            }
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM sync_outbox").use { it.moveToFirst(); it.getInt(0) })
        } finally {
            migrated.close()
        }
    }
}

