package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.content.Context
import android.net.Uri
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import bo.com.fdx.mindfulnesslocal.AnclaTheme
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportBatchSummary
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateAction
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_FORMAT_NAME
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportExecutionResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.legacyimport.ValidatedLegacyImportPackage
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.deleteIfExists
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Rule
import org.junit.Test

class LegacyImportScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val tempFiles = mutableListOf<Path>()

    @After
    fun cleanupScreenTempFiles() {
        tempFiles.forEach { runCatching { it.deleteIfExists() } }
        tempFiles.clear()
    }

    @Test
    fun idleStateShowsSafeIntroButtonPrivacyTextAndReselectionNotice() {
        var selectClicked = false
        var backClicked = false

        composeRule.setContent {
            AnclaTheme(darkTheme = false) {
                LegacyImportScreen(
                    state = LegacyImportUiState(
                        phase = LegacyImportUiPhase.Idle,
                        selectedFileName = "historial-2024.zip",
                        restoredPreviewRequiresReselection = true,
                    ),
                    onNavigateBack = { backClicked = true },
                    onSelectPackage = { selectClicked = true },
                )
            }
        }

        composeRule.onNodeWithText("Importar historial")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithText("Previsualización anterior cerrada").assertIsDisplayed()
        composeRule.onNodeWithText("Ancla analizará el archivo antes de modificar tus datos.")
            .performScrollTo()
            .assertIsDisplayed()

        val selectButton = composeRule.onNodeWithTag("legacy-import-select-package")
        selectButton.performScrollTo().assertIsDisplayed().assertIsEnabled()
        val bounds = selectButton.getUnclippedBoundsInRoot()
        assertTrue((bounds.bottom - bounds.top) >= 48.dp)

        selectButton.performClick()
        assertTrue(selectClicked)

        composeRule.onNodeWithContentDescription("Volver").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun progressStatesExposeLiveRegionIndicatorAndProtectPreviousData() {
        var phase by mutableStateOf(LegacyImportUiPhase.Validating)
        composeRule.setContent {
            AnclaTheme {
                LegacyImportScreen(
                    state = LegacyImportUiState(
                        phase = phase,
                        selectedFileName = "diario.zip",
                        selectedFileSizeBytes = 4096L,
                        progressText = if (phase == LegacyImportUiPhase.Applying) {
                            "Guardando sesiones históricas..."
                        } else {
                            "Verificando integridad y checksums del paquete..."
                        },
                    ),
                )
            }
        }

        composeRule.onNodeWithTag("legacy-import-progress").assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertExists()
        composeRule.onNodeWithText("Todavía no se ha modificado ningún dato en Ancla.").assertIsDisplayed()
        composeRule.onNodeWithText("Volver").assertIsNotEnabled()

        phase = LegacyImportUiPhase.Applying
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Operación transaccional en curso. Tus datos previos están protegidos.").assertIsDisplayed()
    }

    @Test
    fun previewShowsCountsFiltersExceptionOrderNonColorSymbolsAndHidesRawSecrets() {
        var selectedFilter: LegacyPreviewFilter? = null
        val rows = samplePreviewRows()
        val state = samplePreviewState(rows)

        composeRule.setContent {
            AnclaTheme(darkTheme = false) {
                LegacyImportScreen(
                    state = state,
                    onFilterSelected = { selectedFilter = it },
                    onToggleTechnicalDetails = {},
                )
            }
        }

        composeRule.onNodeWithText("Previsualización del paquete")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithText("2 sesiones listas para importar.").assertIsDisplayed()
        composeRule.onNodeWithText("1 necesita revisión antes de importar.").assertIsDisplayed()

        // Default preview does NOT dump raw full hashes or JSON blobs
        val leakedSha = "f".repeat(64)
        composeRule.onAllNodesWithText(leakedSha, substring = true).fetchSemanticsNodes().let { nodes ->
            assertEquals(0, nodes.size)
        }

        // All 6 filter chips are reachable and invoke callback
        val lazyList = composeRule.onNode(hasScrollToIndexAction())
        lazyList.performScrollToNode(hasText("Todas (5)"))
        composeRule.onNodeWithText("Listas (3)").performScrollTo().assertExists()
        composeRule.onNodeWithText("Revisión (1)").performScrollTo().performClick()
        assertEquals(LegacyPreviewFilter.REQUIRES_REVIEW, selectedFilter)

        composeRule.onNodeWithText("Excluidas (1)").performScrollTo().performClick()
        assertEquals(LegacyPreviewFilter.EXCLUDED, selectedFilter)

        // Exception-first status symbols + text labels (never color-only)
        lazyList.performScrollToNode(hasText("⚠ Requiere revisión"))
        composeRule.onNodeWithText("⚠ Requiere revisión").assertIsDisplayed()
        lazyList.performScrollToNode(hasText("✕ Inválida"))
        composeRule.onNodeWithText("✕ Inválida").assertIsDisplayed()
        lazyList.performScrollToNode(hasText("✓ Lista"))
        composeRule.onNodeWithText("✓ Lista").assertIsDisplayed()

        // Footer button shows exact count and minimum touch height >= 48.dp
        val confirmButton = composeRule.onNodeWithTag("legacy-import-confirm-button")
        confirmButton.assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Importar 2 y vincular 1").assertIsDisplayed()
        val btnBounds = confirmButton.getUnclippedBoundsInRoot()
        assertTrue((btnBounds.bottom - btnBounds.top) >= 48.dp)
    }

    @Test
    fun midnightPolicyTechniqueGroupDuplicateAndDetailDialogsWorkAndTriggerCallbacks() {
        var requestedGlobalPolicy: LegacyTimePolicy? = null
        var confirmedGlobalPolicy = false
        var rowMidnightChoice: Pair<String, LegacyTimePolicy>? = null
        var createdGroupTech: Pair<String, String>? = null
        var resolvedDuplicate: Pair<String, LegacyDuplicateAction>? = null
        var inspectedRef: String? = null
        var dismissedDetail = false

        val rows = listOf(
            LegacyRowItemUiModel(
                sourceReference = "ref-review",
                sheetIndex = 0,
                excelRowNumber = 2,
                rowPositionLabel = "Historial · Fila 2",
                dateText = "01/05/2025 · Hora sin definir (00:00)",
                durationText = "20 min",
                techniqueText = "Yoga Nidra (Sin asignar)",
                rawTechniqueName = "Yoga Nidra",
                status = LegacyRowVisualStatus.REQUIRES_REVIEW,
                statusLabel = "Requiere revisión",
                reasonText = "Coincide con una sesión ya guardada en Ancla",
                warningText = null,
                isExcluded = false,
                hasAmbiguousMidnight = true,
                hasResolvedMidnight = false,
                needsTechniqueResolution = true,
                isDuplicateCandidate = true,
                isIncompatible = false,
                isInvalid = false,
                isAlreadyImported = false,
                availableActions = listOf(
                    LegacyRowAction.RESOLVE_MIDNIGHT,
                    LegacyRowAction.RESOLVE_TECHNIQUE,
                    LegacyRowAction.RESOLVE_DUPLICATE,
                    LegacyRowAction.TOGGLE_EXCLUDE,
                    LegacyRowAction.INSPECT_DETAIL,
                ),
                matchedExistingSession = LegacyExistingSessionSummaryUiModel(
                    sessionId = "existing-1",
                    dateText = "01/05/2025",
                    timeText = null,
                    durationText = "20 min",
                    techniqueText = "Atención a la respiración",
                    notePreview = "Previa intacta",
                ),
                observationCount = 1,
                filterBuckets = setOf(LegacyPreviewFilter.ALL, LegacyPreviewFilter.REQUIRES_REVIEW),
            ),
        )

        var uiState by mutableStateOf(
            samplePreviewState(rows).copy(
                techniqueGroups = listOf(
                    LegacyUnmappedTechniqueGroupUiModel(
                        normalizedKey = "yoga nidra",
                        rawDisplayName = "Yoga Nidra",
                        affectedRowCount = 2,
                        exactCandidate = null,
                        suggestedCandidates = emptyList(),
                        currentDecisionLabel = null,
                        canCreateCustom = true,
                        customCreationBlockedReason = null,
                    ),
                ),
            ),
        )

        composeRule.setContent {
            AnclaTheme {
                LegacyImportScreen(
                    state = uiState,
                    onRequestGlobalMidnightPolicy = { policy ->
                        requestedGlobalPolicy = policy
                        if (policy == LegacyTimePolicy.EXACT_MIDNIGHT) {
                            uiState = uiState.copy(pendingGlobalMidnightPolicy = policy)
                        }
                    },
                    onConfirmGlobalMidnightPolicy = {
                        confirmedGlobalPolicy = true
                        uiState = uiState.copy(pendingGlobalMidnightPolicy = null)
                    },
                    onDismissGlobalMidnightPolicy = {
                        uiState = uiState.copy(pendingGlobalMidnightPolicy = null)
                    },
                    onResolveRowMidnight = { ref, policy -> rowMidnightChoice = ref to policy },
                    onCreateCustomTechniqueForGroup = { key, name -> createdGroupTech = key to name },
                    onResolveDuplicate = { ref, action, _ -> resolvedDuplicate = ref to action },
                    onInspectRowDetail = { ref ->
                        inspectedRef = ref
                        uiState = uiState.copy(
                            selectedRowDetail = LegacyRowDetailUiModel(
                                sourceReference = ref,
                                rowPositionLabel = "Historial · Fila 2",
                                dateText = "01/05/2025 · Hora sin definir (00:00)",
                                rawDateText = "2025-05-01 00:00:00",
                                durationText = "20 min",
                                techniqueText = "Yoga Nidra (Sin asignar)",
                                rawTechniqueName = "Yoga Nidra",
                                status = LegacyRowVisualStatus.REQUIRES_REVIEW,
                                reasonText = "Coincide con sesión existente",
                                warningText = null,
                                shortNotePreview = "Nota larga de detalle",
                                gratitudePreview = "Gratitud de detalle",
                                observationSummaries = listOf("Sensación: Calma"),
                                hasAmbiguousMidnight = true,
                                needsTechniqueResolution = true,
                                isDuplicateCandidate = true,
                                isExcluded = false,
                                matchedExistingSession = rows.single().matchedExistingSession,
                            ),
                        )
                    },
                    onDismissRowDetail = {
                        dismissedDetail = true
                        uiState = uiState.copy(selectedRowDetail = null)
                    },
                )
            }
        }

        val lazyList = composeRule.onNode(hasScrollToIndexAction())

        // Global midnight policy modal
        lazyList.performScrollToNode(hasText("Fue exactamente a medianoche"))
        composeRule.onNodeWithText("Fue exactamente a medianoche").performClick()
        assertEquals(LegacyTimePolicy.EXACT_MIDNIGHT, requestedGlobalPolicy)
        composeRule.onNodeWithText("¿Aplicar medianoche exacta?").assertIsDisplayed()
        composeRule.onNodeWithText("Aplicar medianoche exacta").performClick()
        assertTrue(confirmedGlobalPolicy)

        // Single-row midnight dialog
        lazyList.performScrollToNode(hasText("Elegir hora o solo fecha"))
        composeRule.onNodeWithText("Elegir hora o solo fecha").performClick()
        composeRule.onNodeWithText("Definir hora de la fila").assertIsDisplayed()
        composeRule.onNodeWithText("No conozco la hora").performClick()
        assertEquals("ref-review" to LegacyTimePolicy.DATE_ONLY_FOR_AMBIGUOUS_MIDNIGHT, rowMidnightChoice)

        // Grouped technique dialog
        lazyList.performScrollToNode(hasText("Elegir acción para \"Yoga Nidra\""))
        composeRule.onNodeWithText("Elegir acción para \"Yoga Nidra\"").performClick()
        composeRule.onNodeWithText("Asignar técnica (2 filas)").assertIsDisplayed()
        composeRule.onNodeWithText("Crear técnica nueva: \"Yoga Nidra\"").performScrollTo().performClick()
        assertEquals("yoga nidra" to "Yoga Nidra", createdGroupTech)

        // Duplicate resolution dialog
        lazyList.performScrollToNode(hasText("Resolver duplicado"))
        composeRule.onNodeWithText("Resolver duplicado").performClick()
        composeRule.onNodeWithText("Resolver posible duplicado").assertIsDisplayed()
        composeRule.onNodeWithText("Vincular registra procedencia sin modificar ni sobrescribir tu sesión existente.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Vincular con existente").performScrollTo().performClick()
        assertEquals("ref-review" to LegacyDuplicateAction.LINK_EXISTING, resolvedDuplicate)

        // Row detail dialog
        lazyList.performScrollToNode(hasText("Ver detalle"))
        composeRule.onNodeWithText("Ver detalle").performClick()
        assertEquals("ref-review", inspectedRef)
        composeRule.onNodeWithText("• Sensación: Calma").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Nota del registro: Nota larga de detalle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cerrar").performClick()
        assertTrue(dismissedDetail)
    }

    @Test
    fun confirmationDialogAndStaleOrBusyStateDisableRepeatedSubmit() {
        var confirmClicked = 0
        var uiState by mutableStateOf(
            samplePreviewState(samplePreviewRows()).copy(
                confirmationState = LegacyImportConfirmationUiModel(
                    newCount = 2,
                    linkedCount = 1,
                    skippedCount = 0,
                    alreadyImportedCount = 1,
                    pendingCount = 1,
                    invalidCount = 1,
                    primaryActionText = "Importar 2 y vincular 1",
                    explanatoryText = "Ancla añadirá 2 sesiones. Además vinculará 1 con sesiones ya guardadas. No modificará las sesiones que ya tienes.",
                    planSha256 = "plan-hash",
                ),
            ),
        )

        composeRule.setContent {
            AnclaTheme {
                LegacyImportScreen(
                    state = uiState,
                    onConfirmImportExecution = { confirmClicked++ },
                )
            }
        }

        composeRule.onNodeWithText("¿Confirmar importación?").assertIsDisplayed()
        composeRule.onNodeWithText("• Nuevas: 2").assertIsDisplayed()
        composeRule.onNodeWithText("• Vinculadas: 1").assertIsDisplayed()
        val dialogConfirm = composeRule.onNodeWithTag("legacy-import-dialog-confirm")
        dialogConfirm.assertIsEnabled().performClick()
        assertEquals(1, confirmClicked)

        // When plan becomes stale or phase busy, confirm buttons become disabled
        uiState = uiState.copy(isPlanStale = true)
        composeRule.waitForIdle()
        dialogConfirm.assertIsNotEnabled()
        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsNotEnabled()
    }

    @Test
    fun completedAndFailedScreensSupportRetryTechnicalDetailsAndHistoryNavigation() {
        var retryClicked = false
        var historyClicked = false
        var importAnotherClicked = false
        var detailsExpanded by mutableStateOf(false)

        var uiState by mutableStateOf(
            LegacyImportUiState(
                phase = LegacyImportUiPhase.Failed,
                recoverableError = LegacyImportErrorUiModel(
                    code = LegacyImportErrorCode.ImportTransactionFailure,
                    title = "La importación no se pudo completar",
                    dataChangedText = "No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.",
                    guidanceText = "La base de datos revirtió la operación por seguridad para proteger tu historial previo.",
                    canRetry = true,
                    needsAnotherFile = true,
                    isRecoverable = true,
                ),
                sanitizedTechnicalDetails = "Código técnico: ImportTransactionFailure",
            ),
        )

        composeRule.setContent {
            AnclaTheme(darkTheme = true) {
                LegacyImportScreen(
                    state = uiState.copy(showTechnicalDetails = detailsExpanded),
                    onRetry = { retryClicked = true },
                    onOpenImportedHistory = { historyClicked = true },
                    onImportAnotherPackage = { importAnotherClicked = true },
                    onToggleTechnicalDetails = { detailsExpanded = !detailsExpanded },
                )
            }
        }

        // Failed screen renders cleanly in dark mode with retry & no-change message
        composeRule.onNodeWithText("✕ La importación no se pudo completar").assertIsDisplayed()
        composeRule.onNodeWithText("No se realizó ningún cambio. Puedes corregir el problema y volver a intentarlo.").assertIsDisplayed()
        composeRule.onNodeWithTag("legacy-import-retry-button").performScrollTo().performClick()
        assertTrue(retryClicked)
        composeRule.onNodeWithText("Seleccionar otro paquete").performScrollTo().assertIsDisplayed()

        // Transition to Completed screen
        detailsExpanded = false
        uiState = LegacyImportUiState(
            phase = LegacyImportUiPhase.Completed,
            result = LegacyImportResultUiModel(
                batchId = "batch-1",
                packageId = "pkg-1",
                importedCount = 4,
                alreadyExistingCount = 1,
                linkedCount = 1,
                skippedCount = 1,
                failedCount = 0,
                durationMillis = 250L,
                durationText = "250 ms",
                finalStatusLabel = "Completado y verificado",
                headlineText = "Importación completada. Tus sesiones anteriores permanecen intactas.",
                isVerifiedSuccess = true,
                canOpenHistory = true,
            ),
            sanitizedTechnicalDetails = "Resultado DB -> Nuevas: 4",
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("✓ Completado y verificado").assertIsDisplayed()
        composeRule.onNodeWithText("Importación completada. Tus sesiones anteriores permanecen intactas.").assertIsDisplayed()
        composeRule.onNodeWithText("• Sesiones importadas: 4").assertIsDisplayed()
        composeRule.onNodeWithTag("legacy-import-open-history").performScrollTo().performClick()
        assertTrue(historyClicked)

        composeRule.onNodeWithText("Ver detalles").performScrollTo().performClick()
        assertTrue(detailsExpanded)
        composeRule.onNodeWithText("Resultado DB -> Nuevas: 4").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Importar otro paquete").performScrollTo().performClick()
        assertTrue(importAnotherClicked)
    }

    @Test
    fun stateRestorationPreservesScreenAcrossSimulatedRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            var activeFilter by rememberSaveable { mutableStateOf(LegacyPreviewFilter.ALL) }
            AnclaTheme {
                LegacyImportScreen(
                    state = samplePreviewState(samplePreviewRows()).copy(activeFilter = activeFilter),
                    onFilterSelected = { activeFilter = it },
                )
            }
        }

        val lazyList = composeRule.onNode(hasScrollToIndexAction())
        lazyList.performScrollToNode(hasText("Revisión (1)"))
        composeRule.onNodeWithText("Revisión (1)").performClick()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Previsualización del paquete").assertIsDisplayed()
    }

    // --- FASE 4: Pruebas Compose SAF, launcher, BackHandler y accesibilidad ---

    @Test
    fun safLauncherValidUriShowsRealProgressLeavesSelectingFileReachesPreviewAndKeepsControlsUnlocked() {
        val validZip = createValidZipForComposeTest("e1".repeat(32))
        val validUri = Uri.fromFile(validZip.toFile())
        val registry = FakeOpenDocumentRegistry()
        val stageGate = CompletableDeferred<Unit>()
        val countingOps = CountingLegacyImportOperations(
            delegate = realCoordinator(AndroidLegacyImportDocumentGateway(context)),
            loadGate = stageGate,
        )
        val viewModel = LegacyImportViewModel(
            coordinator = countingOps,
            workDispatcher = Dispatchers.Main.immediate,
        )

        composeRule.setContent {
            AnclaTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                    LegacyImportRoute(
                        viewModel = viewModel,
                        onNavigateBack = {},
                        onOpenImportedHistory = {},
                    )
                }
            }
        }

        // 1. Pulsar "Seleccionar paquete histórico" llama al launcher
        val selectBtn = composeRule.onNodeWithTag("legacy-import-select-package")
        selectBtn.assertIsEnabled()
        assertTrue((selectBtn.getUnclippedBoundsInRoot().bottom - selectBtn.getUnclippedBoundsInRoot().top) >= 48.dp)
        selectBtn.performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, registry.launchCount)
        assertEquals(
            listOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
            registry.lastMimeTypes,
        )
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)

        // 2. Mientras el selector está abierto, no se lanza un segundo selector y confirmar no existe
        selectBtn.assertIsNotEnabled()
        composeRule.onNodeWithText("Importar historial")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        assertEquals(0, composeRule.onAllNodesWithTag("legacy-import-confirm-button").fetchSemanticsNodes().size)
        assertFalse(viewModel.uiState.value.canConfirm)
        viewModel.onSelectPackageClicked()
        composeRule.waitForIdle()
        assertEquals(1, registry.launchCount)

        // 3. Al retornar URI válido, sale de SelectingFile y aparece progreso real con LiveRegion
        composeRule.runOnUiThread {
            registry.dispatchLastResult(validUri)
        }
        composeRule.waitForIdle()

        assertEquals(LegacyImportUiPhase.Reading, viewModel.uiState.value.phase)
        composeRule.onNodeWithTag("legacy-import-progress").assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertExists()
        composeRule.onNodeWithText("Todavía no se ha modificado ningún dato en Ancla.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Volver").assertIsNotEnabled()

        // 6. PreviewReady aparece y controles no permanecen bloqueados
        stageGate.complete(Unit)
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.PreviewReady
        }
        composeRule.waitForIdle()
        assertTrue(LegacyImportUiPhase.Validating in countingOps.recordedStages)
        assertTrue(LegacyImportUiPhase.Planning in countingOps.recordedStages)

        composeRule.onNodeWithText("Previsualización del paquete")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        composeRule.onNodeWithText("Cambiar archivo").assertIsEnabled()
        composeRule.onNodeWithText("Restablecer decisiones").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Volver").assertIsEnabled()
        val confirmBtn = composeRule.onNodeWithTag("legacy-import-confirm-button")
        confirmBtn.assertIsDisplayed().assertIsEnabled()
        assertTrue((confirmBtn.getUnclippedBoundsInRoot().bottom - confirmBtn.getUnclippedBoundsInRoot().top) >= 48.dp)
        assertEquals(1, countingOps.loadCalls)
        assertEquals(0, countingOps.executeCalls)
    }

    @Test
    fun safCancellationNullReturnsToIdleAndBackButtonWorksSafely() {
        val registry = FakeOpenDocumentRegistry()
        var backNavigations = 0
        val countingOps = CountingLegacyImportOperations(
            delegate = realCoordinator(AndroidLegacyImportDocumentGateway(context)),
        )
        val viewModel = LegacyImportViewModel(
            coordinator = countingOps,
            workDispatcher = Dispatchers.Main.immediate,
        )

        composeRule.setContent {
            AnclaTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                    LegacyImportRoute(
                        viewModel = viewModel,
                        onNavigateBack = { backNavigations++ },
                        onOpenImportedHistory = {},
                    )
                }
            }
        }

        val selectBtn = composeRule.onNodeWithTag("legacy-import-select-package")
        selectBtn.performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, registry.launchCount)
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)

        // 7. Al retornar null, vuelve a Idle y controles desbloqueados
        composeRule.runOnUiThread {
            registry.dispatchLastResult(null)
        }
        composeRule.waitForIdle()

        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        selectBtn.performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertEquals(0, countingOps.loadCalls)

        // 8. Volver funciona después de cancelación
        composeRule.onNodeWithContentDescription("Volver").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(1, backNavigations)
    }

    @Test
    fun backHandlerFromSelectingFileAvoidsDeadEndAndApplyingBlocksUnsafeExit() {
        val registry = FakeOpenDocumentRegistry()
        var backNavigations = 0
        val executeGate = CompletableDeferred<Unit>()
        val validZip = createValidZipForComposeTest("e2".repeat(32))
        val validUri = Uri.fromFile(validZip.toFile())
        val countingOps = CountingLegacyImportOperations(
            delegate = realCoordinator(AndroidLegacyImportDocumentGateway(context)),
            executeGate = executeGate,
        )
        val viewModel = LegacyImportViewModel(
            coordinator = countingOps,
            workDispatcher = Dispatchers.Main.immediate,
        )
        lateinit var backDispatcher: OnBackPressedDispatcher

        composeRule.setContent {
            backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            AnclaTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                    LegacyImportRoute(
                        viewModel = viewModel,
                        onNavigateBack = { backNavigations++ },
                        onOpenImportedHistory = {},
                    )
                }
            }
        }

        // Open selector -> SelectingFile
        composeRule.onNodeWithTag("legacy-import-select-package").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(LegacyImportUiPhase.SelectingFile, viewModel.uiState.value.phase)

        // 9. System BackHandler cancels SelectingFile without leaving a permanent lock
        composeRule.runOnUiThread {
            backDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, backNavigations)
        assertEquals(LegacyImportUiPhase.Idle, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.canSelectPackage)

        // Can open selector again cleanly -> valid URI -> confirm -> paused in Applying
        composeRule.onNodeWithTag("legacy-import-select-package").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2, registry.launchCount)
        composeRule.runOnUiThread {
            registry.dispatchLastResult(validUri)
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.PreviewReady
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("legacy-import-confirm-button").assertIsEnabled().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.confirmationState != null
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legacy-import-dialog-confirm").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.Applying
        }
        composeRule.waitForIdle()

        // While Applying, BackHandler blocks exit and Volver is disabled
        composeRule.onNodeWithContentDescription("Volver").assertIsNotEnabled()
        composeRule.runOnUiThread {
            backDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, backNavigations)
        assertEquals(LegacyImportUiPhase.Applying, viewModel.uiState.value.phase)

        executeGate.complete(Unit)
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.Completed
        }
    }

    @Test
    fun duplicateCallbackDoesNotDuplicateAnalysisAndReadErrorAllowsRecoveryViaSaf() {
        val validZip = createValidZipForComposeTest("e3".repeat(32))
        val validUri = Uri.fromFile(validZip.toFile())
        val missingUri = Uri.parse("content://invalid.test/nonexistent-legacy.zip")
        val registry = FakeOpenDocumentRegistry()
        val firstLoadGate = CompletableDeferred<Unit>()
        val countingOps = CountingLegacyImportOperations(
            delegate = realCoordinator(AndroidLegacyImportDocumentGateway(context)),
            loadGate = firstLoadGate,
        )
        val viewModel = LegacyImportViewModel(
            coordinator = countingOps,
            workDispatcher = Dispatchers.Main.immediate,
        )

        composeRule.setContent {
            AnclaTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                    LegacyImportRoute(
                        viewModel = viewModel,
                        onNavigateBack = {},
                        onOpenImportedHistory = {},
                    )
                }
            }
        }

        // 12. Error de lectura muestra Failed con recuperación (Reintentar + Seleccionar otro paquete)
        composeRule.onNodeWithTag("legacy-import-select-package").performScrollTo().performClick()
        composeRule.waitForIdle()
        firstLoadGate.complete(Unit)
        composeRule.runOnUiThread {
            registry.dispatchLastResult(missingUri)
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.Failed
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("legacy-import-retry-button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        val chooseOtherBtn = composeRule.onNodeWithText("Seleccionar otro paquete")
        chooseOtherBtn.performScrollTo().assertIsDisplayed().assertIsEnabled()
        assertTrue((chooseOtherBtn.getUnclippedBoundsInRoot().bottom - chooseOtherBtn.getUnclippedBoundsInRoot().top) >= 48.dp)

        // Pick valid file after failure & emit duplicate callback
        val secondLoadGate = CompletableDeferred<Unit>()
        countingOps.nextLoadGate = secondLoadGate
        chooseOtherBtn.performClick()
        composeRule.waitForIdle()
        assertEquals(2, registry.launchCount)

        // 11. Callback duplicado no duplica el análisis
        val beforeSecondCalls = countingOps.loadCalls
        composeRule.runOnUiThread {
            registry.dispatchLastResult(validUri)
            registry.dispatchLastResult(missingUri)
            registry.dispatchLastResult(validUri)
        }
        composeRule.waitForIdle()
        secondLoadGate.complete(Unit)
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.uiState.value.phase == LegacyImportUiPhase.PreviewReady
        }
        composeRule.waitForIdle()

        assertEquals(beforeSecondCalls + 1, countingOps.loadCalls)
        composeRule.onNodeWithText("Previsualización del paquete").assertIsDisplayed()
        assertEquals(0, countingOps.executeCalls)
    }

    private fun realCoordinator(gateway: LegacyImportDocumentGateway): LegacyImportCoordinator {
        val catalogRepo = FakeCatalogRepository()
        val meditationRepo = FakeMeditationRepository()
        val timeProvider = TimeProvider { Instant.parse("2026-08-10T14:00:00Z") }
        val zoneId = ZoneId.of("America/La_Paz")
        val dataSource = object : bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportDataSource {
            override suspend fun listBatchSummaries(): List<LegacyImportBatchSummary> = emptyList()
            override suspend fun findBatchSummaryByPackageId(packageId: String): LegacyImportBatchSummary? = null
            override suspend fun getExistingSourceReferences(): Set<String> = emptySet()
            override suspend fun getExistingSessionSignatures(): Set<String> = emptySet()
            override suspend fun listExistingSessionMatchSummaries(): List<bo.com.fdx.mindfulnesslocal.data.legacyimport.ExistingSessionMatchSummary> = emptyList()
            override suspend fun countActiveSessions(): Int = 0
            override suspend fun importBatch(
                planResult: LegacyImportPlanningResult,
                packageData: ValidatedLegacyImportPackage,
                timeProvider: TimeProvider,
                uuidGenerator: () -> String,
            ): LegacyImportExecutionResult = LegacyImportExecutionResult(
                batchId = "batch-compose",
                packageId = packageData.manifest.packageId,
                sourceFileSha256 = packageData.manifest.sourceFileSha256,
                newSessionCount = planResult.plan.readyCount,
                linkedSessionCount = planResult.plan.linkedCount,
                skippedRowCount = planResult.plan.skippedCount,
                rejectedRowCount = planResult.plan.invalidCount + planResult.plan.incompatibleCount,
                totalRecordCount = planResult.plan.totalRowCount,
            )
        }
        return LegacyImportCoordinator(
            dataSource = dataSource,
            documentGateway = gateway,
            ensureDefaultTechniques = EnsureDefaultTechniquesUseCase(catalogRepo, timeProvider),
            ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepo, timeProvider),
            observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
            observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepo),
            ioDispatcher = Dispatchers.IO,
            timeProvider = timeProvider,
            zoneId = zoneId,
        )
    }

    private fun createValidZipForComposeTest(fileHash: String): Path {
        val path = Files.createTempFile("ancla-compose-saf-", ".zip")
        tempFiles.add(path)
        val row = """{"source_file_name":"fixture.xlsx","source_file_sha256":"$fileHash","source_file_size":1024,"workbook_date_system":"1900","sheet_name":"Historial","sheet_index":0,"excel_row_number":2,"source_index_value":0,"cells":[{"column_name":"Fecha","cell_address":"B2","parsed_value":"2025-07-01 08:30:00","is_formula":false},{"column_name":"Duracion","cell_address":"C2","parsed_value":"15","is_formula":false},{"column_name":"Tipo de meditacion","cell_address":"D2","parsed_value":"Atención a la respiración","is_formula":false}],"source_reference":"legacy-xlsx:$fileHash:0:2"}"""
        val rowsJsonl = "$row\n"
        val requiredFiles = listOf(
            "source/workbook.json",
            "source/source_rows.jsonl",
            "analysis/summary.json",
            "analysis/distinct_values.json",
            "analysis/issues.jsonl",
            "analysis/suggested_mappings.json",
            "profiles/applied_profile.json",
            "schemas/manifest.schema.json",
            "schemas/workbook.schema.json",
            "schemas/source_row.schema.json",
            "schemas/issue.schema.json",
            "schemas/mapping.schema.json",
            "metadata/data-dictionary.json",
            "metadata/README.txt",
        )
        val payloads = linkedMapOf<String, ByteArray>()
        requiredFiles.forEach { name ->
            payloads[name] = when (name) {
                "source/source_rows.jsonl" -> rowsJsonl.toByteArray()
                "analysis/issues.jsonl" -> ByteArray(0)
                else -> "{}\n".toByteArray()
            }
        }
        val descriptorsJson = payloads.entries.joinToString(",") { (name, bytes) ->
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val recordCountPart = when (name) {
                "source/source_rows.jsonl" -> ""","recordCount":1"""
                "analysis/issues.jsonl" -> ""","recordCount":0"""
                else -> ""
            }
            """{"relativePath":"$name","mediaType":"application/json","byteSize":${bytes.size},"sha256":"$sha"$recordCountPart,"required":true}"""
        }
        val manifestJson = """{"formatName":"$LEGACY_IMPORT_FORMAT_NAME","legacyImportFormatVersion":1,"packageId":"bbbbbbbb-bbbb-4bbb-8bbb-${fileHash.take(12)}","createdAt":"2026-08-03T00:00:00Z","sourceFileName":"fixture.xlsx","sourceFileSha256":"$fileHash","sourceFileSize":1024,"workbookDateSystem":"1900","sheetCount":1,"sourceRowCount":1,"nonEmptyRowCount":1,"profileId":"diario-meditacion-fdx","profileVersion":1,"importerVersion":"0.1.0","sourceZoneId":"America/La_Paz","files":[$descriptorsJson]}"""
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry("manifest.json", manifestJson.toByteArray())
            payloads.forEach { (name, bytes) -> entry(name, bytes) }
        }
        return path
    }

    private class CountingLegacyImportOperations(
        private val delegate: LegacyImportCoordinator,
        loadGate: CompletableDeferred<Unit>? = null,
        private val executeGate: CompletableDeferred<Unit>? = null,
    ) : LegacyImportOperations by delegate {
        var nextLoadGate: CompletableDeferred<Unit>? = loadGate
        var loadCalls: Int = 0
            private set
        var executeCalls: Int = 0
            private set
        val recordedStages = mutableListOf<LegacyImportUiPhase>()

        override suspend fun loadAndAnalyze(
            source: LegacyPackageSource,
            onStageChanged: (LegacyImportUiPhase) -> Unit,
        ): LoadedLegacyPackageSession {
            loadCalls++
            nextLoadGate?.let { gate ->
                nextLoadGate = null
                gate.await()
            }
            return delegate.loadAndAnalyze(source) { stage ->
                recordedStages += stage
                onStageChanged(stage)
            }
        }

        override suspend fun executeImport(
            session: LoadedLegacyPackageSession,
            planResult: LegacyImportPlanningResult,
            expectedPlanSha256: String,
        ): ExecutedLegacyImportResult {
            executeCalls++
            executeGate?.await()
            return delegate.executeImport(session, planResult, expectedPlanSha256)
        }
    }

    private class FakeOpenDocumentRegistry : ActivityResultRegistryOwner {
        var launchCount: Int = 0
            private set
        var lastMimeTypes: List<String> = emptyList()
            private set
        private var lastRequestCode: Int? = null

        override val activityResultRegistry: ActivityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                launchCount++
                lastRequestCode = requestCode
                lastMimeTypes = (input as? Array<*>)?.mapNotNull { it as? String } ?: emptyList()
            }
        }

        fun dispatchLastResult(uri: Uri?) {
            val code = requireNotNull(lastRequestCode) { "Launcher was never invoked" }
            activityResultRegistry.dispatchResult(code, uri)
        }
    }

    private fun samplePreviewRows(): List<LegacyRowItemUiModel> = listOf(
        LegacyRowItemUiModel(
            sourceReference = "ref-review",
            sheetIndex = 0,
            excelRowNumber = 2,
            rowPositionLabel = "Hoja 1 · Fila 2",
            dateText = "01/05/2025 · Hora sin definir (00:00)",
            durationText = "15 min",
            techniqueText = "Yoga Nidra (Sin asignar)",
            rawTechniqueName = "Yoga Nidra",
            status = LegacyRowVisualStatus.REQUIRES_REVIEW,
            statusLabel = "Requiere revisión",
            reasonText = "La hora aparece como 00:00",
            warningText = null,
            isExcluded = false,
            hasAmbiguousMidnight = true,
            hasResolvedMidnight = false,
            needsTechniqueResolution = true,
            isDuplicateCandidate = false,
            isIncompatible = false,
            isInvalid = false,
            isAlreadyImported = false,
            availableActions = listOf(LegacyRowAction.RESOLVE_MIDNIGHT, LegacyRowAction.INSPECT_DETAIL),
            matchedExistingSession = null,
            observationCount = 0,
            filterBuckets = setOf(LegacyPreviewFilter.ALL, LegacyPreviewFilter.REQUIRES_REVIEW),
        ),
        LegacyRowItemUiModel(
            sourceReference = "ref-invalid",
            sheetIndex = 0,
            excelRowNumber = 3,
            rowPositionLabel = "Hoja 1 · Fila 3",
            dateText = "fecha-mala",
            durationText = "10 min",
            techniqueText = "Sin especificar",
            rawTechniqueName = null,
            status = LegacyRowVisualStatus.INVALID,
            statusLabel = "Inválida",
            reasonText = "La fila no puede importarse porque la fecha es inválida o falta.",
            warningText = null,
            isExcluded = false,
            hasAmbiguousMidnight = false,
            hasResolvedMidnight = false,
            needsTechniqueResolution = false,
            isDuplicateCandidate = false,
            isIncompatible = false,
            isInvalid = true,
            isAlreadyImported = false,
            availableActions = listOf(LegacyRowAction.INSPECT_DETAIL),
            matchedExistingSession = null,
            observationCount = 0,
            filterBuckets = setOf(LegacyPreviewFilter.ALL, LegacyPreviewFilter.INVALID),
        ),
        LegacyRowItemUiModel(
            sourceReference = "ref-ready",
            sheetIndex = 0,
            excelRowNumber = 4,
            rowPositionLabel = "Hoja 1 · Fila 4",
            dateText = "02/05/2025 · 09:00",
            durationText = "20 min",
            techniqueText = "Atención a la respiración",
            rawTechniqueName = "Atención a la respiración",
            status = LegacyRowVisualStatus.READY,
            statusLabel = "Lista",
            reasonText = null,
            warningText = null,
            isExcluded = false,
            hasAmbiguousMidnight = false,
            hasResolvedMidnight = false,
            needsTechniqueResolution = false,
            isDuplicateCandidate = false,
            isIncompatible = false,
            isInvalid = false,
            isAlreadyImported = false,
            availableActions = listOf(LegacyRowAction.TOGGLE_EXCLUDE, LegacyRowAction.INSPECT_DETAIL),
            matchedExistingSession = null,
            observationCount = 1,
            filterBuckets = setOf(LegacyPreviewFilter.ALL, LegacyPreviewFilter.READY),
        ),
    )

    private fun samplePreviewState(rows: List<LegacyRowItemUiModel>): LegacyImportUiState =
        LegacyImportUiState(
            phase = LegacyImportUiPhase.PreviewReady,
            selectedFileName = "paquete-prueba.zip",
            selectedFileSizeBytes = 2048L,
            summary = LegacyImportSummaryUiModel(
                totalRecords = 5,
                newSessionsCount = 2,
                linkedSessionsCount = 1,
                alreadyImportedCount = 1,
                possibleDuplicatesCount = 1,
                requiresReviewCount = 1,
                invalidCount = 1,
                incompatibleCount = 0,
                excludedCount = 1,
                pendingCount = 1,
                skippedCount = 1,
                hasAmbiguousMidnight = true,
                unresolvedAmbiguousMidnightCount = 1,
                totalAmbiguousMidnightCount = 1,
                unresolvedTechniqueCount = 1,
                unresolvedDuplicateCount = 0,
                headlineSentences = listOf(
                    "2 sesiones listas para importar.",
                    "1 necesita revisión antes de importar.",
                ),
            ),
            visibleRows = rows,
            sanitizedTechnicalDetails = "Resumen seguro para QA.",
        )
}
