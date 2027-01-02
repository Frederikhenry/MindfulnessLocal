package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.model.CreateSessionAggregate
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogDefaults
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.DataContractVersion
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.ObservationSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ManualSessionViewModel(
    private val createSession: CreateSessionUseCase,
    observeActiveSessions: ObserveActiveSessionsUseCase,
    observeCatalogItems: ObserveCatalogItemsUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz"),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase? = null,
    private val ensureDefaultObservationCatalog: EnsureDefaultObservationCatalogUseCase? = null,
    private val createCustomObservationOption: CreateCustomObservationOptionUseCase? = null,
    private val draftStore: ManualSessionDraftStore = NoOpManualSessionDraftStore,
    private val draftDebounceMs: Long = DEFAULT_DRAFT_DEBOUNCE_MS,
    private val listObservationsForSessions: ListObservationsForSessionsUseCase? = null,
    private val adaptivePreferencesStore: AdaptiveUxPreferencesStore = NoOpAdaptiveUxPreferencesStore,
    private val saveAssessment: SaveAssessmentUseCase? = null,
) : ViewModel() {
    private var latestActiveSession: MeditationSession? = null
    private var cachedActiveSessions: List<MeditationSession> = emptyList()
    private var cachedObservationsBySession: Map<bo.com.fdx.mindfulnesslocal.model.MeditationSessionId, List<SessionObservation>> = emptyMap()
    private var pendingRecoveredDraft: ManualSessionDraft? = null
    private var draftSaveJob: Job? = null
    private val initialToday: LocalDate = today()
    private val _uiState = MutableStateFlow(
        ManualSessionUiState(
            selectedDate = initialToday,
            adaptivePreferences = AdaptiveUxPreferences(),
        ),
    )
    val uiState: StateFlow<ManualSessionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(workDispatcher) {
            val loadedPrefs = runCatching { adaptivePreferencesStore.read() }
                .getOrDefault(AdaptiveUxPreferences())
                .normalized()
            val loadedDraft = runCatching { draftStore.read() }.getOrNull()
            _uiState.update { current ->
                val withPrefs = if (current.adaptivePreferences == loadedPrefs) {
                    current
                } else {
                    current.copy(adaptivePreferences = loadedPrefs).withAdaptiveSnapshot()
                }
                if (loadedDraft != null &&
                    loadedDraft.hasMeaningfulContent(initialToday) &&
                    !withPrefs.hasMeaningfulUnsavedContent &&
                    withPrefs.pendingDraftRecovery == null
                ) {
                    pendingRecoveredDraft = loadedDraft
                    withPrefs.copy(
                        pendingDraftRecovery = loadedDraft.toSummary(withPrefs.availableTechniques),
                    )
                } else {
                    withPrefs
                }
            }
        }
        ensureDefaultObservationCatalog?.let { ensure ->
            viewModelScope.launch(workDispatcher) { ensure() }
        }
        observeObservationCatalog?.let { observe ->
            viewModelScope.launch(workDispatcher) {
                observe().catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    _uiState.update { it.copy(reflectionLoadError = "No se pudieron cargar las opciones.") }
                }.collect { options ->
                    _uiState.update { current ->
                        val mappedOptions = options.map { option ->
                            ObservationOptionUiModel(
                                id = option.item.id,
                                name = option.item.displayName,
                                conceptualCategory = option.conceptualCategory,
                                observationCategory = option.conceptualCategory.observationCategory,
                                canonicalKey = option.item.canonicalKey,
                            )
                        }
                        current.copy(
                            observationOptions = mappedOptions,
                            reflectionLoadError = null,
                        ).withAdaptiveSnapshot()
                    }
                }
            }
        }
        viewModelScope.launch(workDispatcher) {
            combine(
                observeActiveSessions(),
                observeCatalogItems(CatalogCategory.TECHNIQUE),
            ) { sessions, techniques ->
                val activeSessions = sessions.filter { it.deletedAt == null }
                latestActiveSession = activeSessions.firstOrNull()
                cachedActiveSessions = activeSessions
                val windowIds = activeSessions
                    .take(AdaptiveRegistrationEngine.RECENT_WINDOW_SIZE)
                    .map { it.id }
                val observationsResult = if (windowIds.isNotEmpty() && listObservationsForSessions != null) {
                    listObservationsForSessions.invoke(windowIds)
                } else {
                    null
                }
                if (observationsResult is DataResult.Success) {
                    cachedObservationsBySession = observationsResult.value
                } else if (windowIds.isEmpty()) {
                    cachedObservationsBySession = emptyMap()
                }
                val recent = activeSessions
                    .asSequence()
                    .take(RecentSessionLimit)
                    .map { session -> session.toRecentUiModel(techniques) }
                    .toList()
                val activeTechniques = techniques
                    .filter { it.isActive }
                    .map { TechniqueUiModel(id = it.id, name = it.displayName) }
                val selectedTechniqueId = _uiState.value.selectedTechniqueId
                val selectedTechniqueStillActive = selectedTechniqueId == null ||
                    activeTechniques.any { it.id.value == selectedTechniqueId }

                _uiState.update {
                    val refreshedDraftSummary = pendingRecoveredDraft?.toSummary(activeTechniques)
                    it.copy(
                        availableTechniques = activeTechniques,
                        recentSessions = recent,
                        selectedTechniqueId = if (selectedTechniqueStillActive) selectedTechniqueId else null,
                        pendingDraftRecovery = if (it.pendingDraftRecovery != null) refreshedDraftSummary else null,
                        isLoading = false,
                        loadError = null,
                        userMessage = if (selectedTechniqueStillActive) it.userMessage else "La técnica fue desactivada.",
                    ).withAdaptiveSnapshot()
                }
            }.catch { throwable ->
                if (throwable is CancellationException) throw throwable
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = "No se pudieron cargar las sesiones.",
                    )
                }
            }.collect { }
        }
    }

    fun onFormEntryModeChanged(mode: FormEntryMode) {
        _uiState.update { it.copy(formEntryMode = mode) }
        onDraftContentPotentiallyChanged()
    }

    fun onBeforeSectionExpandedChanged(expanded: Boolean) {
        _uiState.update { it.copy(isBeforeSectionExpanded = expanded) }
        onDraftContentPotentiallyChanged()
    }

    fun onDuringSectionExpandedChanged(expanded: Boolean) {
        _uiState.update { it.copy(isDuringSectionExpanded = expanded) }
        onDraftContentPotentiallyChanged()
    }

    fun onAfterSectionExpandedChanged(expanded: Boolean) {
        _uiState.update { it.copy(isAfterSectionExpanded = expanded) }
        onDraftContentPotentiallyChanged()
    }

    fun onObservationFilterQueryChanged(query: String) {
        _uiState.update { it.copy(observationFilterQuery = query) }
    }

    fun onStartTimePicked(hour: Int, minute: Int) {
        val formatted = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        onStartTimeChanged(formatted)
    }

    fun onClearGratitudeClicked() {
        onGratitudeChanged("")
    }

    fun onClearObservationRawTextClicked(optionId: String) {
        onObservationRawTextChanged(optionId, "")
    }

    fun onDateChanged(date: LocalDate) {
        _uiState.update { current ->
            val errorMsg = if (current.timeMode == ManualSessionTimeMode.JUST_FINISHED) null else validateDate(date)
            val remainingErrors = current.fieldErrors.filterNot { it.fieldId == FormFieldId.DATE }
            val newErrors = (if (errorMsg != null) {
                remainingErrors + dateFieldError(errorMsg, !current.isBeforeSectionExpanded)
            } else {
                remainingErrors
            }).sortedBy { it.priority }
            current.copy(
                selectedDate = date,
                dateError = errorMsg,
                fieldErrors = newErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, newErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, newErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onDurationChanged(value: String) {
        _uiState.update { current ->
            val validation = validateDuration(value)
            val errorMsg = when (validation) {
                null,
                is DurationValidation.Valid -> null
                is DurationValidation.Invalid -> validation.message
            }
            val remainingErrors = current.fieldErrors.filterNot { it.fieldId == FormFieldId.DURATION }
            val newErrors = (if (errorMsg != null) {
                remainingErrors + durationFieldError(errorMsg, !current.isBeforeSectionExpanded)
            } else {
                remainingErrors
            }).sortedBy { it.priority }
            current.copy(
                durationMinutes = value,
                durationError = errorMsg,
                fieldErrors = newErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, newErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, newErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onDurationPresetSelected(minutes: Int) {
        onDurationChanged(minutes.toString())
    }

    fun onTechniqueChanged(techniqueId: String?) {
        _uiState.update { current ->
            val remainingErrors = current.fieldErrors.filterNot { it.fieldId == FormFieldId.TECHNIQUE }
                .sortedBy { it.priority }
            current.copy(
                selectedTechniqueId = techniqueId,
                techniqueError = null,
                fieldErrors = remainingErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, remainingErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, remainingErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onNoteChanged(value: String) {
        _uiState.update { current ->
            val errorMsg = validateNote(value)
            val remainingErrors = current.fieldErrors.filterNot { it.fieldId == FormFieldId.NOTE }
            val newErrors = (if (errorMsg != null) {
                remainingErrors + noteFieldError(
                    errorMsg,
                    requiresSectionExpansion = current.formEntryMode == FormEntryMode.DETAILED && !current.isAfterSectionExpanded,
                )
            } else {
                remainingErrors
            }).sortedBy { it.priority }
            current.copy(
                note = value,
                noteError = errorMsg,
                fieldErrors = newErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, newErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, newErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onClearNoteClicked() {
        onNoteChanged("")
    }

    fun onTimeModeChanged(mode: ManualSessionTimeMode) {
        _uiState.update { current ->
            val remainingErrors = current.fieldErrors
                .filterNot { it.fieldId == FormFieldId.START_TIME || (mode == ManualSessionTimeMode.JUST_FINISHED && it.fieldId == FormFieldId.DATE) }
                .sortedBy { it.priority }
            val nextDateError = if (mode == ManualSessionTimeMode.JUST_FINISHED) null else current.dateError
            current.copy(
                timeMode = mode,
                dateError = nextDateError,
                timeError = null,
                fieldErrors = remainingErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, remainingErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, remainingErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged()
    }

    fun onStartTimeChanged(value: String) {
        _uiState.update { current ->
            val remainingErrors = current.fieldErrors.filterNot { it.fieldId == FormFieldId.START_TIME }
                .sortedBy { it.priority }
            current.copy(
                startTime = value,
                timeError = null,
                fieldErrors = remainingErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, remainingErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, remainingErrors),
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onUseLastSessionConfigClicked() {
        val last = latestActiveSession
        _uiState.update { current ->
            val resolvedTechniqueId: String?
            val resolvedMinutesText: String?
            if (last != null) {
                resolvedTechniqueId = last.techniqueId?.value?.takeIf { id ->
                    current.availableTechniques.any { it.id.value == id }
                }
                val rawDurationSeconds = last.actualDurationSeconds ?: last.plannedDurationSeconds
                resolvedMinutesText = rawDurationSeconds
                    ?.div(SecondsPerMinute)
                    ?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
                    ?.toString()
            } else {
                val lastRecent = current.recentSessions.firstOrNull() ?: return@update current
                resolvedTechniqueId = current.availableTechniques
                    .firstOrNull { it.name == lastRecent.techniqueText }?.id?.value
                resolvedMinutesText = lastRecent.durationText
                    .replace(Regex("""\D"""), "")
                    .toLongOrNull()
                    ?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
                    ?.toString()
            }

            val remainingErrors = current.fieldErrors.filterNot {
                it.fieldId == FormFieldId.DURATION || it.fieldId == FormFieldId.TECHNIQUE
            }.sortedBy { it.priority }
            current.copy(
                selectedTechniqueId = resolvedTechniqueId,
                durationMinutes = resolvedMinutesText ?: current.durationMinutes,
                durationError = null,
                techniqueError = null,
                fieldErrors = remainingErrors,
                validationSummaryMessage = updatedSummaryIfShown(current.validationSummaryMessage, remainingErrors),
                firstErrorFieldId = updatedFirstErrorIfShown(current.validationSummaryMessage, remainingErrors),
                userMessage = "Configuración base de última sesión aplicada",
                saveError = null,
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onGratitudeChanged(value: String) {
        _uiState.update { it.copy(gratitudeText = value, reflectionError = null, saveError = null) }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onReflectionExpandedChanged(expanded: Boolean) {
        _uiState.update { it.copy(isReflectionExpanded = expanded) }
        onDraftContentPotentiallyChanged()
    }

    fun onObservationToggled(option: ObservationOptionUiModel) {
        _uiState.update { current ->
            val selected = current.selectedObservationIds.toMutableSet()
            val id = option.id.value
            if (!selected.add(id)) {
                selected.remove(id)
            } else if (option.conceptualCategory == ObservationConceptualCategory.DIFFICULTY) {
                val noneId = current.observationOptions.firstOrNull {
                    it.canonicalKey == ObservationCatalogDefaults.NoneDifficultyKey
                }?.id?.value
                if (id == noneId) selected.removeAll(current.observationOptions.filter {
                    it.conceptualCategory == ObservationConceptualCategory.DIFFICULTY && it.id.value != id
                }.map { it.id.value }.toSet()) else if (noneId != null) selected.remove(noneId)
            }
            current.copy(selectedObservationIds = selected, reflectionError = null)
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onObservationRawTextChanged(optionId: String, value: String) {
        _uiState.update { it.copy(observationRawTextById = it.observationRawTextById + (optionId to value)) }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onCustomObservationCategoryChanged(category: ObservationConceptualCategory?) {
        _uiState.update { it.copy(customObservationCategory = category, customObservationName = "", reflectionError = null) }
    }

    fun onCustomObservationNameChanged(value: String) {
        _uiState.update { it.copy(customObservationName = value, reflectionError = null) }
    }

    fun onCreateCustomObservationClicked() {
        val category = _uiState.value.customObservationCategory ?: return
        createCustomObservation(category = category, name = _uiState.value.customObservationName)
    }

    fun onCreateInlineCustomObservationClicked() {
        val state = _uiState.value
        val category = state.allObservationsCategoryFilter ?: state.inlineCustomObservationCategory
        createCustomObservation(category = category, name = state.observationFilterQuery)
    }

    fun onInlineCustomCategoryChanged(category: ObservationConceptualCategory) {
        _uiState.update { it.copy(inlineCustomObservationCategory = category) }
    }

    private fun createCustomObservation(
        category: ObservationConceptualCategory,
        name: String,
    ) {
        val create = createCustomObservationOption ?: return
        viewModelScope.launch(workDispatcher) {
            when (val result = create(uuidGenerator.newCatalogItemId(), category, name)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            customObservationName = "",
                            customObservationCategory = null,
                            observationFilterQuery = "",
                            selectedObservationIds = it.selectedObservationIds + result.value.id.value,
                            reflectionError = null,
                            userMessage = "Opción agregada",
                        )
                    }
                    onDraftContentPotentiallyChanged(promotePendingDraft = true)
                }
                is DataResult.Failure -> _uiState.update {
                    it.copy(
                        reflectionError = when (result.error) {
                            is DataError.ConstraintViolation -> "Ya existe una opción con ese nombre."
                            else -> "Ingresa un nombre breve de hasta 80 caracteres en una línea."
                        },
                    )
                }
            }
        }
    }

    fun onSaveClicked() {
        val current = _uiState.value
        if (current.isSaving) return

        val errors = mutableListOf<FormFieldError>()

        val dateError = if (current.timeMode == ManualSessionTimeMode.JUST_FINISHED) {
            null
        } else {
            validateDate(current.selectedDate)
        }
        if (dateError != null) {
            errors.add(dateFieldError(dateError, !current.isBeforeSectionExpanded))
        }

        val durationValidation = validateDuration(current.durationMinutes)
        val durationError = when (durationValidation) {
            null -> "Ingresá una duración en minutos."
            is DurationValidation.Invalid -> durationValidation.message
            is DurationValidation.Valid -> null
        }

        val temporal = if (durationValidation is DurationValidation.Valid) {
            resolveTemporal(current, durationValidation.minutes * SecondsPerMinute)
        } else {
            validateStartTimeOnly(current)
        }
        val timeError = if (temporal is TemporalResult) temporal.error else temporal as? String
        if (timeError != null) {
            errors.add(startTimeFieldError(timeError, !current.isBeforeSectionExpanded))
        }

        if (durationError != null) {
            errors.add(durationFieldError(durationError, !current.isBeforeSectionExpanded))
        }

        val noteError = validateNote(current.note)
        if (noteError != null) {
            errors.add(
                noteFieldError(
                    errorMsg = noteError,
                    requiresSectionExpansion = current.formEntryMode == FormEntryMode.DETAILED && !current.isAfterSectionExpanded,
                ),
            )
        }

        if (errors.isNotEmpty()) {
            val sortedErrors = errors.sortedBy { it.priority }
            val firstError = sortedErrors.first()
            val summary = buildValidationSummary(sortedErrors)

            _uiState.update {
                it.copy(
                    dateError = dateError,
                    durationError = durationError,
                    timeError = timeError,
                    noteError = noteError,
                    fieldErrors = sortedErrors,
                    validationSummaryMessage = summary,
                    firstErrorFieldId = firstError.fieldId,
                    focusRequestToken = it.focusRequestToken + 1,
                    isBeforeSectionExpanded = if (firstError.section == FormSection.BEFORE_SESSION) true else it.isBeforeSectionExpanded,
                    isDuringSectionExpanded = if (firstError.section == FormSection.DURING_SESSION) true else it.isDuringSectionExpanded,
                    isAfterSectionExpanded = if (firstError.section == FormSection.AFTER_SESSION) true else it.isAfterSectionExpanded,
                    isReflectionExpanded = if (firstError.section == FormSection.DURING_SESSION) true else it.isReflectionExpanded,
                    saveError = null,
                )
            }
            return
        }

        val validDuration = durationValidation as DurationValidation.Valid
        val resolvedTemporal = temporal as TemporalResult
        val cleanedNote = current.note.trim().ifBlank { null }
        val cleanedGratitude = current.gratitudeText.trim().ifBlank { null }
        val selectedTechniqueId = current.selectedTechniqueId?.let { CatalogItemId(it) }
        val now = timeProvider.now()
        val session = MeditationSession(
            id = uuidGenerator.newSessionId(),
            localDate = resolvedTemporal.localDate,
            startedAt = resolvedTemporal.startedAt,
            endedAt = resolvedTemporal.endedAt,
            timePrecision = resolvedTemporal.precision,
            zoneId = zoneId,
            plannedDurationSeconds = null,
            actualDurationSeconds = validDuration.minutes * SecondsPerMinute,
            techniqueId = selectedTechniqueId,
            status = SessionStatus.COMPLETED,
            shortNote = cleanedNote,
            gratitudeText = cleanedGratitude,
            source = RecordSource.MANUAL,
            sourceReference = null,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            schemaVersion = DataContractVersion.Current,
        )

        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch(workDispatcher) {
            val result = createSession(
                CreateSessionAggregate(
                    session = session,
                    assessments = emptyList(),
                    observations = buildObservations(session.id, current, now),
                    tagIds = emptyList(),
                ),
            )
            when (result) {
                is DataResult.Success -> {
                    draftSaveJob?.cancel()
                    pendingRecoveredDraft = null
                    runCatching { draftStore.clear() }
                    _uiState.update {
                        val prompt = if (saveAssessment != null) {
                            PostSaveAssessmentPrompt(
                                sessionId = session.id,
                                sessionSummaryText = "${validDuration.minutes} min · ${session.localDate.format(DateFormatter)}",
                            )
                        } else {
                            null
                        }
                        it.copy(
                            selectedDate = today(),
                            timeMode = ManualSessionTimeMode.DATE_ONLY,
                            startTime = "",
                            durationMinutes = "",
                            selectedTechniqueId = null,
                            note = "",
                            gratitudeText = "",
                            isReflectionExpanded = false,
                            selectedObservationIds = emptySet(),
                            observationRawTextById = emptyMap(),
                            customObservationCategory = null,
                            customObservationName = "",
                            observationFilterQuery = "",
                            isSaving = false,
                            dateError = null,
                            durationError = null,
                            timeError = null,
                            noteError = null,
                            techniqueError = null,
                            reflectionError = null,
                            fieldErrors = emptyList(),
                            validationSummaryMessage = null,
                            firstErrorFieldId = null,
                            pendingDraftRecovery = null,
                            showDraftSummaryDialog = false,
                            showDiscardDraftConfirmation = false,
                            hasMeaningfulUnsavedContent = false,
                            draftSavedAtEpochMs = null,
                            postSaveAssessmentPrompt = prompt,
                            externalPrefillSource = null,
                            saveError = null,
                            userMessage = "Sesión guardada",
                        )
                    }
                }

                is DataResult.Failure -> {
                    flushDraftNow()
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveError = result.error.toUserMessage(),
                        )
                    }
                }
            }
        }
    }

    fun onJumpToNextErrorClicked() {
        _uiState.update { current ->
            val sortedErrors = current.fieldErrors.sortedBy { it.priority }
            if (sortedErrors.isEmpty()) return@update current
            val currentIdx = sortedErrors.indexOfFirst { it.fieldId == current.firstErrorFieldId }
            val nextError = sortedErrors[(currentIdx + 1) % sortedErrors.size]
            current.copy(
                firstErrorFieldId = nextError.fieldId,
                focusRequestToken = current.focusRequestToken + 1,
                isBeforeSectionExpanded = if (nextError.section == FormSection.BEFORE_SESSION) true else current.isBeforeSectionExpanded,
                isDuringSectionExpanded = if (nextError.section == FormSection.DURING_SESSION) true else current.isDuringSectionExpanded,
                isAfterSectionExpanded = if (nextError.section == FormSection.AFTER_SESSION) true else current.isAfterSectionExpanded,
                isReflectionExpanded = if (nextError.section == FormSection.DURING_SESSION) true else current.isReflectionExpanded,
            )
        }
    }

    fun onContinueDraftClicked() {
        val draft = pendingRecoveredDraft ?: return
        pendingRecoveredDraft = null
        val restoredDate = draft.parsedSelectedDate() ?: today()
        val restoredTimeMode = draft.parsedTimeMode()
        val restoredMode = draft.parsedFormEntryMode()
        _uiState.update { current ->
            val restoredTechniqueId = draft.selectedTechniqueId?.takeIf { id ->
                current.availableTechniques.isEmpty() || current.availableTechniques.any { it.id.value == id }
            }
            val techniqueNotice = if (draft.selectedTechniqueId != null &&
                current.availableTechniques.isNotEmpty() &&
                restoredTechniqueId == null
            ) {
                "Borrador restaurado (la técnica anterior fue desactivada)."
            } else {
                null
            }
            current.copy(
                selectedDate = restoredDate,
                timeMode = restoredTimeMode,
                startTime = draft.startTime,
                durationMinutes = draft.durationMinutes,
                selectedTechniqueId = restoredTechniqueId,
                selectedObservationIds = draft.selectedObservationIds.toSet(),
                observationRawTextById = draft.observationRawTextById,
                note = draft.note,
                gratitudeText = draft.gratitudeText,
                formEntryMode = restoredMode,
                isReflectionExpanded = draft.isReflectionExpanded || draft.selectedObservationIds.isNotEmpty() || draft.gratitudeText.isNotBlank(),
                isBeforeSectionExpanded = draft.isBeforeSectionExpanded,
                isDuringSectionExpanded = draft.isDuringSectionExpanded,
                isAfterSectionExpanded = draft.isAfterSectionExpanded,
                pendingDraftRecovery = null,
                showDraftSummaryDialog = false,
                showDiscardDraftConfirmation = false,
                hasMeaningfulUnsavedContent = draft.hasMeaningfulContent(today()),
                draftSavedAtEpochMs = draft.updatedAtEpochMs,
                userMessage = techniqueNotice,
            )
        }
    }

    fun onViewDraftSummaryClicked() {
        if (pendingRecoveredDraft == null) return
        _uiState.update { it.copy(showDraftSummaryDialog = true) }
    }

    fun onDismissDraftSummaryClicked() {
        _uiState.update { it.copy(showDraftSummaryDialog = false) }
    }

    fun onRequestDiscardDraftClicked() {
        if (pendingRecoveredDraft == null && !_uiState.value.hasMeaningfulUnsavedContent) return
        _uiState.update { it.copy(showDiscardDraftConfirmation = true) }
    }

    fun onDismissDiscardDraftClicked() {
        _uiState.update { it.copy(showDiscardDraftConfirmation = false) }
    }

    fun onConfirmDiscardDraftClicked() {
        draftSaveJob?.cancel()
        pendingRecoveredDraft = null
        viewModelScope.launch(workDispatcher) {
            runCatching { draftStore.clear() }
        }
        _uiState.update { current ->
            current.copy(
                selectedDate = today(),
                timeMode = ManualSessionTimeMode.DATE_ONLY,
                startTime = "",
                durationMinutes = "",
                selectedTechniqueId = null,
                note = "",
                gratitudeText = "",
                isReflectionExpanded = false,
                selectedObservationIds = emptySet(),
                observationRawTextById = emptyMap(),
                customObservationCategory = null,
                customObservationName = "",
                observationFilterQuery = "",
                dateError = null,
                timeError = null,
                durationError = null,
                noteError = null,
                techniqueError = null,
                reflectionError = null,
                fieldErrors = emptyList(),
                validationSummaryMessage = null,
                firstErrorFieldId = null,
                pendingDraftRecovery = null,
                showDraftSummaryDialog = false,
                showDiscardDraftConfirmation = false,
                hasMeaningfulUnsavedContent = false,
                draftSavedAtEpochMs = null,
                externalPrefillSource = null,
                saveError = null,
                userMessage = "Borrador descartado",
            )
        }
    }

    fun flushDraftNow() {
        draftSaveJob?.cancel()
        if (pendingRecoveredDraft != null) return
        persistDraftSnapshot(_uiState.value)
    }

    override fun onCleared() {
        flushDraftNow()
        super.onCleared()
    }

    fun onApplyFrequentPatternClicked() {
        val pattern = _uiState.value.frequentPatternSuggestion ?: return
        _uiState.update { current ->
            current.copy(
                selectedTechniqueId = pattern.techniqueId,
                durationMinutes = pattern.durationMinutes.toString(),
                selectedObservationIds = (current.selectedObservationIds + pattern.observationOptionIds).toSet(),
                durationError = null,
                userMessage = "Patrón habitual de ${pattern.techniqueName} cargado (${pattern.durationMinutes} min)",
            ).withAdaptiveSnapshot()
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onQuick5MinSessionClicked() {
        _uiState.update { current ->
            current.copy(
                durationMinutes = "5",
                durationError = null,
                userMessage = "Duración establecida en 5 min",
            ).withAdaptiveSnapshot()
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onApplySuggestedTechniqueClicked() {
        val suggested = _uiState.value.suggestedTechnique ?: return
        onTechniqueChanged(suggested.id)
    }

    fun onApplyLastUsedTechniqueClicked() {
        val last = _uiState.value.lastUsedTechnique ?: return
        onTechniqueChanged(last.id)
    }

    fun onApplyFavoriteTechniqueClicked() {
        val favorite = _uiState.value.favoriteTechnique ?: return
        onTechniqueChanged(favorite.id)
    }

    fun applyExternalPrefill(
        durationMinutes: Int?,
        techniqueQuery: String?,
        shortNote: String?,
        gratitudeText: String?,
        sourceLabel: String? = null,
    ) {
        _uiState.update { current ->
            val resolvedDuration = durationMinutes
                ?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
                ?.toString()
                ?: current.durationMinutes
            val resolvedTechniqueId = resolveExternalTechniqueId(
                techniques = current.availableTechniques,
                query = techniqueQuery,
            ) ?: current.selectedTechniqueId
            val resolvedNote = shortNote?.take(MaxNoteCharacters) ?: current.note
            val resolvedGratitude = gratitudeText ?: current.gratitudeText
            val resolvedSource = sourceLabel?.takeIf { it.isNotBlank() } ?: "app externa"
            current.copy(
                selectedDate = today(),
                timeMode = ManualSessionTimeMode.JUST_FINISHED,
                durationMinutes = resolvedDuration,
                selectedTechniqueId = resolvedTechniqueId,
                note = resolvedNote,
                gratitudeText = resolvedGratitude,
                isReflectionExpanded = current.isReflectionExpanded || !gratitudeText.isNullOrBlank(),
                durationError = null,
                noteError = null,
                techniqueError = null,
                saveError = null,
                pendingDraftRecovery = null,
                externalPrefillSource = resolvedSource,
                userMessage = null,
            ).withAdaptiveSnapshot()
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    private fun resolveExternalTechniqueId(
        techniques: List<TechniqueUiModel>,
        query: String?,
    ): String? {
        val normalizedQuery = normalizeMatchToken(query) ?: return null
        techniques.firstOrNull { it.id.value.equals(query?.trim(), ignoreCase = true) }?.let { return it.id.value }
        techniques.firstOrNull { normalizeMatchToken(it.name) == normalizedQuery }?.let { return it.id.value }
        return techniques.firstOrNull { item ->
            val candidate = normalizeMatchToken(item.name) ?: return@firstOrNull false
            candidate.contains(normalizedQuery) || normalizedQuery.contains(candidate)
        }?.id?.value
    }

    private fun normalizeMatchToken(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return Regex("""\p{M}+""").replace(normalized, "")
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    fun onToggleCategoryExpanded(category: ObservationConceptualCategory) {
        _uiState.update { current ->
            val next = if (category in current.expandedObservationCategories) {
                current.expandedObservationCategories - category
            } else {
                current.expandedObservationCategories + category
            }
            current.copy(expandedObservationCategories = next)
        }
    }

    fun onCompleteExperienceClicked() {
        _uiState.update { current ->
            current.copy(
                formEntryMode = FormEntryMode.DETAILED,
                isReflectionExpanded = true,
                isDuringSectionExpanded = true,
                isAfterSectionExpanded = true,
            )
        }
        onDraftContentPotentiallyChanged()
    }

    fun onViewAllOptionsFromQuickClicked() {
        _uiState.update { current ->
            current.copy(
                observationFilterQuery = "",
                allObservationsCategoryFilter = null,
                reflectionError = null,
                showAllObservationsSheet = true,
            )
        }
    }

    fun onDismissAllObservationsSheet() {
        _uiState.update {
            it.copy(
                showAllObservationsSheet = false,
                customObservationCategory = null,
                customObservationName = "",
                reflectionError = null,
            )
        }
    }

    fun onAllObservationsCategoryFilterChanged(category: ObservationConceptualCategory?) {
        _uiState.update { current ->
            current.copy(
                allObservationsCategoryFilter = category,
                inlineCustomObservationCategory = category ?: current.inlineCustomObservationCategory,
            )
        }
    }

    fun onRequestRepeatLastObservationsClicked() {
        if (_uiState.value.lastSessionObservationPreview == null) return
        _uiState.update { it.copy(showRepeatLastObservationsPreview = true) }
    }

    fun onDismissRepeatLastObservationsPreview() {
        _uiState.update { it.copy(showRepeatLastObservationsPreview = false) }
    }

    fun onConfirmRepeatLastObservationsClicked() {
        val preview = _uiState.value.lastSessionObservationPreview ?: return
        _uiState.update { current ->
            val availableIds = current.observationOptions.map { it.id.value }.toSet()
            val merged = (current.selectedObservationIds + preview.optionIds.filter { it in availableIds }).toMutableSet()
            val noneId = current.observationOptions.firstOrNull {
                it.canonicalKey == ObservationCatalogDefaults.NoneDifficultyKey
            }?.id?.value
            val hasSpecificDifficulty = current.observationOptions.any {
                it.id.value in merged &&
                    it.conceptualCategory == ObservationConceptualCategory.DIFFICULTY &&
                    it.canonicalKey != ObservationCatalogDefaults.NoneDifficultyKey
            }
            if (hasSpecificDifficulty && noneId != null) {
                merged.remove(noneId)
            }
            current.copy(
                selectedObservationIds = merged,
                isReflectionExpanded = true,
                showRepeatLastObservationsPreview = false,
                userMessage = "Observaciones de la última sesión aplicadas (sin notas personales)",
            )
        }
        onDraftContentPotentiallyChanged(promotePendingDraft = true)
    }

    fun onOpenCustomizeRegistrationClicked() {
        _uiState.update { it.copy(showCustomizeRegistrationDialog = true) }
    }

    fun onDismissCustomizeRegistrationClicked() {
        _uiState.update { it.copy(showCustomizeRegistrationDialog = false) }
    }

    fun onSuggestionsEnabledChanged(enabled: Boolean) {
        updateAdaptivePreferences { it.copy(suggestionsEnabled = enabled) }
    }

    fun onFavoriteTechniqueSelected(techniqueId: String?) {
        val validId = techniqueId?.takeIf { id -> _uiState.value.availableTechniques.any { it.id.value == id } }
        updateAdaptivePreferences { it.copy(favoriteTechniqueId = validId) }
    }

    fun onFavoriteDurationSelected(minutes: Int?) {
        val valid = minutes?.takeIf { it in MinDurationMinutes..MaxDurationMinutes }
        updateAdaptivePreferences { it.copy(favoriteDurationMinutes = valid) }
    }

    fun onToggleFavoriteObservationClicked(observationId: String) {
        updateAdaptivePreferences { prefs ->
            val current = prefs.favoriteObservationIds.toMutableList()
            if (observationId in current) {
                current.remove(observationId)
            } else {
                current.add(observationId)
            }
            prefs.copy(favoriteObservationIds = current)
        }
    }

    fun onDismissWelcomeClicked() {
        updateAdaptivePreferences { it.copy(dismissedWelcome = true) }
    }

    fun onDismissPostSaveAssessmentPrompt() {
        _uiState.update { it.copy(postSaveAssessmentPrompt = null) }
    }

    fun onPostSaveStressChanged(score: Int?) {
        updatePostSavePrompt { it.copy(stressScore = score?.coerceIn(0, 10), error = null) }
    }

    fun onPostSaveEnergyChanged(score: Int?) {
        updatePostSavePrompt { it.copy(energyScore = score?.coerceIn(0, 10), error = null) }
    }

    fun onPostSaveFocusChanged(score: Int?) {
        updatePostSavePrompt { it.copy(focusScore = score?.coerceIn(0, 10), error = null) }
    }

    fun onSavePostSaveAssessmentClicked() {
        val currentPrompt = _uiState.value.postSaveAssessmentPrompt ?: return
        if (currentPrompt.isSaving) return
        if (!currentPrompt.hasAnyScore) {
            updatePostSavePrompt {
                it.copy(error = "Elige al menos un valor (0 también cuenta) o toca \"Ahora no\".")
            }
            return
        }
        val useCase = saveAssessment ?: run {
            updatePostSavePrompt { it.copy(error = "No se pudo guardar en este momento.") }
            return
        }
        val now = timeProvider.now()
        val assessment = try {
            SessionAssessment(
                id = uuidGenerator.newAssessmentId(),
                sessionId = currentPrompt.sessionId,
                moment = AssessmentMoment.AFTER,
                moodScore = null,
                stressScore = currentPrompt.stressScore,
                anxietyScore = null,
                energyScore = currentPrompt.energyScore,
                mentalNoiseScore = null,
                focusScore = currentPrompt.focusScore,
                createdAt = now,
                updatedAt = now,
            )
        } catch (_: IllegalArgumentException) {
            updatePostSavePrompt { it.copy(error = "Revisa los valores elegidos (0 a 10).") }
            return
        }
        updatePostSavePrompt { it.copy(isSaving = true, error = null) }
        viewModelScope.launch(workDispatcher) {
            when (val result = useCase(assessment)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            postSaveAssessmentPrompt = null,
                            userMessage = "Evaluación posterior guardada",
                        )
                    }
                }

                is DataResult.Failure -> {
                    updatePostSavePrompt {
                        it.copy(isSaving = false, error = result.error.toUserMessage())
                    }
                }
            }
        }
    }

    private fun updatePostSavePrompt(transform: (PostSaveAssessmentPrompt) -> PostSaveAssessmentPrompt) {
        _uiState.update { current ->
            val prompt = current.postSaveAssessmentPrompt ?: return@update current
            current.copy(postSaveAssessmentPrompt = transform(prompt))
        }
    }

    fun onResetPersonalizationClicked() {
        val resetPrefs = AdaptiveUxPreferences()
        _uiState.update { current ->
            current.copy(
                adaptivePreferences = resetPrefs,
                expandedObservationCategories = emptySet(),
                userMessage = "Personalización local restablecida",
            ).withAdaptiveSnapshot()
        }
        viewModelScope.launch(workDispatcher) {
            runCatching { adaptivePreferencesStore.reset() }
        }
    }

    private fun updateAdaptivePreferences(transform: (AdaptiveUxPreferences) -> AdaptiveUxPreferences) {
        val next = transform(_uiState.value.adaptivePreferences).normalized()
        _uiState.update { current ->
            current.copy(adaptivePreferences = next).withAdaptiveSnapshot()
        }
        viewModelScope.launch(workDispatcher) {
            runCatching { adaptivePreferencesStore.save(next) }
        }
    }

    private fun ManualSessionUiState.withAdaptiveSnapshot(): ManualSessionUiState {
        val snapshot = AdaptiveRegistrationEngine.compute(
            activeSessions = cachedActiveSessions,
            observationsBySessionId = cachedObservationsBySession,
            availableTechniques = availableTechniques,
            observationOptions = observationOptions,
            preferences = adaptivePreferences,
            today = today(),
        )
        return copy(
            commonDurations = snapshot.adaptiveDurations,
            suggestedTechnique = snapshot.suggestedTechnique,
            lastUsedTechnique = snapshot.lastUsedTechnique,
            favoriteTechnique = snapshot.favoriteTechnique,
            frequentPatternSuggestion = snapshot.frequentPatternSuggestion,
            recommendedDurationMinutes = snapshot.recommendedDurationMinutes,
            durationReason = snapshot.durationReason,
            observationTiersByCategory = snapshot.observationTiersByCategory,
            quickFrequentObservations = snapshot.quickFrequentObservations,
            lastSessionObservationPreview = snapshot.lastSessionObservationPreview,
            practicePulse = snapshot.practicePulse,
        )
    }

    private fun onDraftContentPotentiallyChanged(promotePendingDraft: Boolean = false) {
        val todayDate = today()
        val current = _uiState.value
        if (promotePendingDraft && pendingRecoveredDraft != null) {
            val editedMeaningful = current.toDraft(timeProvider.now().toEpochMilli()).hasMeaningfulContent(todayDate)
            if (editedMeaningful) {
                pendingRecoveredDraft = null
                _uiState.update { it.copy(pendingDraftRecovery = null, showDraftSummaryDialog = false) }
            }
        }
        val effective = _uiState.value
        val meaningful = effective.toDraft(timeProvider.now().toEpochMilli()).hasMeaningfulContent(todayDate)
        _uiState.update { it.copy(hasMeaningfulUnsavedContent = meaningful) }
        if (pendingRecoveredDraft != null) return
        scheduleDraftSave()
    }

    private fun scheduleDraftSave() {
        draftSaveJob?.cancel()
        if (draftStore === NoOpManualSessionDraftStore) return
        draftSaveJob = viewModelScope.launch(workDispatcher) {
            if (draftDebounceMs > 0L) {
                delay(draftDebounceMs)
            }
            persistDraftSnapshot(_uiState.value)
        }
    }

    private fun persistDraftSnapshot(state: ManualSessionUiState) {
        if (draftStore === NoOpManualSessionDraftStore) return
        val nowMs = timeProvider.now().toEpochMilli()
        val draft = state.toDraft(nowMs)
        if (draft.hasMeaningfulContent(today())) {
            runCatching { draftStore.save(draft) }
            _uiState.update { it.copy(hasMeaningfulUnsavedContent = true, draftSavedAtEpochMs = nowMs) }
        } else {
            runCatching { draftStore.clear() }
            _uiState.update { it.copy(hasMeaningfulUnsavedContent = false, draftSavedAtEpochMs = null) }
        }
    }

    private fun ManualSessionUiState.toDraft(updatedAtEpochMs: Long): ManualSessionDraft =
        ManualSessionDraft(
            draftVersion = ManualSessionDraft.CURRENT_VERSION,
            updatedAtEpochMs = updatedAtEpochMs,
            selectedDate = selectedDate.toString(),
            timeMode = timeMode.name,
            startTime = startTime,
            durationMinutes = durationMinutes,
            selectedTechniqueId = selectedTechniqueId,
            selectedObservationIds = selectedObservationIds.sorted(),
            observationRawTextById = observationRawTextById.filterValues { it.isNotBlank() },
            note = note,
            gratitudeText = gratitudeText,
            formEntryMode = formEntryMode.name,
            isReflectionExpanded = isReflectionExpanded,
            isBeforeSectionExpanded = isBeforeSectionExpanded,
            isDuringSectionExpanded = isDuringSectionExpanded,
            isAfterSectionExpanded = isAfterSectionExpanded,
        )

    private fun ManualSessionDraft.toSummary(techniques: List<TechniqueUiModel>): DraftRecoverySummary {
        val dateText = parsedSelectedDate()?.format(DateFormatter) ?: selectedDate
        val durationText = durationMinutes.trim().takeIf { it.isNotEmpty() }?.let { "$it min" }
        val techniqueText = selectedTechniqueId?.let { id ->
            techniques.firstOrNull { it.id.value == id }?.name
        } ?: if (selectedTechniqueId == null) "Sin especificar" else "Técnica guardada"
        val timeText = when (parsedTimeMode()) {
            ManualSessionTimeMode.JUST_FINISHED -> "Acabo de terminar"
            ManualSessionTimeMode.CHOOSE_DATE_TIME -> startTime.trim().ifEmpty { "Hora pendiente" }
            ManualSessionTimeMode.DATE_ONLY -> null
        }
        val modeLabel = if (parsedFormEntryMode() == FormEntryMode.DETAILED) "Detallado" else "Rápido"
        return DraftRecoverySummary(
            updatedAtEpochMs = updatedAtEpochMs,
            dateText = dateText,
            timeText = timeText,
            durationText = durationText,
            techniqueText = techniqueText,
            observationsCount = selectedObservationIds.size,
            hasNote = note.isNotBlank(),
            hasGratitude = gratitudeText.isNotBlank(),
            modeLabel = modeLabel,
        )
    }

    fun onMessageConsumed() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun today(): LocalDate = timeProvider.now().atZone(zoneId).toLocalDate()

    private fun buildObservations(
        sessionId: bo.com.fdx.mindfulnesslocal.model.MeditationSessionId,
        state: ManualSessionUiState,
        now: java.time.Instant,
    ): List<SessionObservation> {
        val selectedOptions = state.observationOptions.filter { it.id.value in state.selectedObservationIds }
        val hasSpecificDifficulty = selectedOptions.any {
            it.conceptualCategory == ObservationConceptualCategory.DIFFICULTY &&
                it.canonicalKey != ObservationCatalogDefaults.NoneDifficultyKey
        }
        return selectedOptions
            .filterNot {
                hasSpecificDifficulty && it.canonicalKey == ObservationCatalogDefaults.NoneDifficultyKey
            }
            .map {
                val rawText = state.observationRawTextById[it.id.value]?.trim()?.ifBlank { null }
                SessionObservation(
                    id = uuidGenerator.newObservationId(),
                    sessionId = sessionId,
                    category = it.observationCategory,
                    catalogItemId = it.id,
                    rawText = rawText,
                    isPrimary = false,
                    intensity = null,
                    source = if (rawText == null) ObservationSource.CATALOG else ObservationSource.MIXED,
                    createdAt = now,
                )
            }
    }

    private fun validateStartTimeOnly(state: ManualSessionUiState): String? {
        if (state.timeMode != ManualSessionTimeMode.CHOOSE_DATE_TIME) return null
        val trimmed = state.startTime.trim()
        if (trimmed.isBlank()) return "Ingresá la hora de inicio en formato HH:mm (ej. 07:30)."
        val parsed = parseStartTimeOrNull(trimmed)
            ?: return "Usá formato HH:mm válido, por ejemplo 07:30."
        val started = state.selectedDate.atTime(parsed).atZone(zoneId).toInstant()
        return if (started.isAfter(timeProvider.now())) "La hora no puede ser futura." else null
    }

    private fun parseStartTimeOrNull(raw: String): LocalTime? {
        val match = TimePattern.matchEntire(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    private fun resolveTemporal(state: ManualSessionUiState, durationSeconds: Long): TemporalResult {
        val now = timeProvider.now()
        return when (state.timeMode) {
            ManualSessionTimeMode.DATE_ONLY -> TemporalResult(state.selectedDate, null, null, TimePrecision.DATE_ONLY, null)
            ManualSessionTimeMode.JUST_FINISHED -> {
                val ended = now
                val started = ended.minusSeconds(durationSeconds)
                TemporalResult(started.atZone(zoneId).toLocalDate(), started, ended, TimePrecision.DATE_TIME, null)
            }
            ManualSessionTimeMode.CHOOSE_DATE_TIME -> {
                val trimmed = state.startTime.trim()
                if (trimmed.isBlank()) {
                    TemporalResult(
                        state.selectedDate,
                        null,
                        null,
                        TimePrecision.DATE_TIME,
                        "Ingresá la hora de inicio en formato HH:mm (ej. 07:30).",
                    )
                } else {
                    val parsed = parseStartTimeOrNull(trimmed)
                    if (parsed == null) {
                        TemporalResult(
                            state.selectedDate,
                            null,
                            null,
                            TimePrecision.DATE_TIME,
                            "Usá formato HH:mm válido, por ejemplo 07:30.",
                        )
                    } else {
                        val started = state.selectedDate.atTime(parsed).atZone(zoneId).toInstant()
                        val ended = started.plusSeconds(durationSeconds)
                        if (started.isAfter(now) || ended.isAfter(now)) {
                            TemporalResult(
                                state.selectedDate,
                                null,
                                null,
                                TimePrecision.DATE_TIME,
                                "La hora no puede ser futura.",
                            )
                        } else {
                            TemporalResult(state.selectedDate, started, ended, TimePrecision.DATE_TIME, null)
                        }
                    }
                }
            }
        }
    }

    private fun dateFieldError(errorMsg: String, requiresSectionExpansion: Boolean): FormFieldError =
        FormFieldError(
            code = "FUTURE_DATE",
            section = FormSection.BEFORE_SESSION,
            fieldId = FormFieldId.DATE,
            visibleMessage = errorMsg,
            priority = PriorityDate,
            recoveryAction = "Elige la fecha de hoy o una fecha anterior.",
            requiresSectionExpansion = requiresSectionExpansion,
            requiresKeyboardFocus = false,
        )

    private fun startTimeFieldError(errorMsg: String, requiresSectionExpansion: Boolean): FormFieldError =
        FormFieldError(
            code = "INVALID_TIME",
            section = FormSection.BEFORE_SESSION,
            fieldId = FormFieldId.START_TIME,
            visibleMessage = errorMsg,
            priority = PriorityStartTime,
            recoveryAction = "Ingresa una hora de inicio válida (HH:mm).",
            requiresSectionExpansion = requiresSectionExpansion,
            requiresKeyboardFocus = true,
        )

    private fun durationFieldError(errorMsg: String, requiresSectionExpansion: Boolean): FormFieldError =
        FormFieldError(
            code = "INVALID_DURATION",
            section = FormSection.BEFORE_SESSION,
            fieldId = FormFieldId.DURATION,
            visibleMessage = errorMsg,
            priority = PriorityDuration,
            recoveryAction = "Selecciona cuánto duró la sesión.",
            requiresSectionExpansion = requiresSectionExpansion,
            requiresKeyboardFocus = true,
        )

    private fun noteFieldError(errorMsg: String, requiresSectionExpansion: Boolean): FormFieldError =
        FormFieldError(
            code = "NOTE_TOO_LONG",
            section = FormSection.AFTER_SESSION,
            fieldId = FormFieldId.NOTE,
            visibleMessage = errorMsg,
            priority = PriorityNote,
            recoveryAction = "Acorta la nota a 500 caracteres o menos.",
            requiresSectionExpansion = requiresSectionExpansion,
            requiresKeyboardFocus = true,
        )

    private fun updatedSummaryIfShown(
        currentSummary: String?,
        errors: List<FormFieldError>,
    ): String? {
        if (currentSummary == null || errors.isEmpty()) return null
        return buildValidationSummary(errors)
    }

    private fun updatedFirstErrorIfShown(
        currentSummary: String?,
        errors: List<FormFieldError>,
    ): FormFieldId? {
        if (currentSummary == null || errors.isEmpty()) return null
        return errors.minByOrNull { it.priority }?.fieldId
    }

    private fun buildValidationSummary(sortedErrors: List<FormFieldError>): String {
        val firstError = sortedErrors.first()
        return if (sortedErrors.size == 1) {
            when (firstError.fieldId) {
                FormFieldId.DURATION -> "No se pudo guardar todavía. Falta completar 1 dato obligatorio: duración."
                FormFieldId.DATE -> "No se pudo guardar todavía. La fecha no puede estar en el futuro."
                FormFieldId.START_TIME -> "No se pudo guardar todavía. Revisa la hora ingresada."
                FormFieldId.NOTE -> "No se pudo guardar todavía. La nota puede tener hasta 500 caracteres."
                else -> "No se pudo guardar todavía. Falta completar 1 dato obligatorio."
            }
        } else {
            val mandatoryErrorCount = sortedErrors.count {
                it.fieldId == FormFieldId.DATE ||
                    it.fieldId == FormFieldId.START_TIME ||
                    it.fieldId == FormFieldId.DURATION
            }
            if (mandatoryErrorCount >= 2 || mandatoryErrorCount == sortedErrors.size) {
                "Faltan ${sortedErrors.size} datos obligatorios. Te llevamos al primero."
            } else {
                "Hay ${sortedErrors.size} campos por corregir. Te llevamos al primero."
            }
        }
    }

    private data class TemporalResult(
        val localDate: LocalDate,
        val startedAt: java.time.Instant?,
        val endedAt: java.time.Instant?,
        val precision: TimePrecision,
        val error: String?,
    )

    private fun validateDate(date: LocalDate): String? =
        if (date.isAfter(today())) "La fecha no puede ser futura." else null

    private fun validateDuration(value: String): DurationValidation? {
        val text = value.trim()
        if (text.isBlank()) return null
        if (!text.matches(WholeNumberPattern)) {
            return DurationValidation.Invalid("Usá minutos enteros entre 1 y 1440.")
        }
        val minutes = text.toLongOrNull()
            ?: return DurationValidation.Invalid("Usá minutos enteros entre 1 y 1440.")
        return if (minutes in MinDurationMinutes..MaxDurationMinutes) {
            DurationValidation.Valid(minutes)
        } else {
            DurationValidation.Invalid("Usá minutos enteros entre 1 y 1440.")
        }
    }

    private fun validateNote(value: String): String? =
        if (value.length > MaxNoteCharacters) "La nota puede tener hasta 500 caracteres." else null

    private fun MeditationSession.toRecentUiModel(techniques: List<CatalogItem>): RecentSessionUiModel {
        val technique = techniqueId?.let { id -> techniques.firstOrNull { it.id == id } }
        val techniqueText = when {
            techniqueId == null -> "Sin especificar"
            technique != null -> technique.displayName
            else -> "Técnica no disponible"
        }
        val durationMinutes = actualDurationSeconds?.div(SecondsPerMinute) ?: 0
        val notePreview = shortNote?.trim()?.ifBlank { null }?.let {
            if (it.length > MaxNotePreviewCharacters) it.take(MaxNotePreviewCharacters).trimEnd() else it
        }
        return RecentSessionUiModel(
            id = id,
            date = localDate,
            dateText = localDate.format(DateFormatter),
            timeText = startedAt?.atZone(zoneId)?.toLocalTime()?.format(TimeFormatter),
            durationText = "$durationMinutes min",
            techniqueText = techniqueText,
            notePreview = notePreview,
        )
    }

    private fun DataError.toUserMessage(): String = when (this) {
        is DataError.InvalidData -> "Revisa los datos ingresados."
        is DataError.Conflict,
        is DataError.ConstraintViolation -> "No se pudo guardar porque existe un conflicto con los datos."
        is DataError.NotFound -> "No se encontró la información necesaria."
        is DataError.StorageFailure -> "No se pudo guardar en el dispositivo."
        is DataError.MappingFailure -> "No se pudo interpretar la información almacenada."
    }

    private sealed class DurationValidation {
        data class Valid(val minutes: Long) : DurationValidation()
        data class Invalid(val message: String) : DurationValidation()
    }

    private companion object {
        const val DEFAULT_DRAFT_DEBOUNCE_MS = 400L
        const val PriorityDate = 1
        const val PriorityStartTime = 2
        const val PriorityDuration = 3
        const val PriorityNote = 7
        const val RecentSessionLimit = 20
        const val SecondsPerMinute = 60L
        const val MinDurationMinutes = 1L
        const val MaxDurationMinutes = 1440L
        const val MaxNoteCharacters = 500
        const val MaxNotePreviewCharacters = 80
        val WholeNumberPattern = Regex("""\d+""")
        val TimePattern = Regex("""(\d{1,2}):(\d{2})""")
        val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
        val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}
