package bo.com.fdx.mindfulnesslocal.backup

import java.nio.file.Files
import java.time.Instant
import java.util.zip.ZipFile
import kotlin.io.path.deleteIfExists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PortableBackupFormatTest {
    @Test
    fun writesCanonicalRoundTripAndAnalyticsWithoutChangingOriginalText() {
        val root = Files.createTempDirectory("ancla-backup-test-")
        try {
            val first = root.resolve("first.zip")
            val second = root.resolve("second.zip")
            val metadata = BackupExportMetadata("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", "2026-08-02T12:00:00Z")
            val data = fixture()
            val written = PortableBackupWriter.write(data, first, metadata)
            PortableBackupWriter.write(data, second, metadata)
            assertEquals(Files.readAllBytes(first).toList(), Files.readAllBytes(second).toList())
            val preview = PortableBackupReader.readValidated(first)
            assertEquals(data, preview.data)
            assertEquals(1, preview.manifest.counts.meditationSessions)
            assertEquals(1, preview.manifest.counts.sessionAssessments)
            ZipFile(first.toFile()).use { zip ->
                val csv = zip.getInputStream(zip.getEntry("analytics/catalog_items.csv")).readBytes()
                assertEquals(0xEF, csv[0].toInt() and 0xFF)
                assertTrue(csv.toString(Charsets.UTF_8).contains("'=Formula"))
                assertTrue(zip.getInputStream(zip.getEntry("data/meditation_sessions.jsonl")).readBytes().toString(Charsets.UTF_8).contains("\"actualDurationSeconds\":0"))
            }
            assertTrue(written.archiveSha256.length == 64)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsChecksumMismatch() {
        val root = Files.createTempDirectory("ancla-backup-corrupt-")
        try {
            val archive = root.resolve("backup.zip")
            PortableBackupWriter.write(fixture(), archive, BackupExportMetadata("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", "2026-08-02T12:00:00Z"))
            val bytes = Files.readAllBytes(archive)
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
            Files.write(archive, bytes)
            val error = assertFailsWith<PortableBackupException> { PortableBackupReader.readValidated(archive) }
            assertEquals(BackupErrorCode.CorruptArchive, error.code)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsBrokenReference() {
        val root = Files.createTempDirectory("ancla-backup-invalid-")
        try {
            val invalid = fixture().copy(sessionAssessments = listOf(fixture().sessionAssessments.single().copy(sessionId = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb")))
            val invalidArchive = root.resolve("invalid.zip")
            val error = assertFailsWith<PortableBackupException> {
                PortableBackupWriter.write(invalid, invalidArchive, BackupExportMetadata("cccccccc-cccc-4ccc-8ccc-cccccccccccc", "2026-08-02T12:00:00Z"))
            }
            assertEquals(BackupErrorCode.BrokenReference, error.code)
            assertTrue(!Files.exists(invalidArchive))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun fixture() = PortableBackupDataV1(
        meditationSessions = listOf(
            BackupMeditationSessionV1(
                id = "11111111-1111-4111-8111-111111111111",
                localDate = "2026-08-02",
                startedAt = "2026-08-02T12:00:00Z",
                endedAt = "2026-08-02T12:00:00Z",
                timePrecision = "DATE_TIME",
                zoneId = "America/La_Paz",
                plannedDurationSeconds = null,
                actualDurationSeconds = 0,
                techniqueId = "22222222-2222-4222-8222-222222222222",
                status = "COMPLETED",
                shortNote = "Línea, \"comilla\" y 🙂",
                gratitudeText = null,
                source = "SYNTHETIC_FIXTURE",
                sourceReference = "fixture",
                createdAt = "2026-08-02T12:00:00Z",
                updatedAt = "2026-08-02T12:00:00Z",
                deletedAt = null,
                schemaVersion = "1.0.0",
            ),
        ),
        sessionAssessments = listOf(BackupSessionAssessmentV1("33333333-3333-4333-8333-333333333333", "11111111-1111-4111-8111-111111111111", "BEFORE", 0, null, 10, null, null, null, 1, "2026-08-02T12:00:00Z", "2026-08-02T12:00:00Z")),
        catalogItems = listOf(BackupCatalogItemV1("22222222-2222-4222-8222-222222222222", "TECHNIQUE", "formula", "=Formula", null, true, true, 0, "2026-08-02T12:00:00Z", "2026-08-02T12:00:00Z")),
        sessionObservations = listOf(BackupSessionObservationV1("44444444-4444-4444-8444-444444444444", "11111111-1111-4111-8111-111111111111", "CONTEXT", "22222222-2222-4222-8222-222222222222", "texto", true, 0, "MIXED", "2026-08-02T12:00:00Z")),
        tags = listOf(BackupTagV1("55555555-5555-4555-8555-555555555555", "synthetic", "Sintético", "2026-08-02T12:00:00Z", "2026-08-02T12:00:00Z")),
        sessionTags = listOf(BackupSessionTagV1("11111111-1111-4111-8111-111111111111", "55555555-5555-4555-8555-555555555555", "2026-08-02T12:00:00Z")),
    )
}
