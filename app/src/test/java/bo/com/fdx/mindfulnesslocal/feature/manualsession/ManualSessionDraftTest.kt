package bo.com.fdx.mindfulnesslocal.feature.manualsession

import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ManualSessionDraftTest {

    private val today = LocalDate.parse("2026-08-01")

    @Test
    fun codecRoundTripsAllDraftFieldsCleanly() {
        val draft = ManualSessionDraft(
            draftVersion = ManualSessionDraft.CURRENT_VERSION,
            updatedAtEpochMs = 1_785_672_000_000L,
            selectedDate = "2026-07-31",
            timeMode = ManualSessionTimeMode.CHOOSE_DATE_TIME.name,
            startTime = "07:15",
            durationMinutes = "18",
            selectedTechniqueId = "system.technique.breath_awareness",
            selectedObservationIds = listOf("obs-1", "obs-2"),
            observationRawTextById = mapOf("obs-1" to "Suave y pareja"),
            note = "Respiracion tranquila",
            gratitudeText = "Agradecido por el silencio",
            formEntryMode = FormEntryMode.DETAILED.name,
            isReflectionExpanded = true,
            isBeforeSectionExpanded = true,
            isDuringSectionExpanded = false,
            isAfterSectionExpanded = true,
        )

        val encoded = ManualSessionDraftCodec.encode(draft)
        val decoded = ManualSessionDraftCodec.decodeOrNull(encoded)

        assertEquals(draft, decoded)
    }

    @Test
    fun codecReturnsNullForCorruptJsonMissingFieldsOrUnsupportedVersion() {
        assertNull(ManualSessionDraftCodec.decodeOrNull(""))
        assertNull(ManualSessionDraftCodec.decodeOrNull("{broken"))
        assertNull(
            ManualSessionDraftCodec.decodeOrNull(
                """{"draftVersion":99,"selectedDate":"2026-08-01","timeMode":"DATE_ONLY","formEntryMode":"QUICK"}""",
            ),
        )
        assertNull(
            ManualSessionDraftCodec.decodeOrNull(
                """{"draftVersion":1,"selectedDate":"not-a-date","timeMode":"DATE_ONLY","formEntryMode":"QUICK"}""",
            ),
        )
        assertNull(
            ManualSessionDraftCodec.decodeOrNull(
                """{"draftVersion":1,"selectedDate":"2026-08-01","timeMode":"UNKNOWN","formEntryMode":"QUICK"}""",
            ),
        )
    }

    @Test
    fun hasMeaningfulContentRejectsBlankDefaultFormAndAcceptsAnyEdit() {
        val emptyToday = ManualSessionDraft(selectedDate = today.toString())
        assertFalse(emptyToday.hasMeaningfulContent(today))

        assertTrue(emptyToday.copy(durationMinutes = "10").hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(selectedDate = today.minusDays(1).toString()).hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(selectedTechniqueId = "tech-1").hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(selectedObservationIds = listOf("obs-1")).hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(note = "Nota breve").hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(gratitudeText = "Gracias").hasMeaningfulContent(today))
        assertTrue(emptyToday.copy(startTime = "06:30").hasMeaningfulContent(today))
    }

    @Test
    fun atomicStoreSavesReadsAndClearsAndCleansCorruptFile() {
        val tempDir = createTempDirectory("ancla-draft-test").toFile()
        try {
            val file = File(tempDir, AtomicFileManualSessionDraftStore.DRAFT_FILE_NAME)
            val store = AtomicFileManualSessionDraftStore(file)

            assertNull(store.read())

            val draft = ManualSessionDraft(
                updatedAtEpochMs = 42_000L,
                selectedDate = today.toString(),
                durationMinutes = "15",
                note = "Borrador sintetico",
            )
            store.save(draft)

            assertTrue(file.isFile)
            assertFalse(File(tempDir, "${file.name}.tmp").exists())
            assertEquals(draft, store.read())

            store.clear()
            assertNull(store.read())
            assertFalse(file.exists())

            file.writeText("{corrupt json", StandardCharsets.UTF_8)
            assertNull(store.read())
            assertFalse(file.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
