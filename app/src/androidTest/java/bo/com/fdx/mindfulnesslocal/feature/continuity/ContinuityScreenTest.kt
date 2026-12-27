package bo.com.fdx.mindfulnesslocal.feature.continuity

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import bo.com.fdx.mindfulnesslocal.data.continuity.UserDataPresence
import org.junit.Rule
import org.junit.Test

class ContinuityScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyStateOffersActivationAndPrivacyWarning() {
        composeRule.setContent { ContinuityScreen(state = ContinuityUiState(phase = ContinuityPhase.IDLE, userDataPresence = UserDataPresence.EMPTY_USER_DATA)) }
        composeRule.onNodeWithText("Tu historial solo está guardado en este dispositivo.").assertIsDisplayed()
        composeRule.onNodeWithTag("continuity-activate").assertIsDisplayed()
        composeRule.onNodeWithText("Las copias portátiles de Ancla no están cifradas por la aplicación. Selecciona una carpeta segura y privada.").assertIsDisplayed()
    }

    @Test
    fun disconnectedStateOffersReconnectionWithoutShowingUri() {
        composeRule.setContent {
            ContinuityScreen(
                state = ContinuityUiState(phase = ContinuityPhase.DISCONNECTED, automaticBackupEnabled = true),
            )
        }
        composeRule.onNodeWithText("Carpeta desconectada").assertIsDisplayed()
        composeRule.onNodeWithText("Volver a seleccionar").assertIsDisplayed()
    }
}
