package bo.com.fdx.mindfulnesslocal.data.safety

import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.database.ANCLA_DATABASE_NAME
import bo.com.fdx.mindfulnesslocal.database.ANCLA_DATABASE_VERSION
import bo.com.fdx.mindfulnesslocal.database.MIGRATION_1_2
import bo.com.fdx.mindfulnesslocal.database.MIGRATION_2_3
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnclaDataSafetyGuardTest {

    @Test
    fun databaseConstantsRemainLockedToCanonicalValues() {
        assertEquals("ancla.db", ANCLA_DATABASE_NAME, "Database name must strictly remain ancla.db to prevent orphan db creation.")
        assertEquals(3, ANCLA_DATABASE_VERSION, "Database version must remain 3 under canonical Room Schema v3.")
    }

    @Test
    fun exportedSchemasMatchCanonicalSha256Fingerprints() {
        val rootDir = resolveProjectRootDir()
        val schemaDir = File(rootDir, "core/database/schemas/bo.com.fdx.mindfulnesslocal.database.AnclaDatabase")

        val schemaV1 = File(schemaDir, "1.json")
        assertTrue(schemaV1.exists(), "Schema 1.json must exist in repository schemas.")
        assertEquals(SCHEMA_V1_SHA256, schemaV1.readBytes().sha256Hex())

        val schemaV2 = File(schemaDir, "2.json")
        assertTrue(schemaV2.exists(), "Schema 2.json must exist in repository schemas.")
        assertEquals(SCHEMA_V2_SHA256, schemaV2.readBytes().sha256Hex())

        val schemaV3 = File(schemaDir, "3.json")
        assertTrue(schemaV3.exists(), "Schema 3.json must exist in repository schemas.")
        assertEquals(SCHEMA_V3_SHA256, schemaV3.readBytes().sha256Hex())
    }

    @Test
    fun productionCodebaseContainsZeroDestructiveMigrationFallbacks() {
        val rootDir = resolveProjectRootDir()
        val sourceDirs = listOf(
            File(rootDir, "core"),
            File(rootDir, "app"),
        )

        val forbiddenKeywords = listOf(
            "fallbackToDestructiveMigration()",
            "fallbackToDestructiveMigrationFrom",
            "fallbackToDestructiveMigrationOnDowngrade()",
        )

        val violations = mutableListOf<String>()

        sourceDirs.forEach { dir ->
            dir.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .filter { it.absolutePath.contains("${File.separator}src${File.separator}main${File.separator}") }
                .forEach { file ->
                    val text = file.readText()
                    forbiddenKeywords.forEach { keyword ->
                        if (text.contains(keyword)) {
                            violations.add("${file.relativeTo(rootDir)} contains forbidden keyword '$keyword'")
                        }
                    }
                }
        }

        assertTrue(
            violations.isEmpty(),
            "Found destructive migration calls in production code:\n${violations.joinToString("\n")}",
        )
    }

    @Test
    fun migrationsOneToTwoAndTwoToThreeContainZeroDropStatementsForDomainTables() {
        assertEquals(1, MIGRATION_1_2.startVersion)
        assertEquals(2, MIGRATION_1_2.endVersion)
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)

        val rootDir = resolveProjectRootDir()
        val migrationFile = File(rootDir, "core/database/src/main/kotlin/bo/com/fdx/mindfulnesslocal/database/AnclaMigrations.kt")
        assertTrue(migrationFile.exists(), "AnclaMigrations.kt must exist.")
        val content = migrationFile.readText()

        assertFalse(
            content.contains("DROP TABLE", ignoreCase = true),
            "Migrations must never contain DROP TABLE statements.",
        )
        assertFalse(
            content.contains("DELETE FROM meditation_sessions", ignoreCase = false),
            "Migrations must never truncate or delete meditation_sessions.",
        )
        assertFalse(
            content.contains("DELETE FROM session_assessments", ignoreCase = false),
            "Migrations must never truncate or delete session_assessments.",
        )
        assertFalse(
            content.contains("DELETE FROM catalog_items", ignoreCase = false),
            "Migrations must never truncate or delete catalog_items.",
        )
    }

    @Test
    fun stagingCleanupPrefixGuardsAgainstProductionDatabaseDeletion() {
        assertEquals("ancla-restore-staging-", RoomPortableBackupDataSource.STAGING_PREFIX)
        assertFalse(
            ANCLA_DATABASE_NAME.startsWith(RoomPortableBackupDataSource.STAGING_PREFIX),
            "Production database ancla.db must NEVER match staging prefix.",
        )
    }

    private fun resolveProjectRootDir(): File {
        var current: File? = File(".").canonicalFile
        while (current != null) {
            if (File(current, "settings.gradle.kts").exists()) {
                return current
            }
            current = current.parentFile
        }
        return File(".").canonicalFile
    }

    private fun ByteArray.sha256Hex(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(this)
            .joinToString(separator = "") { "%02X".format(it) }

    private companion object {
        const val SCHEMA_V1_SHA256 = "CDC7DB3E467BF99AC31DA796F3634CE9F88336D1B65BCEA7F1E1DE8AC6093AD6"
        const val SCHEMA_V2_SHA256 = "2A051BA245832A047E82A4677E6E250EE811C9F203C79682B92F64F39F9116FC"
        const val SCHEMA_V3_SHA256 = "B57028CDF8E5EAAEA38018EF5436BF2B61EE6801CABE5F0ADD843A656BF84116"
    }
}
