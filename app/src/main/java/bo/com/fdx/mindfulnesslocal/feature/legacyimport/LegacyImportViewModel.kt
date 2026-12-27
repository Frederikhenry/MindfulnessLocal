package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.data.legacyimport.LegacyImportBatchSummary
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyCustomTechniqueSpec
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateAction
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyDuplicateOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportErrorCode
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportException
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyImportPlanningResult
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowPlan
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyRowState
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTechniqueOverride
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTextNormalizer
import bo.com.fdx.mindfulnesslocal.legacyimport.LegacyTimePolicy
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LegacyImportViewModel(
    private val coordinator: LegacyImportOperations,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz"),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val eventLogger: (String) -> Unit = defaultLegacyImportEventLogger,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LegacyImportUiState())
    val uiState: StateFlow<LegacyImportUiState> = _uiState.asStateFlow()

    private val actionMutex = Mutex()
    private var lastSelectedSource: LegacyPackageSource? = null
    private var loadedSession: LoadedLegacyPackageSession? = null
    private var currentPlanResult: LegacyImportPlanningResult? = null
    private var currentTechniques: List<CatalogItem> = emptyList()
    private var currentMatchedExistingByRef: Map<String, LegacyExistingSessionSummaryUiModel> = emptyMap()
    private var allRowItems: List<LegacyRowItemUiModel> = emptyList()
    private var rowOverrides: MutableMap<String, LegacyRowOverride> = linkedMapOf()
    private var globalTimePolicy: LegacyTimePolicy? = null
    private var selectedRowSourceReference: String? = null

    init {
        restoreProcessDeathStateIfPresent()
    }

    fun onSelectPackageClicked() {
        while (true) {
            val current = _uiState.value
            if (!current.canSelectPackage) return
            val next = if (current.phase == LegacyImportUiPhase.PreviewReady) {
                current.copy(
                    requestDocumentPicker = true,
                    isReplacingPackage = true,
                    recoverableError = null,
                    fatalError = null,
                    restoredPreviewRequiresReselection = false,
                    snackbarMessage = null,
                )
            } else {
                current.copy(
                    phase = LegacyImportUiPhase.SelectingFile,
                    requestDocumentPicker = true,
                    isReplacingPackage = false,
                    recoverableError = null,
                    fatalError = null,
                    restoredPreviewRequiresReselection = false,
                    snackbarMessage = null,
                )
            }
            if (_uiState.compareAndSet(current, next)) {
                persistMetadata(
                    wasPreviewReady = next.phase == LegacyImportUiPhase.PreviewReady,
                    wasSelectingFile = next.phase == LegacyImportUiPhase.SelectingFile,
                )
                return
            }
        }
    }

    fun onDocumentPickerLaunched() {
        _uiState.update { state ->
            if (!state.requestDocumentPicker) state else state.copy(requestDocumentPicker = false)
        }
    }

    fun onCancelPendingSelection() {
        while (true) {
            val current = _uiState.value
            val awaitingOrRequesting = current.isAwaitingDocumentResult || current.requestDocumentPicker
            if (!awaitingOrRequesting) return
            val targetPhase = if (loadedSession != null && currentPlanResult != null) {
                LegacyImportUiPhase.PreviewReady
            } else {
                LegacyImportUiPhase.Idle
            }
            val next = current.copy(
                phase = if (current.phase == LegacyImportUiPhase.SelectingFile) targetPhase else current.phase,
                requestDocumentPicker = false,
                isReplacingPackage = false,
            )
            if (_uiState.compareAndSet(current, next)) {
                persistMetadata(
                    wasPreviewReady = next.phase == LegacyImportUiPhase.PreviewReady,
                    wasSelectingFile = false,
                )
                eventLogger("Callback cancelado; Fase=${next.phase.name}")
                return
            }
        }
    }

    fun onPackageUriSelected(uri: Uri?) {
        onPackageSourceSelected(uri?.let(LegacyPackageSource::AndroidUri))
    }

    internal fun onPackageSourceSelected(source: LegacyPackageSource?) {
        if (source == null) {
            while (true) {
                val current = _uiState.value
                if (!current.isAwaitingDocumentResult && !current.requestDocumentPicker) {
                    eventLogger("Callback duplicado ignorado; Fase=${current.phase.name}")
                    return
                }
                val revertedPhase = if (current.phase == LegacyImportUiPhase.SelectingFile) {
                    if (loadedSession != null && currentPlanResult != null) {
                        LegacyImportUiPhase.PreviewReady
                    } else {
                        LegacyImportUiPhase.Idle
                    }
                } else {
                    current.phase
                }
                val next = current.copy(
                    phase = revertedPhase,
                    requestDocumentPicker = false,
                    isReplacingPackage = false,
                )
                if (_uiState.compareAndSet(current, next)) {
                    persistMetadata(
                        wasPreviewReady = revertedPhase == LegacyImportUiPhase.PreviewReady,
                        wasSelectingFile = false,
                    )
                    eventLogger("Callback cancelado; Fase=${revertedPhase.name}")
                    return
                }
            }
        }

        while (true) {
            val current = _uiState.value
            if (!current.canAcceptDocumentResult) {
                eventLogger("Callback duplicado ignorado; Fase=${current.phase.name}")
                return
            }
            val next = LegacyImportUiState(
                phase = LegacyImportUiPhase.Reading,
                progressText = "Leyendo paquete histórico...",
            )
            if (_uiState.compareAndSet(current, next)) {
                eventLogger("Callback aceptado; Fase=${LegacyImportUiPhase.Reading.name}")
                persistMetadata(
                    wasApplying = false,
                    wasPreviewReady = false,
                    wasSelectingFile = false,
                )
                launchPackageLoad(source)
                return
            }
        }
    }

    private fun launchPackageLoad(source: LegacyPackageSource) {
        lastSelectedSource = source
        viewModelScope.launch(workDispatcher) {
            actionMutex.withLock {
                loadedSession = null
                currentPlanResult = null
                rowOverrides.clear()
                globalTimePolicy = null
                selectedRowSourceReference = null

                _uiState.update {
                    LegacyImportUiState(
                        phase = LegacyImportUiPhase.Reading,
                        progressText = "Leyendo paquete histórico...",
                    )
                }

                try {
                    val session = coordinator.loadAndAnalyze(source) { stage ->
                        val label = when (stage) {
                            LegacyImportUiPhase.Reading -> "Leyendo paquete histórico..."
                            LegacyImportUiPhase.Validating -> "Verificando integridad y checksums del paquete..."
                            LegacyImportUiPhase.Planning -> "Analizando registros y detectando posibles conflictos..."
                            else -> null
                        }
                        _uiState.update { it.copy(phase = stage, progressText = label) }
                    }
                    loadedSession = session
                    currentTechniques = session.existingTechniques
                    currentMatchedExistingByRef = session.matchedExistingByRef
                    applyPlanToState(
                        session = session,
                        planResult = session.initialPlanResult,
                        filter = LegacyPreviewFilter.ALL,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleFailure(throwable)
                }
            }
        }
    }

    fun onFilterSelected(filter: LegacyPreviewFilter) {
        val visible = filterRows(allRowItems, filter)
        _uiState.update { state ->
            state.copy(
                activeFilter = filter,
                visibleRows = visible,
            )
        }
        persistMetadata(wasPreviewReady = loadedSession != null && _uiState.value.phase == LegacyImportUiPhase.PreviewReady)
    }

    fun onInspectRowDetail(sourceReference: String) {
        val plan = currentPlanResult ?: return
        val rowPlan = plan.rows.firstOrNull { it.sourceReference == sourceReference } ?: return
        val customNamesById = customNamesMap(plan)
        val detail = LegacyImportModelsMappers.toRowDetailUiModel(
            row = rowPlan,
            zoneId = zoneId,
            techniquesById = currentTechniques.associateBy { it.id.value },
            customNamesById = customNamesById,
            existingMatchByRef = currentMatchedExistingByRef,
        )
        selectedRowSourceReference = sourceReference
        _uiState.update { it.copy(selectedRowDetail = detail) }
        persistMetadata(wasPreviewReady = _uiState.value.phase == LegacyImportUiPhase.PreviewReady)
    }

    fun onDismissRowDetail() {
        selectedRowSourceReference = null
        _uiState.update { it.copy(selectedRowDetail = null) }
        persistMetadata(wasPreviewReady = _uiState.value.phase == LegacyImportUiPhase.PreviewReady)
    }

    fun onToggleTechnicalDetails() {
        _uiState.update { it.copy(showTechnicalDetails = !it.showTechnicalDetails) }
    }

    fun onRequestGlobalMidnightPolicy(policy: LegacyTimePolicy) {
        val state = _uiState.value
        if (state.phase != LegacyImportUiPhase.PreviewReady || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        if (policy == LegacyTimePolicy.EXACT_MIDNIGHT) {
            _uiState.update { it.copy(pendingGlobalMidnightPolicy = LegacyTimePolicy.EXACT_MIDNIGHT) }
        } else {
            onApplyGlobalMidnightPolicy(policy)
        }
    }

    fun onDismissGlobalMidnightConfirmation() {
        _uiState.update { it.copy(pendingGlobalMidnightPolicy = null) }
    }

    fun onConfirmGlobalMidnightPolicy() {
        val pending = _uiState.value.pendingGlobalMidnightPolicy ?: return
        _uiState.update { it.copy(pendingGlobalMidnightPolicy = null) }
        onApplyGlobalMidnightPolicy(pending)
    }

    fun onApplyGlobalMidnightPolicy(policy: LegacyTimePolicy) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        globalTimePolicy = policy
        recalculateInBackground()
    }

    fun onClearGlobalMidnightPolicy() {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        globalTimePolicy = null
        recalculateInBackground()
    }

    fun onResolveRowMidnight(sourceReference: String, policy: LegacyTimePolicy) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        rowOverrides[sourceReference] = current.copy(timePolicyOverride = policy)
        recalculateInBackground()
    }

    fun onAssignTechniqueToRow(sourceReference: String, techniqueId: String, displayName: String? = null) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        rowOverrides[sourceReference] = current.copy(
            techniqueOverride = LegacyTechniqueOverride.AssignExisting(
                techniqueId = techniqueId,
                displayName = displayName,
            ),
        )
        recalculateInBackground()
    }

    fun onAssignTechniqueToGroup(normalizedKey: String, techniqueId: String, displayName: String? = null) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        matchingRowReferencesForTechniqueGroup(normalizedKey).forEach { ref ->
            val current = rowOverrides[ref] ?: LegacyRowOverride()
            rowOverrides[ref] = current.copy(
                techniqueOverride = LegacyTechniqueOverride.AssignExisting(
                    techniqueId = techniqueId,
                    displayName = displayName,
                ),
            )
        }
        recalculateInBackground()
    }

    fun onCreateCustomTechniqueForRow(sourceReference: String, rawName: String) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val (canCreate, reason) = LegacyImportModelsMappers.canSafelyCreateCustomTechnique(rawName, currentTechniques)
        if (!canCreate) {
            _uiState.update { it.copy(snackbarMessage = reason) }
            return
        }
        val cleanName = LegacyTextNormalizer.collapseWhitespace(rawName)
        val existingPendingSpec = existingPendingCustomSpecForName(cleanName)
        val customId = existingPendingSpec?.id ?: coordinator.newUuid()
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        rowOverrides[sourceReference] = current.copy(
            techniqueOverride = LegacyTechniqueOverride.CreateCustom(
                techniqueId = customId,
                displayName = existingPendingSpec?.displayName ?: cleanName,
            ),
        )
        recalculateInBackground()
    }

    fun onCreateCustomTechniqueForGroup(normalizedKey: String, rawName: String) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val (canCreate, reason) = LegacyImportModelsMappers.canSafelyCreateCustomTechnique(rawName, currentTechniques)
        if (!canCreate) {
            _uiState.update { it.copy(snackbarMessage = reason) }
            return
        }
        val cleanName = LegacyTextNormalizer.collapseWhitespace(rawName)
        val existingPendingSpec = existingPendingCustomSpecForName(cleanName)
        val customId = existingPendingSpec?.id ?: coordinator.newUuid()
        val finalDisplayName = existingPendingSpec?.displayName ?: cleanName
        matchingRowReferencesForTechniqueGroup(normalizedKey).forEach { ref ->
            val current = rowOverrides[ref] ?: LegacyRowOverride()
            rowOverrides[ref] = current.copy(
                techniqueOverride = LegacyTechniqueOverride.CreateCustom(
                    techniqueId = customId,
                    displayName = finalDisplayName,
                ),
            )
        }
        recalculateInBackground()
    }

    fun onKeepRowWithoutTechnique(sourceReference: String) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        rowOverrides[sourceReference] = current.copy(
            techniqueOverride = LegacyTechniqueOverride.KeepWithoutTechnique,
        )
        recalculateInBackground()
    }

    fun onKeepGroupWithoutTechnique(normalizedKey: String) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        matchingRowReferencesForTechniqueGroup(normalizedKey).forEach { ref ->
            val current = rowOverrides[ref] ?: LegacyRowOverride()
            rowOverrides[ref] = current.copy(
                techniqueOverride = LegacyTechniqueOverride.KeepWithoutTechnique,
            )
        }
        recalculateInBackground()
    }

    fun onResolveDuplicate(sourceReference: String, action: LegacyDuplicateAction, linkedSessionId: String? = null) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        if (action == LegacyDuplicateAction.LINK_EXISTING && linkedSessionId.isNullOrBlank()) {
            _uiState.update { it.copy(snackbarMessage = "No hay una sesión existente válida seleccionada para vincular.") }
            return
        }
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        rowOverrides[sourceReference] = current.copy(
            duplicateOverride = LegacyDuplicateOverride(action = action, linkedSessionId = linkedSessionId),
        )
        recalculateInBackground()
    }

    fun onSetRowExcluded(sourceReference: String, excluded: Boolean) {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        val current = rowOverrides[sourceReference] ?: LegacyRowOverride()
        val updated = current.copy(excluded = excluded)
        if (updated == LegacyRowOverride()) {
            rowOverrides.remove(sourceReference)
        } else {
            rowOverrides[sourceReference] = updated
        }
        recalculateInBackground()
    }

    fun onResetAllOverrides() {
        val state = _uiState.value
        if (loadedSession == null || state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        rowOverrides.clear()
        globalTimePolicy = null
        recalculateInBackground()
    }

    fun onRequestImportConfirmation() {
        val session = loadedSession ?: return
        val state = _uiState.value
        if (!state.canConfirm || state.phase != LegacyImportUiPhase.PreviewReady) return
        viewModelScope.launch(workDispatcher) {
            actionMutex.withLock {
                try {
                    val refreshed = coordinator.recalculatePlan(
                        session = session,
                        globalTimePolicy = globalTimePolicy,
                        rowOverrides = rowOverrides.toMap(),
                    )
                    currentTechniques = refreshed.existingTechniques
                    currentMatchedExistingByRef = refreshed.matchedExistingByRef
                    currentPlanResult = refreshed.planResult
                    val stateAfterRefresh = buildPreviewUiState(session, refreshed.planResult, _uiState.value.activeFilter)
                    val summary = stateAfterRefresh.summary
                    val confirmation = if (summary != null && summary.hasApplicableChanges) {
                        LegacyImportModelsMappers.buildConfirmationModel(summary, refreshed.planResult.plan)
                    } else {
                        null
                    }
                    _uiState.value = stateAfterRefresh.copy(
                        confirmationState = confirmation,
                        isPlanStale = false,
                        snackbarMessage = if (confirmation == null) {
                            "No hay registros listos ni vinculados para importar."
                        } else {
                            null
                        },
                    )
                    persistMetadata(wasPreviewReady = true)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleFailure(throwable)
                }
            }
        }
    }

    fun onDismissImportConfirmation() {
        _uiState.update { it.copy(confirmationState = null) }
    }

    fun onConfirmImportExecution() {
        val session = loadedSession ?: return
        val currentState = _uiState.value
        val expectedHash = currentState.confirmationState?.planSha256 ?: return
        if (currentState.isInternalWorkRunning || currentState.isAwaitingDocumentResult || currentState.isPlanStale) return

        viewModelScope.launch(workDispatcher) {
            actionMutex.withLock {
                val lockedState = _uiState.value
                if (lockedState.isInternalWorkRunning || lockedState.isAwaitingDocumentResult) return@withLock
                val latestReplan = try {
                    coordinator.recalculatePlan(
                        session = session,
                        globalTimePolicy = globalTimePolicy,
                        rowOverrides = rowOverrides.toMap(),
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleFailure(throwable)
                    return@withLock
                }

                currentTechniques = latestReplan.existingTechniques
                currentMatchedExistingByRef = latestReplan.matchedExistingByRef
                currentPlanResult = latestReplan.planResult

                if (latestReplan.planResult.plan.importPlanSha256 != expectedHash) {
                    val refreshedPreview = buildPreviewUiState(session, latestReplan.planResult, _uiState.value.activeFilter)
                    val updatedConfirmation = refreshedPreview.summary?.takeIf { it.hasApplicableChanges }?.let {
                        LegacyImportModelsMappers.buildConfirmationModel(it, latestReplan.planResult.plan)
                    }
                    _uiState.value = refreshedPreview.copy(
                        confirmationState = updatedConfirmation,
                        isPlanStale = false,
                        snackbarMessage = "El estado cambió respecto a tu vista previa. Revisa y vuelve a confirmar.",
                    )
                    persistMetadata(wasPreviewReady = true)
                    return@withLock
                }

                _uiState.update {
                    it.copy(
                        phase = LegacyImportUiPhase.Applying,
                        progressText = "Guardando sesiones históricas en Ancla de forma transaccional...",
                        confirmationState = null,
                        recoverableError = null,
                        fatalError = null,
                    )
                }
                persistMetadata(wasApplying = true, wasPreviewReady = false)

                try {
                    val executed = coordinator.executeImport(
                        session = session,
                        planResult = latestReplan.planResult,
                        expectedPlanSha256 = expectedHash,
                    )
                    val resultUi = LegacyImportModelsMappers.buildResultUiModel(
                        execution = executed.executionResult,
                        durationMillis = executed.durationMillis,
                        verifiedInStorage = executed.verifiedInStorage,
                    )
                    val details = LegacyImportModelsMappers.buildSanitizedTechnicalDetails(
                        fileName = session.displayName,
                        fileSizeBytes = session.byteSize,
                        plan = latestReplan.planResult.plan,
                        execution = executed.executionResult,
                        error = null,
                    )
                    _uiState.update {
                        it.copy(
                            phase = LegacyImportUiPhase.Completed,
                            progressText = null,
                            result = resultUi,
                            completedBatchId = executed.executionResult.batchId,
                            sanitizedTechnicalDetails = details,
                            isPlanStale = false,
                        )
                    }
                    persistMetadata(
                        wasApplying = false,
                        wasPreviewReady = false,
                        completedBatchId = executed.executionResult.batchId,
                    )
                } catch (cancelled: CancellationException) {
                    persistMetadata(wasApplying = false, wasPreviewReady = loadedSession != null)
                    throw cancelled
                } catch (throwable: Throwable) {
                    persistMetadata(wasApplying = false, wasPreviewReady = false)
                    handleFailure(throwable)
                }
            }
        }
    }

    fun onRetryClicked() {
        val currentState = _uiState.value
        if (currentState.isInternalWorkRunning || currentState.isAwaitingDocumentResult) return
        val session = loadedSession
        val plan = currentPlanResult
        if (currentState.recoverableError?.code == LegacyImportErrorCode.ImportTransactionFailure &&
            session != null &&
            plan != null
        ) {
            recalculateInBackground(
                fallbackMessage = "Tu historial anterior sigue intacto. Puedes revisar el resumen y reintentar la importación.",
            )
            return
        }
        val source = lastSelectedSource
        if (source != null && currentState.recoverableError?.canRetry == true) {
            while (true) {
                val latest = _uiState.value
                if (latest.isInternalWorkRunning || latest.isAwaitingDocumentResult) return
                val next = LegacyImportUiState(
                    phase = LegacyImportUiPhase.Reading,
                    progressText = "Leyendo paquete histórico...",
                )
                if (_uiState.compareAndSet(latest, next)) {
                    launchPackageLoad(source)
                    return
                }
            }
        }
        onSelectPackageClicked()
    }

    fun onImportAnotherPackageClicked() {
        val state = _uiState.value
        if (state.isInternalWorkRunning || state.isAwaitingDocumentResult) return
        resetAllState()
        onSelectPackageClicked()
    }

    fun onResetClicked() {
        if (_uiState.value.isInternalWorkRunning) return
        resetAllState()
    }

    fun onSnackbarConsumed() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        coordinator.cleanupStaging()
        super.onCleared()
    }

    private fun resetAllState() {
        lastSelectedSource = null
        loadedSession = null
        currentPlanResult = null
        currentTechniques = emptyList()
        currentMatchedExistingByRef = emptyMap()
        allRowItems = emptyList()
        rowOverrides.clear()
        globalTimePolicy = null
        selectedRowSourceReference = null
        savedStateHandle.remove<Any>(SAVED_METADATA_KEY)
        _uiState.value = LegacyImportUiState()
    }

    private fun recalculateInBackground(fallbackMessage: String? = null) {
        val session = loadedSession ?: return
        _uiState.update { it.copy(isPlanStale = true, progressText = "Actualizando previsualización...") }
        viewModelScope.launch(workDispatcher) {
            actionMutex.withLock {
                try {
                    val replanned = coordinator.recalculatePlan(
                        session = session,
                        globalTimePolicy = globalTimePolicy,
                        rowOverrides = rowOverrides.toMap(),
                    )
                    currentTechniques = replanned.existingTechniques
                    currentMatchedExistingByRef = replanned.matchedExistingByRef
                    applyPlanToState(
                        session = session,
                        planResult = replanned.planResult,
                        filter = _uiState.value.activeFilter,
                        snackbarMessage = fallbackMessage,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleFailure(throwable)
                }
            }
        }
    }

    private fun applyPlanToState(
        session: LoadedLegacyPackageSession,
        planResult: LegacyImportPlanningResult,
        filter: LegacyPreviewFilter,
        snackbarMessage: String? = null,
    ) {
        currentPlanResult = planResult
        _uiState.value = buildPreviewUiState(session, planResult, filter).copy(
            snackbarMessage = snackbarMessage,
        )
        persistMetadata(wasPreviewReady = true)
    }

    private fun buildPreviewUiState(
        session: LoadedLegacyPackageSession,
        planResult: LegacyImportPlanningResult,
        filter: LegacyPreviewFilter,
    ): LegacyImportUiState {
        val techniquesById = currentTechniques.associateBy { it.id.value }
        val customNamesById = customNamesMap(planResult)
        val sortedRows = LegacyImportModelsMappers.sortRowsExceptionFirst(planResult.rows)
        val uiRows = sortedRows.map { row ->
            LegacyImportModelsMappers.toRowItemUiModel(
                row = row,
                zoneId = zoneId,
                techniquesById = techniquesById,
                customNamesById = customNamesById,
                existingMatchByRef = currentMatchedExistingByRef,
            )
        }
        allRowItems = uiRows
        val techniqueGroups = LegacyImportModelsMappers.buildUnmappedTechniqueGroups(
            rows = sortedRows,
            rowOverrides = rowOverrides,
            existingTechniques = currentTechniques,
        )
        val summary = LegacyImportModelsMappers.buildSummaryUiModel(
            planningResult = planResult,
            unmappedGroups = techniqueGroups,
        )
        val refreshedDetail = selectedRowSourceReference?.let { selectedRef ->
            planResult.rows.firstOrNull { it.sourceReference == selectedRef }?.let { row ->
                LegacyImportModelsMappers.toRowDetailUiModel(
                    row = row,
                    zoneId = zoneId,
                    techniquesById = techniquesById,
                    customNamesById = customNamesById,
                    existingMatchByRef = currentMatchedExistingByRef,
                )
            }
        }
        val extraWarnings = buildList {
            if (session.preExistingBatchSummary != null && summary.applicableChangesCount == 0) {
                add("Este paquete ya fue importado anteriormente. No hay sesiones nuevas para agregar.")
            }
            if (planResult.plan.totalRowCount == 0) {
                add("El paquete no contiene filas para importar.")
            }
        }
        val technicalDetails = LegacyImportModelsMappers.buildSanitizedTechnicalDetails(
            fileName = session.displayName,
            fileSizeBytes = session.byteSize,
            plan = planResult.plan,
            execution = null,
            error = null,
        )
        return LegacyImportUiState(
            phase = LegacyImportUiPhase.PreviewReady,
            selectedFileName = session.displayName,
            selectedFileSizeBytes = session.byteSize,
            progressText = null,
            globalTimePolicy = globalTimePolicy,
            summary = summary,
            warnings = extraWarnings,
            recoverableError = null,
            fatalError = null,
            activeFilter = filter,
            visibleRows = filterRows(uiRows, filter),
            selectedRowDetail = refreshedDetail,
            techniqueGroups = techniqueGroups,
            existingTechniques = LegacyImportModelsMappers.toTechniqueCandidates(currentTechniques),
            confirmationState = null,
            pendingGlobalMidnightPolicy = null,
            result = null,
            completedBatchId = session.preExistingBatchSummary?.batchId,
            sanitizedTechnicalDetails = technicalDetails,
            showTechnicalDetails = _uiState.value.showTechnicalDetails,
            requestDocumentPicker = false,
            isPlanStale = false,
            restoredPreviewRequiresReselection = false,
        )
    }

    private fun handleFailure(throwable: Throwable) {
        val mappedError = LegacyImportModelsMappers.mapError(throwable)
        val details = LegacyImportModelsMappers.buildSanitizedTechnicalDetails(
            fileName = _uiState.value.selectedFileName ?: loadedSession?.displayName,
            fileSizeBytes = _uiState.value.selectedFileSizeBytes ?: loadedSession?.byteSize,
            plan = currentPlanResult?.plan,
            execution = null,
            error = throwable,
        )
        _uiState.update { state ->
            state.copy(
                phase = LegacyImportUiPhase.Failed,
                progressText = null,
                recoverableError = if (mappedError.isRecoverable) mappedError else null,
                fatalError = if (!mappedError.isRecoverable) mappedError else null,
                confirmationState = null,
                sanitizedTechnicalDetails = details,
                isPlanStale = false,
                isReplacingPackage = false,
                requestDocumentPicker = false,
            )
        }
        persistMetadata(
            wasApplying = false,
            wasPreviewReady = false,
            wasSelectingFile = false,
        )
    }

    private fun restoreProcessDeathStateIfPresent() {
        val restored = savedStateHandle.get<LegacyImportRestorableMetadata>(SAVED_METADATA_KEY) ?: return
        val restoredFilter = runCatching { LegacyPreviewFilter.valueOf(restored.activeFilterName) }
            .getOrDefault(LegacyPreviewFilter.ALL)
        val restoredPolicy = restored.globalTimePolicyName?.let {
            runCatching { LegacyTimePolicy.valueOf(it) }.getOrNull()
        }
        globalTimePolicy = restoredPolicy
        selectedRowSourceReference = restored.selectedSourceReference

        when {
            restored.wasApplying && !restored.packageId.isNullOrBlank() -> {
                _uiState.update {
                    LegacyImportUiState(
                        phase = LegacyImportUiPhase.Applying,
                        selectedFileName = restored.selectedFileName,
                        selectedFileSizeBytes = restored.selectedFileSizeBytes,
                        progressText = "Comprobando en almacenamiento el estado real de la importación anterior...",
                        activeFilter = restoredFilter,
                        globalTimePolicy = restoredPolicy,
                    )
                }
                viewModelScope.launch(workDispatcher) {
                    actionMutex.withLock {
                        try {
                            val persistedBatch = coordinator.findCompletedBatchByPackageId(restored.packageId)
                            if (persistedBatch != null) {
                                _uiState.update { state ->
                                    state.copy(
                                        phase = LegacyImportUiPhase.Completed,
                                        progressText = null,
                                        result = persistedBatch.toRestoredResultUiModel(),
                                        completedBatchId = persistedBatch.batchId,
                                        sanitizedTechnicalDetails = LegacyImportModelsMappers.buildSanitizedTechnicalDetails(
                                            fileName = restored.selectedFileName,
                                            fileSizeBytes = restored.selectedFileSizeBytes,
                                            plan = null,
                                            execution = null,
                                            error = null,
                                        ),
                                    )
                                }
                                persistMetadata(
                                    wasApplying = false,
                                    wasPreviewReady = false,
                                    completedBatchId = persistedBatch.batchId,
                                )
                            } else {
                                _uiState.update { state ->
                                    state.copy(
                                        phase = LegacyImportUiPhase.Failed,
                                        progressText = null,
                                        recoverableError = LegacyImportErrorUiModel(
                                            code = LegacyImportErrorCode.ImportTransactionFailure,
                                            title = "La importación anterior se interrumpió",
                                            dataChangedText = "No se realizó ningún cambio en tus datos.",
                                            guidanceText = "Ancla verificó tu historial y confirmó que la transacción fue revertida. Selecciona nuevamente el archivo si deseas volver a intentarlo.",
                                            canRetry = false,
                                            needsAnotherFile = true,
                                            isRecoverable = true,
                                        ),
                                    )
                                }
                                persistMetadata(wasApplying = false, wasPreviewReady = false)
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (throwable: Throwable) {
                            handleFailure(throwable)
                        }
                    }
                }
            }
            restored.completedBatchId != null && !restored.packageId.isNullOrBlank() -> {
                _uiState.update {
                    LegacyImportUiState(
                        phase = LegacyImportUiPhase.Applying,
                        selectedFileName = restored.selectedFileName,
                        selectedFileSizeBytes = restored.selectedFileSizeBytes,
                        progressText = "Restaurando resultado de la importación...",
                        activeFilter = restoredFilter,
                        globalTimePolicy = restoredPolicy,
                    )
                }
                viewModelScope.launch(workDispatcher) {
                    val persistedBatch = runCatching {
                        coordinator.findCompletedBatchByPackageId(restored.packageId)
                    }.getOrNull()
                    if (persistedBatch != null) {
                        _uiState.update { state ->
                            state.copy(
                                phase = LegacyImportUiPhase.Completed,
                                progressText = null,
                                result = persistedBatch.toRestoredResultUiModel(),
                                completedBatchId = persistedBatch.batchId,
                            )
                        }
                    } else {
                        _uiState.value = LegacyImportUiState(
                            selectedFileName = restored.selectedFileName,
                            selectedFileSizeBytes = restored.selectedFileSizeBytes,
                        )
                    }
                }
            }
            restored.wasPreviewReady -> {
                _uiState.value = LegacyImportUiState(
                    phase = LegacyImportUiPhase.Idle,
                    selectedFileName = restored.selectedFileName,
                    selectedFileSizeBytes = restored.selectedFileSizeBytes,
                    activeFilter = restoredFilter,
                    globalTimePolicy = restoredPolicy,
                    restoredPreviewRequiresReselection = true,
                )
            }
            restored.wasSelectingFile -> {
                _uiState.value = LegacyImportUiState(
                    phase = LegacyImportUiPhase.Idle,
                    activeFilter = restoredFilter,
                    globalTimePolicy = restoredPolicy,
                    snackbarMessage = "La selección anterior se reinició. Puedes volver a elegir el paquete histórico.",
                )
                persistMetadata(
                    wasApplying = false,
                    wasPreviewReady = false,
                    wasSelectingFile = false,
                )
            }
        }
    }

    private fun LegacyImportBatchSummary.toRestoredResultUiModel(): LegacyImportResultUiModel =
        LegacyImportResultUiModel(
            batchId = batchId,
            packageId = packageId,
            importedCount = newSessionCount,
            alreadyExistingCount = skippedRowCount,
            linkedCount = linkedSessionCount,
            skippedCount = skippedRowCount,
            failedCount = rejectedRowCount,
            durationMillis = 0L,
            durationText = "Verificado",
            finalStatusLabel = "Completado y verificado",
            headlineText = "Importación completada. Tus sesiones anteriores permanecen intactas.",
            isVerifiedSuccess = true,
            canOpenHistory = newSessionCount > 0 || linkedSessionCount > 0,
        )

    private fun persistMetadata(
        wasApplying: Boolean = false,
        wasPreviewReady: Boolean = false,
        wasSelectingFile: Boolean = false,
        completedBatchId: String? = _uiState.value.completedBatchId,
    ) {
        val state = _uiState.value
        savedStateHandle[SAVED_METADATA_KEY] = LegacyImportRestorableMetadata(
            packageId = loadedSession?.packageData?.manifest?.packageId
                ?: savedStateHandle.get<LegacyImportRestorableMetadata>(SAVED_METADATA_KEY)?.packageId,
            selectedFileName = state.selectedFileName ?: loadedSession?.displayName,
            selectedFileSizeBytes = state.selectedFileSizeBytes ?: loadedSession?.byteSize,
            activeFilterName = state.activeFilter.name,
            selectedSourceReference = selectedRowSourceReference,
            globalTimePolicyName = globalTimePolicy?.name,
            completedBatchId = completedBatchId,
            wasApplying = wasApplying,
            wasPreviewReady = wasPreviewReady,
            wasSelectingFile = wasSelectingFile,
            lastPlanHash = currentPlanResult?.plan?.importPlanSha256,
        )
    }

    private fun matchingRowReferencesForTechniqueGroup(normalizedKey: String): List<String> {
        val plan = currentPlanResult ?: return emptyList()
        return plan.rows
            .filter { row ->
                row.state != LegacyRowState.ALREADY_IMPORTED &&
                    row.state != LegacyRowState.INVALID &&
                    row.state != LegacyRowState.INCOMPATIBLE &&
                    row.state != LegacyRowState.EXCLUDED &&
                    !row.rawTechniqueName.isNullOrBlank() &&
                    LegacyTextNormalizer.normalizeComparable(row.rawTechniqueName!!) == normalizedKey
            }
            .map { it.sourceReference }
    }

    private fun existingPendingCustomSpecForName(cleanName: String): LegacyCustomTechniqueSpec? {
        val target = LegacyTextNormalizer.normalizeComparable(cleanName)
        return currentPlanResult?.plan?.customTechniquesToCreate?.firstOrNull {
            LegacyTextNormalizer.normalizeComparable(it.displayName) == target
        }
    }

    private fun customNamesMap(plan: LegacyImportPlanningResult): Map<String, String> = buildMap {
        plan.plan.customTechniquesToCreate.forEach { put(it.id, it.displayName) }
        rowOverrides.values.mapNotNull { it.techniqueOverride }
            .filterIsInstance<LegacyTechniqueOverride.CreateCustom>()
            .forEach { put(it.techniqueId, it.displayName) }
    }

    private fun filterRows(
        rows: List<LegacyRowItemUiModel>,
        filter: LegacyPreviewFilter,
    ): List<LegacyRowItemUiModel> = rows.filter { filter in it.filterBuckets }

    companion object {
        const val SAVED_METADATA_KEY = "legacy_import_metadata"

        private val defaultLegacyImportEventLogger: (String) -> Unit = { message ->
            try {
                android.util.Log.i("AnclaLegacyImport", message)
            } catch (_: Throwable) {
                // Ignore when android.util.Log is stubbed in pure JVM unit tests.
            }
        }
    }
}
