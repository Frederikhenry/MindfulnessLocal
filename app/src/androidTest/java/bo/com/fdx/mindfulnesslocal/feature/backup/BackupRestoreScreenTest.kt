package bo.com.fdx.mindfulnesslocal.feature.backup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupCountsV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupDataV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupManifestV1
import bo.com.fdx.mindfulnesslocal.backup.PortableBackupPreview
import org.junit.Rule
import org.junit.Test

class BackupRestoreScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exposesBackupActionsAndPrivacyWarning() {
        var createClicked = false
        var selectClicked = false
        composeRule.setContent {
            BackupRestoreScreen(
                state = BackupRestoreUiState(),
                onCreateBackup = { createClicked = true },
                onSelectBackup = { selectClicked = true },
            )
        }
        composeRule.onNodeWithText("Copias de seguridad").assertIsDisplayed()
        composeRule.onNodeWithTag("create-backup").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("select-backup").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Las copias D7 no están cifradas. Guárdalas en un lugar seguro.").assertIsDisplayed()
        assert(createClicked)
        assert(selectClicked)
    }

    @Test
    fun showsSafeCountOnlyPreviewAndRestoreAction() {
        val counts = PortableBackupCountsV1(2, 3, 4, 5, 6, 7)
        val preview = PortableBackupPreview(
            manifest = PortableBackupManifestV1(
                formatName = "Ancla Portable Backup",
                backupFormatVersion = 1,
                exportId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                createdAt = "2026-08-02T12:00:00Z",
                exportZoneId = "America/La_Paz",
                sourceApplicationId = "bo.com.fdx.mindfulnesslocal",
                appVersionName = "0.1.0",
                appVersionCode = 1,
                dataContractVersion = "1.0.0",
                roomSchemaVersion = 1,
                roomSchemaSha256 = "hash",
                canonicalEncoding = "UTF-8 JSONL LF; CSV UTF-8 BOM CRLF",
                counts = counts,
                sessionSummary = bo.com.fdx.mindfulnesslocal.backup.PortableBackupSessionSummaryV1(2, 0, 1, 1),
                files = emptyList(),
            ),
            data = PortableBackupDataV1(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
            totalByteSize = 10,
            archiveSha256 = "hash",
        )
        composeRule.setContent {
            BackupRestoreScreen(
                state = BackupRestoreUiState(
                    phase = BackupRestorePhase.RESTORE_PREVIEW,
                    preview = preview,
                    currentCounts = PortableBackupCountsV1(1, 0, 0, 1, 0, 0),
                ),
            )
        }
        composeRule.onNodeWithText("Copia válida").assertIsDisplayed()
        composeRule.onNodeWithText("Sesiones: 2").assertIsDisplayed()
        composeRule.onNodeWithText("La restauración reemplazará todos los datos actuales de Ancla. Antes se creará una copia de seguridad de los datos actuales.").assertExists()
        composeRule.onNodeWithTag("restore-action").assertExists()
    }

    @Test
    fun exposesImportHistoryEntryButton() {
        var importClicked = false
        composeRule.setContent {
            BackupRestoreScreen(
                state = BackupRestoreUiState(phase = BackupRestorePhase.IDLE),
                onImportHistoryClicked = { importClicked = true },
            )
        }
        composeRule.onNodeWithTag("open-legacy-import").assertIsDisplayed().performClick()
        assert(importClicked)
    }
}
