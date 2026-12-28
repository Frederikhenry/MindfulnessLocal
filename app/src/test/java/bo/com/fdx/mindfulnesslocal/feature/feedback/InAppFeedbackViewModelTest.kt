package bo.com.fdx.mindfulnesslocal.feature.feedback

import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MainDispatcherRule
import bo.com.fdx.mindfulnesslocal.navigation.AnclaDestination
import bo.com.fdx.mindfulnesslocal.navigation.SessionDetailOrigin
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class InAppFeedbackViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId = ZoneId.of("America/La_Paz")
    private var now = Instant.parse("2026-12-28T14:00:00Z")

    @Test
    fun routeCatalogCapturesDistinctWhereAndTargetModulesAcrossAllDestinations() {
        val (homeCtx, homeAreas) = InAppFeedbackRouteCatalog.resolve(
            destination = AnclaDestination.Home,
            triggerMethod = "Botón flotante global en pantalla",
            appVersion = "0.1.0",
            schemaVersion = 3,
            syncConnectionLabel = "REALTIME_ACTIVE",
            activeSessionsCount = 12,
        )
        assertEquals("HOME", homeCtx.screenKey)
        assertEquals("Inicio", homeCtx.screenTitle)
        assertTrue(homeCtx.suggestedTargetModules.any { it.contains("ManualSessionScreen") })
        assertTrue(homeAreas.contains("Racha y Escudos"))

        val (insightsCtx, _) = InAppFeedbackRouteCatalog.resolve(
            destination = AnclaDestination.Insights,
            triggerMethod = "Botón flotante global en pantalla",
            appVersion = "0.1.0",
            schemaVersion = 3,
            syncConnectionLabel = "WIFI_ONLY",
            activeSessionsCount = 12,
        )
        assertEquals("INSIGHTS", insightsCtx.screenKey)
        assertTrue(insightsCtx.suggestedTargetModules.any { it.contains("PracticeInsightsScreen") })

        val (detailCtx, _) = InAppFeedbackRouteCatalog.resolve(
            destination = AnclaDestination.SessionDetail("abcd-1234", SessionDetailOrigin.HISTORY),
            triggerMethod = "Botón flotante global en pantalla",
            appVersion = "0.1.0",
            schemaVersion = 3,
            syncConnectionLabel = "OFFLINE",
            activeSessionsCount = 12,
        )
        assertEquals("SESSION_DETAIL", detailCtx.screenKey)
        assertTrue(detailCtx.routeDetail.contains("Historial"))

        val (historyCtx, _) = InAppFeedbackRouteCatalog.resolve(
            destination = AnclaDestination.History(HistorySourceFilter.LEGACY_IMPORT),
            triggerMethod = "Tarjeta en Ajustes",
            appVersion = "0.1.0",
            schemaVersion = 3,
            syncConnectionLabel = "OFFLINE",
            activeSessionsCount = 12,
        )
        assertEquals("HISTORY", historyCtx.screenKey)
        assertTrue(historyCtx.routeDetail.contains("LEGACY_IMPORT"))
    }

    @Test
    fun savesMultipleUnlimitedTextNotesPersistsJsonAndMarkdownAndSupportsAdeTriage() =
        runTest(mainDispatcherRule.dispatcher) {
            val tempDir = Files.createTempDirectory("ancla-feedback-test").toFile()
            try {
                val jsonFile = File(tempDir, AtomicFileInAppFeedbackStore.JSON_FILE_NAME)
                val mdFile = File(tempDir, AtomicFileInAppFeedbackStore.MARKDOWN_FILE_NAME)
                val store = AtomicFileInAppFeedbackStore(jsonFile = jsonFile, markdownMirrorFile = mdFile)
                var idSeq = 0
                val vm = InAppFeedbackViewModel(
                    store = store,
                    timeProvider = TimeProvider { now },
                    zoneId = zoneId,
                    idGenerator = { "fb-${++idSeq}" },
                    workDispatcher = mainDispatcherRule.dispatcher,
                )
                advanceUntilIdle()

                val longEssay = buildString {
                    repeat(120) { idx ->
                        append("Párrafo $idx detallando por qué falta un resumen semanal más grande y claro en Inicio. ")
                    }
                }
                assertTrue(longEssay.length > 5000)

                val (homeCtx, homeAreas) = InAppFeedbackRouteCatalog.resolve(
                    destination = AnclaDestination.Home,
                    triggerMethod = "Botón flotante global en pantalla",
                    appVersion = "0.1.0",
                    schemaVersion = 3,
                    syncConnectionLabel = "REALTIME_ACTIVE",
                    activeSessionsCount = 15,
                )
                vm.openComposer(context = homeCtx, suggestedFocusAreas = homeAreas)
                vm.onKindSelected(FeedbackKind.MISSING)
                vm.onFocusAreaChanged("Racha y Escudos")
                vm.onTextChanged(longEssay)
                vm.saveFeedback(keepOpenForAnother = true)
                advanceUntilIdle()

                assertTrue(vm.uiState.value.isComposerOpen)
                assertEquals("", vm.uiState.value.composerText)

                // Add a second separate note from Insights while keeping first intact
                val (insightsCtx, insightsAreas) = InAppFeedbackRouteCatalog.resolve(
                    destination = AnclaDestination.Insights,
                    triggerMethod = "Pestaña Feedback en Contexto Multi-ADE",
                    appVersion = "0.1.0",
                    schemaVersion = 3,
                    syncConnectionLabel = "REALTIME_ACTIVE",
                    activeSessionsCount = 15,
                )
                vm.openComposer(context = insightsCtx, suggestedFocusAreas = insightsAreas)
                vm.onKindSelected(FeedbackKind.EXCESS)
                vm.onFocusAreaChanged("Heatmap 16 semanas")
                vm.onTextChanged("Sobra texto explicativo largo encima del mapa; dejar solo una línea breve.")
                vm.saveFeedback(keepOpenForAnother = false)
                advanceUntilIdle()

                assertFalse(vm.uiState.value.isComposerOpen)
                assertEquals(2, vm.uiState.value.entries.size)
                assertEquals(2, vm.uiState.value.openCount)

                // Both JSON and human/ADE Markdown mirror persisted with full unlimited text
                val reloaded = store.readEntries()
                assertEquals(2, reloaded.size)
                val firstSaved = reloaded.first { it.id == "fb-1" }
                assertEquals(longEssay.trimEnd(), firstSaved.bodyText)
                assertEquals(FeedbackKind.MISSING, firstSaved.kind)
                assertEquals("HOME", firstSaved.captureContext.screenKey)
                assertEquals("Racha y Escudos", firstSaved.captureContext.focusArea)

                val markdown = mdFile.readText()
                assertTrue(markdown.contains("# Ancla In-App Feedback Backlog (Multi-ADE Discovery)"))
                assertTrue(markdown.contains("PracticeInsightsScreen"))
                assertTrue(markdown.contains("Racha y Escudos"))

                // Triage and escalation note flow
                vm.updateEntryStatus("fb-1", FeedbackStatus.REVIEWED)
                vm.updateEscalationNote("fb-1", "Mover tarjeta debajo del KPI principal en v0.2")
                advanceUntilIdle()

                val updated = store.readEntries().first { it.id == "fb-1" }
                assertEquals(FeedbackStatus.REVIEWED, updated.status)
                assertEquals("Mover tarjeta debajo del KPI principal en v0.2", updated.escalationNote)
                assertNotNull(vm.formatMarkdownForAde())

                vm.onStatusFilterChanged(FeedbackStatus.REVIEWED)
                assertEquals(1, vm.uiState.value.filteredEntries.size)
                vm.onStatusFilterChanged(null)

                vm.deleteEntry("fb-2")
                advanceUntilIdle()
                assertEquals(1, store.readEntries().size)
            } finally {
                tempDir.deleteRecursively()
            }
        }
}
