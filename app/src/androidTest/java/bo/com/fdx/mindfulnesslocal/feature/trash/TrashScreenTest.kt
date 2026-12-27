package bo.com.fdx.mindfulnesslocal.feature.trash

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrashScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")

    @Test
    fun showsEmptyTrashState() {
        setScreen(state = TrashUiState(isLoading = false))

        composeRule.onNodeWithText("Papelera").assertExists()
        composeRule.onNodeWithText("La papelera está vacía.").assertExists()
    }

    @Test
    fun restoreAndPurgeActionsAreWired() {
        var restoredId: MeditationSessionId? = null
        var purgeId: MeditationSessionId? = null
        setScreen(
            state = baseState(),
            onRestoreClicked = { restoredId = it },
            onPurgeClicked = { purgeId = it },
        )

        composeRule.onNodeWithContentDescription("Restaurar sesión del 01/08/2026").performClick()
        composeRule.onNodeWithContentDescription("Eliminar definitivamente sesión del 01/08/2026").performClick()

        assertEquals(sessionId, restoredId)
        assertEquals(sessionId, purgeId)
    }

    @Test
    fun purgeConfirmationRequiresExplicitConfirm() {
        var confirmed = false
        setScreen(
            state = baseState().copy(purgeConfirmationId = sessionId),
            onConfirmPurge = { confirmed = true },
        )

        composeRule.onNodeWithText("¿Eliminar esta sesión definitivamente?").assertExists()
        composeRule.onAllNodesWithText("Eliminar definitivamente")[1].performClick()

        assertTrue(confirmed)
    }

    private fun setScreen(
        state: TrashUiState,
        onRestoreClicked: (MeditationSessionId) -> Unit = {},
        onPurgeClicked: (MeditationSessionId) -> Unit = {},
        onConfirmPurge: () -> Unit = {},
    ) {
        composeRule.setContent {
            AnclaTheme {
                TrashScreen(
                    state = state,
                    onBackClicked = {},
                    onRestoreClicked = onRestoreClicked,
                    onPurgeClicked = onPurgeClicked,
                    onDismissPurge = {},
                    onConfirmPurge = onConfirmPurge,
                    onMessageConsumed = {},
                )
            }
        }
    }

    private fun baseState(): TrashUiState =
        TrashUiState(
            items = listOf(
                TrashSessionUiModel(
                    id = sessionId,
                    dateText = "01/08/2026",
                    durationText = "10 min",
                    techniqueText = "Respiración sintética",
                    notePreview = "Nota sintética D3",
                ),
            ),
            isLoading = false,
        )
}
