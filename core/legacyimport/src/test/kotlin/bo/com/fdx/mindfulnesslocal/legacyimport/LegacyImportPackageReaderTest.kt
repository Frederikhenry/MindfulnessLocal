package bo.com.fdx.mindfulnesslocal.legacyimport

import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.encodeToString

class LegacyImportPackageReaderTest {
    @Test
    fun validatesPackageAndStableSourceReference() {
        val archive = packageFixture()
        assertEquals(1, LegacyImportPackageReader.readValidated(archive).sourceRows.size)
    }

    @Test
    fun rejectsUnknownFile() {
        val archive = packageFixture(extra = true)
        val error = assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(archive) }
        assertEquals(LegacyImportErrorCode.InvalidPackage, error.code)
    }

    @Test
    fun rejectsChecksumMismatchMissingFilePathTraversalUnsupportedVersionAndInvalidTimezone() {
        val checksumMismatch = packageFixture(tamperContent = true)
        assertEquals(
            LegacyImportErrorCode.ChecksumMismatch,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(checksumMismatch) }.code,
        )

        val missingFile = packageFixture(omitFile = "analysis/summary.json")
        assertEquals(
            LegacyImportErrorCode.MissingRequiredFile,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(missingFile) }.code,
        )

        val traversal = packageFixture(extraEntryName = "../escape.txt")
        assertEquals(
            LegacyImportErrorCode.UnsafePackage,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(traversal) }.code,
        )

        val unsupportedVersion = packageFixture(formatVersion = 99)
        assertEquals(
            LegacyImportErrorCode.UnsupportedImportFormat,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(unsupportedVersion) }.code,
        )

        val invalidTimezone = packageFixture(zoneId = "Invalid/Zone_Nowhere")
        assertEquals(
            LegacyImportErrorCode.InvalidTimezone,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(invalidTimezone) }.code,
        )

        val corrupt = Files.createTempFile("legacy-corrupt", ".zip").apply {
            Files.write(this, "not a zip".toByteArray())
        }
        assertEquals(
            LegacyImportErrorCode.InvalidPackage,
            assertFailsWith<LegacyImportException> { LegacyImportPackageReader.readValidated(corrupt) }.code,
        )
    }

    private fun packageFixture(
        extra: Boolean = false,
        tamperContent: Boolean = false,
        omitFile: String? = null,
        extraEntryName: String? = null,
        formatVersion: Int = 1,
        zoneId: String = "America/La_Paz",
    ) = Files.createTempFile("legacy-import", ".zip").also { path ->
        val row = LegacySourceRow("fixture.xlsx", "a".repeat(64), 1, "1900", "Sesion1", 0, 2, null, emptyList(), "legacy-xlsx:${"a".repeat(64)}:0:2")
        val rows = LegacyImportJson.encodeToString(row) + "\n"
        val issues = ""
        val payloads = linkedMapOf<String, ByteArray>()
        LegacyImportPackageReader::class.java.getDeclaredField("requiredFiles").apply { isAccessible = true }.get(null).let {
            @Suppress("UNCHECKED_CAST")
            (it as Set<String>).sorted().forEach { name ->
                payloads[name] = when (name) {
                    "source/source_rows.jsonl" -> rows.toByteArray()
                    "analysis/issues.jsonl" -> issues.toByteArray()
                    else -> "{}\n".toByteArray()
                }
            }
        }
        val descriptors = payloads.map { (name, bytes) ->
            LegacyImportFileDescriptor(
                relativePath = name,
                mediaType = "application/json",
                byteSize = bytes.size.toLong(),
                sha256 = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
                recordCount = if (name.endsWith("source_rows.jsonl")) 1 else if (name.endsWith("issues.jsonl")) 0 else null,
                required = true,
            )
        }
        val manifest = LegacyImportManifest(
            LEGACY_IMPORT_FORMAT_NAME,
            formatVersion,
            "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            "2026-08-03T00:00:00Z",
            "fixture.xlsx",
            "a".repeat(64),
            1,
            "1900",
            1,
            1,
            1,
            "diario-meditacion-fdx",
            1,
            "0.1.0",
            zoneId,
            descriptors,
        )
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            fun entry(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            entry("manifest.json", LegacyImportJson.encodeToString(manifest).toByteArray())
            payloads.forEach { (name, bytes) ->
                if (name != omitFile) {
                    val actual = if (tamperContent && name == "analysis/summary.json") """{"tampered":true}""" .toByteArray() else bytes
                    entry(name, actual)
                }
            }
            if (extra) entry("unexpected.txt", byteArrayOf())
            if (extraEntryName != null) entry(extraEntryName, byteArrayOf(1))
        }
    }
}
