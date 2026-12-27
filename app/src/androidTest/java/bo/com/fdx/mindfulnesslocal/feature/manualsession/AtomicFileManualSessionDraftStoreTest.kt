package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

class AtomicFileManualSessionDraftStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = AtomicFileManualSessionDraftStore(context)
    private val draftFile = File(context.noBackupFilesDir, AtomicFileManualSessionDraftStore.DRAFT_FILE_NAME)

    @Before
    fun setUp() {
        store.clear()
    }

    @After
    fun tearDown() {
        store.clear()
    }

    @Test
    fun storesDraftInsideNoBackupFilesDirSeparateFromContinuityPrefsAndClearsCleanly() {
        val draft = ManualSessionDraft(
            draftVersion = ManualSessionDraft.CURRENT_VERSION,
            updatedAtEpochMs = 123_456L,
            selectedDate = "2026-08-01",
            timeMode = ManualSessionTimeMode.DATE_ONLY.name,
            durationMinutes = "15",
            note = "Prueba instrumentada sintética",
        )

        store.save(draft)

        assertTrue(draftFile.isFile)
        assertEquals(draft, store.read())
        val continuityPrefs = context.getSharedPreferences("ancla_continuity_state", Context.MODE_PRIVATE)
        assertFalse(continuityPrefs.all.values.any { it.toString().contains("Prueba instrumentada sintética") })

        store.clear()
        assertFalse(draftFile.exists())
        assertNull(store.read())
    }
}
