package bo.com.fdx.mindfulnesslocal.feature.history

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionHistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sessionId = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    private val techniqueId = CatalogItemId("11111111-1111-4111-8111-111111111111")
    private val inactiveTechniqueId = CatalogItemId("22222222-2222-4222-8222-222222222222")

    @Test
    fun showsTitleFiltersCountAndRows() {
        setScreen()

        composeRule.onNodeWithText("Historial").assertExists()
        composeRule.onNodeWithText("Buscar en notas").assertExists()
        composeRule.onNodeWithText("Filtros").assertExists()
        composeRule.onNodeWithText("Desde").assertExists()
        composeRule.onNodeWithText("Hasta").assertExists()
        composeRule.onNodeWithText("Tecnica").assertExists()
        composeRule.onNodeWithText("1 sesion").assertExists()
        composeRule.onNodeWithText("01/08/2026").assertExists()
        composeRule.onNodeWithText("10 min").assertExists()
        composeRule.onNodeWithText("Respiracion sintetica").assertExists()
        composeRule.onNodeWithText("Nota sintetica D4").assertExists()
    }

    @Test
    fun exposesAccessibleDateTechniqueAndRowControls() {
        setScreen(
            state = baseState().copy(
                fromDate = LocalDate.parse("2026-08-01"),
                selectedTechniqueLabel = "Respiracion sintetica",
                selectedTechniqueFilter = HistoryTechniqueFilter.Technique(techniqueId),
            ),
        )

        composeRule.onNodeWithContentDescription("Desde 01/08/2026").assertExists()
        composeRule.onNodeWithContentDescription("Tecnica: Respiracion sintetica").assertExists()
        composeRule.onNodeWithContentDescription("Abrir sesion del 01/08/2026").assertExists()
    }

    @Test
    fun callbacksAreWiredForBackSearchTechniqueClearAndRowClick() {
        var backClicked = false
        var selectedTechnique: HistoryTechniqueFilter? = null
        var clearedFilters = false
        var openedSession: MeditationSessionId? = null
        setScreen(
            state = baseState().copy(
                hasActiveFilters = true,
                techniqueOptions = techniqueOptions(),
            ),
            onBackClicked = { backClicked = true },
            onTechniqueFilterChanged = { selectedTechnique = it },
            onClearFilters = { clearedFilters = true },
            onSessionClicked = { openedSession = it },
        )

        composeRule.onNodeWithText("Volver").performClick()
        composeRule.onNodeWithContentDescription("Tecnica: Todas").performClick()
        composeRule.onNodeWithText("Tecnica antigua - Inactiva").performClick()
        composeRule.onNodeWithText("Limpiar filtros").performClick()
        composeRule.onNodeWithContentDescription("Abrir sesion del 01/08/2026").performClick()

        assertTrue(backClicked)
        assertEquals(HistoryTechniqueFilter.Technique(inactiveTechniqueId), selectedTechnique)
        assertTrue(clearedFilters)
        assertEquals(sessionId, openedSession)
    }

    @Test
    fun showsLoadingState() {
        setScreen(state = SessionHistoryUiState(isLoading = true))

        composeRule.onNodeWithText("Cargando historial...").assertExists()
    }

    @Test
    fun showsLoadErrorState() {
        setScreen(state = SessionHistoryUiState(isLoading = false, loadError = "No se pudo cargar el historial."))

        composeRule.onNodeWithText("No se pudo cargar el historial.").assertExists()
    }

    @Test
    fun showsTechniqueErrorAndEmptyState() {
        setScreen(
            state = SessionHistoryUiState(
                isLoading = false,
                techniqueLoadError = "No se pudieron cargar las tecnicas.",
                isTotalEmpty = true,
            ),
        )
        composeRule.onNodeWithText("No se pudieron cargar las tecnicas.").assertExists()
        composeRule.onNodeWithText("Aun no registraste sesiones.").assertExists()
        composeRule.onNodeWithText("Volver al inicio").assertExists()
    }

    @Test
    fun showsNoMatchesState() {
        setScreen(
            state = SessionHistoryUiState(
                isLoading = false,
                hasActiveFilters = true,
                isNoMatches = true,
            ),
        )
        composeRule.onNodeWithText("No hay sesiones que coincidan con los filtros.").assertExists()
    }

    @Test
    fun showsInvalidRangeState() {
        setScreen(
            state = SessionHistoryUiState(
                isLoading = false,
                filterError = "La fecha inicial no puede ser posterior a la fecha final.",
            ),
        )
        composeRule.onNodeWithText("La fecha inicial no puede ser posterior a la fecha final.").assertExists()
    }

    @Test
    fun clearButtonsAreDisabledWithoutSelectedFilters() {
        setScreen()

        composeRule.onAllNodesWithText("Borrar")[0].assertIsNotEnabled()
        composeRule.onAllNodesWithText("Borrar")[1].assertIsNotEnabled()
        composeRule.onAllNodesWithText("Borrar")[2].assertIsNotEnabled()
    }

    @Test
    fun clearButtonsAreEnabledWithSelectedFilters() {
        setScreen(
            state = baseState().copy(
                fromDate = LocalDate.parse("2026-08-01"),
                toDate = LocalDate.parse("2026-08-02"),
                selectedTechniqueLabel = "Respiracion sintetica",
            ),
        )
        composeRule.onAllNodesWithText("Borrar")[0].assertIsEnabled()
        composeRule.onAllNodesWithText("Borrar")[1].assertIsEnabled()
        composeRule.onAllNodesWithText("Borrar")[2].assertIsEnabled()
    }

    @Test
    fun techniqueMenuShowsAllUnspecifiedActiveAndInactiveOptions() {
        setScreen(state = baseState().copy(techniqueOptions = techniqueOptions()))

        composeRule.onNodeWithContentDescription("Tecnica: Todas").performClick()

        composeRule.onAllNodesWithText("Todas").assertCountEquals(2)
        composeRule.onNodeWithText("Sin especificar").assertExists()
        composeRule.onAllNodesWithText("Respiracion sintetica").assertCountEquals(2)
        composeRule.onNodeWithText("Tecnica antigua - Inactiva").assertExists()
    }

    @Test
    fun rendersLightMode() {
        setScreen(darkTheme = false)

        composeRule.onNodeWithText("Historial").assertExists()
    }

    @Test
    fun rendersDarkMode() {
        setScreen(darkTheme = true)

        composeRule.onNodeWithText("Historial").assertExists()
    }

    @Test
    fun showsOriginChipsAndImportedBadgeAndFiresSourceFilterCallback() {
        var selectedSource: HistorySourceFilter? = null
        setScreen(
            state = baseState().copy(
                selectedSourceFilter = HistorySourceFilter.LEGACY_IMPORT,
                items = listOf(
                    SessionHistoryUiModel(
                        id = sessionId,
                        dateText = "01/08/2026",
                        durationText = "10 min",
                        techniqueText = "Respiracion sintetica",
                        notePreview = "Nota importada",
                        sourceBadge = "Importada",
                    ),
                ),
            ),
            onSourceFilterChanged = { selectedSource = it },
        )

        composeRule.onNodeWithText("Origen").performScrollTo().assertExists()
        composeRule.onNodeWithText("Importada").performScrollTo().assertExists()
        composeRule.onNodeWithText("Manuales").performScrollTo().performClick()
        assertEquals(HistorySourceFilter.MANUAL, selectedSource)
        composeRule.onNodeWithText("Importadas").performScrollTo().performClick()
        assertEquals(HistorySourceFilter.LEGACY_IMPORT, selectedSource)
    }

    private fun setScreen(
        state: SessionHistoryUiState = baseState(),
        darkTheme: Boolean = false,
        onBackClicked: () -> Unit = {},
        onQueryChanged: (String) -> Unit = {},
        onTechniqueFilterChanged: (HistoryTechniqueFilter) -> Unit = {},
        onSourceFilterChanged: (HistorySourceFilter) -> Unit = {},
        onClearFilters: () -> Unit = {},
        onSessionClicked: (MeditationSessionId) -> Unit = {},
    ) {
        composeRule.setContent {
            AnclaTheme(darkTheme = darkTheme) {
                SessionHistoryScreen(
                    state = state,
                    onBackClicked = onBackClicked,
                    onQueryChanged = onQueryChanged,
                    onFromDateChanged = {},
                    onToDateChanged = {},
                    onTechniqueFilterChanged = onTechniqueFilterChanged,
                    onSourceFilterChanged = onSourceFilterChanged,
                    onClearQuery = {},
                    onClearFromDate = {},
                    onClearToDate = {},
                    onClearTechnique = {},
                    onClearFilters = onClearFilters,
                    onMessageConsumed = {},
                    onSessionClicked = onSessionClicked,
                )
            }
        }
    }

    private fun baseState(): SessionHistoryUiState =
        SessionHistoryUiState(
            items = listOf(
                SessionHistoryUiModel(
                    id = sessionId,
                    dateText = "01/08/2026",
                    durationText = "10 min",
                    techniqueText = "Respiracion sintetica",
                    notePreview = "Nota sintetica D4",
                ),
            ),
            resultCountText = "1 sesion",
            isLoading = false,
        )

    private fun techniqueOptions(): List<SessionHistoryTechniqueOption> =
        listOf(
            SessionHistoryTechniqueOption(HistoryTechniqueFilter.All, "Todas"),
            SessionHistoryTechniqueOption(HistoryTechniqueFilter.Unspecified, "Sin especificar"),
            SessionHistoryTechniqueOption(HistoryTechniqueFilter.Technique(techniqueId), "Respiracion sintetica"),
            SessionHistoryTechniqueOption(HistoryTechniqueFilter.Technique(inactiveTechniqueId), "Tecnica antigua - Inactiva"),
        )
}
