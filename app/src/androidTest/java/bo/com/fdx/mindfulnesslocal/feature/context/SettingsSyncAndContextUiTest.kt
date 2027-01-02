package bo.com.fdx.mindfulnesslocal.feature.context

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.feature.manualsession.AdaptiveUxPreferences
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionPresentationMode
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionScreen
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ManualSessionUiState
import bo.com.fdx.mindfulnesslocal.feature.manualsession.TechniqueCatalogUiState
import bo.com.fdx.mindfulnesslocal.feature.settings.SettingsScreen
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncAccountUiState
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsSyncAndContextUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreenRendersSignedOutFormAndWifiToggleWhenSignedIn() {
        var enteredEmail = ""
        var submittedAuth = false
        var wifiToggledTo: Boolean? = null
        var openedProjectContext = false

        composeRule.setContent {
            AnclaTheme {
                SettingsScreen(
                    syncState = SyncAccountUiState(
                        status = SyncStatusSnapshot(
                            isConfigured = true,
                            authState = SyncAuthState.SignedOut,
                            connectionState = SyncConnectionState.SIGNED_OUT,
                        ),
                        email = "practica@example.com",
                        password = "synthetic-password",
                    ),
                    manualState = ManualSessionUiState(
                        selectedDate = LocalDate.of(2026, 9, 1),
                        adaptivePreferences = AdaptiveUxPreferences(suggestionsEnabled = true),
                        isLoading = false,
                    ),
                    catalogState = TechniqueCatalogUiState(isLoading = false),
                    autoBackupEnabled = false,
                    onEmailChanged = { enteredEmail = it },
                    onPasswordChanged = {},
                    onAuthModeSelected = {},
                    onSubmitAuth = { submittedAuth = true },
                    onWifiOnlyToggled = { wifiToggledTo = it },
                    onSyncNowClicked = {},
                    onSignOutClicked = {},
                    onDismissSyncMessages = {},
                    onOpenCustomizeRegistration = {},
                    onDismissCustomizeRegistration = {},
                    onSuggestionsEnabledChanged = {},
                    onFavoriteTechniqueSelected = {},
                    onFavoriteDurationSelected = {},
                    onToggleFavoriteObservation = {},
                    onResetPersonalization = {},
                    onManualMessageConsumed = {},
                    onManageTechniques = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechnique = {},
                    onRenameTechnique = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                    onCatalogMessageConsumed = {},
                    onOpenPracticeGuide = {},
                    onOpenTrash = {},
                    onOpenBackup = {},
                    onOpenProtection = {},
                    onOpenImportHistory = {},
                    onOpenProjectContext = { openedProjectContext = true },
                )
            }
        }

        composeRule.onNodeWithTag("sync-account-card").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-email-field").performTextInput("extra")
        composeRule.onNodeWithTag("sync-submit-auth-button").performClick()
        assertTrue(enteredEmail.isNotEmpty())
        assertTrue(submittedAuth)

        composeRule.onNodeWithTag("open-project-context-button").performScrollTo().performClick()
        assertTrue(openedProjectContext)
        composeRule.onNodeWithTag("settings-privacy-card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-share-card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsScreenSignedInExposesWifiOnlySwitchAndSyncNow() {
        var wifiToggledTo: Boolean? = null
        var syncedNow = false
        var signedOut = false

        composeRule.setContent {
            AnclaTheme {
                SettingsScreen(
                    syncState = SyncAccountUiState(
                        status = SyncStatusSnapshot(
                            isConfigured = true,
                            authState = SyncAuthState.SignedIn("uid-synthetic", "practica@example.com"),
                            networkPolicy = SyncNetworkPolicy.WIFI_ONLY,
                            connectionState = SyncConnectionState.WAITING_FOR_WIFI,
                            pendingOutboxCount = 3,
                        ),
                    ),
                    manualState = ManualSessionUiState(
                        selectedDate = LocalDate.of(2026, 9, 1),
                        isLoading = false,
                    ),
                    catalogState = TechniqueCatalogUiState(isLoading = false),
                    autoBackupEnabled = true,
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onAuthModeSelected = {},
                    onSubmitAuth = {},
                    onWifiOnlyToggled = { wifiToggledTo = it },
                    onSyncNowClicked = { syncedNow = true },
                    onSignOutClicked = { signedOut = true },
                    onDismissSyncMessages = {},
                    onOpenCustomizeRegistration = {},
                    onDismissCustomizeRegistration = {},
                    onSuggestionsEnabledChanged = {},
                    onFavoriteTechniqueSelected = {},
                    onFavoriteDurationSelected = {},
                    onToggleFavoriteObservation = {},
                    onResetPersonalization = {},
                    onManualMessageConsumed = {},
                    onManageTechniques = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechnique = {},
                    onRenameTechnique = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                    onCatalogMessageConsumed = {},
                    onOpenPracticeGuide = {},
                    onOpenTrash = {},
                    onOpenBackup = {},
                    onOpenProtection = {},
                    onOpenImportHistory = {},
                    onOpenProjectContext = {},
                )
            }
        }

        composeRule.onNodeWithText("Cuenta conectada: practica@example.com").assertIsDisplayed()
        composeRule.onNodeWithText("Pendientes por subir: 3 cambios").assertIsDisplayed()
        composeRule.onNodeWithTag("sync-wifi-only-switch").performClick()
        composeRule.onNodeWithTag("sync-now-button").performClick()
        composeRule.onNodeWithTag("sync-sign-out-button").performClick()

        assertEquals(false, wifiToggledTo)
        assertTrue(syncedNow)
        assertTrue(signedOut)

        composeRule.onNodeWithTag("settings-release-migration-card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-migration-backup-button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun projectContextScreenNavigatesBetweenDiagramLedgerAndHandoffTabs() {
        composeRule.setContent {
            AnclaTheme {
                ProjectContextScreen(
                    state = ProjectContextUiState(
                        activeSessionsCount = 14,
                        trashedSessionsCount = 1,
                        totalTechniquesCount = 6,
                        customTechniquesCount = 1,
                        syncStatus = SyncStatusSnapshot(
                            isConfigured = true,
                            authState = SyncAuthState.SignedIn("u", "user@example.com"),
                            connectionState = SyncConnectionState.REALTIME_ACTIVE,
                            pendingOutboxCount = 0,
                            realtimeConnected = true,
                        ),
                        autoBackupEnabled = true,
                    ),
                    onNavigateBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("living-architecture-canvas").assertIsDisplayed()
        composeRule.onNodeWithText("14").assertIsDisplayed()

        composeRule.onNodeWithTag("context-tab-ledger").performClick()
        composeRule.onNodeWithText("Aciertos").performClick()
        assertTrue(
            composeRule.onAllNodesWithText("ACIERTO").fetchSemanticsNodes().isNotEmpty(),
            "Debían mostrarse tarjetas con etiqueta ACIERTO.",
        )

        composeRule.onNodeWithTag("context-tab-handoff").performClick()
        composeRule.onNodeWithText("Continuidad para cualquier ADE").assertIsDisplayed()
        composeRule.onNodeWithText("Data Safety Gate (15/15 activo)").assertIsDisplayed()
    }

    @Test
    fun sereneHomeOnlyModeShowsSyncPillAndOpenRegisterButtonWithoutFullForm() {
        var registerClicked = false
        var syncPillClicked = false

        composeRule.setContent {
            AnclaTheme {
                ManualSessionScreen(
                    state = ManualSessionUiState(
                        selectedDate = LocalDate.of(2026, 9, 1),
                        isLoading = false,
                    ),
                    techniqueCatalogState = TechniqueCatalogUiState(isLoading = false),
                    onDateChanged = {},
                    onDurationChanged = {},
                    onTechniqueChanged = {},
                    onNoteChanged = {},
                    onSaveClicked = {},
                    onMessageConsumed = {},
                    onCatalogMessageConsumed = {},
                    onManageTechniquesClicked = {},
                    onCloseTechniqueManagement = {},
                    onRetryTechniqueSeed = {},
                    onAddTechniqueClicked = {},
                    onRenameTechniqueClicked = {},
                    onSetTechniqueActive = { _, _ -> },
                    onCloseTechniqueEditor = {},
                    onTechniqueEditorNameChanged = {},
                    onSaveTechniqueEditor = {},
                    presentationMode = ManualSessionPresentationMode.HOME_ONLY,
                    syncStatus = SyncStatusSnapshot(
                        isConfigured = true,
                        authState = SyncAuthState.SignedIn("u", "user@example.com"),
                        connectionState = SyncConnectionState.REALTIME_ACTIVE,
                        realtimeConnected = true,
                    ),
                    onOpenRegisterSession = { registerClicked = true },
                    onOpenSyncSettings = { syncPillClicked = true },
                )
            }
        }

        composeRule.onNodeWithTag("home-sync-status-pill").performClick()
        composeRule.onNodeWithTag("open-register-session-button").performClick()
        composeRule.onNodeWithTag("save-session-button").assertDoesNotExist()

        assertTrue(syncPillClicked)
        assertTrue(registerClicked)
    }
}
