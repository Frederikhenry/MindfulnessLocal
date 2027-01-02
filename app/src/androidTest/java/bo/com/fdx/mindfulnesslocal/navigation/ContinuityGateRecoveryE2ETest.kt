package bo.com.fdx.mindfulnesslocal.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreScreen
import bo.com.fdx.mindfulnesslocal.feature.backup.BackupRestoreUiState
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityPhase
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityScreen
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityUiState
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class ContinuityGateRecoveryE2ETest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recoveryGateOpensProtectionBackupAndSyncLoginAndReturnsCleanly() {
        var startedEmpty = false
        composeRule.setContent {
            var mode by remember { mutableStateOf(GateRecoveryMode.NONE) }
            AnclaTheme {
                ContinuityGateRecoveryFlow(
                    mode = mode,
                    syncState = SyncAccountUiState(),
                    hasUserData = false,
                    onModeChanged = { next -> mode = next },
                    onRefreshGate = {},
                    onStartWithoutData = { startedEmpty = true },
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onAuthModeSelected = {},
                    onSubmitAuth = {},
                    onWifiOnlyToggled = {},
                    onSyncNowClicked = {},
                    onSignOutClicked = {},
                    onDismissSyncMessages = {},
                    protectionContent = {
                        ContinuityScreen(
                            state = ContinuityUiState(
                                phase = ContinuityPhase.IDLE,
                                userDataPresence = UserDataPresence.EMPTY_USER_DATA,
                            ),
                            recoveryGate = true,
                            onNavigateBack = { mode = GateRecoveryMode.NONE },
                            onOpenManualBackup = { mode = GateRecoveryMode.BACKUP },
                        )
                    },
                    backupContent = {
                        BackupRestoreScreen(
                            state = BackupRestoreUiState(),
                            onNavigateBack = { mode = GateRecoveryMode.PROTECTION },
                            onProtectionClicked = { mode = GateRecoveryMode.PROTECTION },
                        )
                    },
                    importHistoryContent = {},
                )
            }
        }

        composeRule.onNodeWithTag("continuity-recover").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Recuperar historial").assertIsDisplayed()
        composeRule.onNodeWithText("Seleccionar archivo de backup").assertIsDisplayed().performClick()

        composeRule.onNodeWithText("Copias de seguridad").assertIsDisplayed()
        composeRule.onNodeWithTag("select-backup").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Volver").performClick()
        composeRule.onNodeWithText("Protección de datos").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Volver").performClick()

        composeRule.onNodeWithTag("continuity-signin-sync").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("sync-account-card").assertIsDisplayed()
        composeRule.onNodeWithTag("gate-sync-back-button").performClick()

        composeRule.onNodeWithTag("continuity-start-empty").assertIsDisplayed().performClick()
        assertTrue(startedEmpty)
    }
}
