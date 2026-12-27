package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.MoveSessionToTrashUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogOption
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.UpdateSessionUseCase
import bo.com.fdx.mindfulnesslocal.feature.manualsession.UuidGenerator
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionAssessment
import bo.com.fdx.mindfulnesslocal.model.SessionObservation
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SessionDetailViewModel(
    sessionId: String,
    observeSession: ObserveSessionUseCase,
    private val observeAllTechniques: ObserveAllTechniquesUseCase,
    private val updateSession: UpdateSessionUseCase,
    private val moveSessionToTrash: MoveSessionToTrashUseCase,
    private val saveAssessment: SaveAssessmentUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val zoneId: ZoneId = ZoneId.of("America/La_Paz"),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val observeObservationCatalog: ObserveObservationCatalogUseCase? = null,
) : ViewModel() {
    private val sessionId: MeditationSessionId? = runCatching { MeditationSessionId(sessionId) }.getOrNull()
    private var snapshot: SessionSnapshot? = null
    private var techniques: List<CatalogItem> = emptyList()

    private val _uiState = MutableStateFlow(SessionDetailUiState())
    val uiState: StateFlow<SessionDetailUiState> = _uiState.asStateFlow()

    init {
        val validSessionId = this.sessionId
        if (validSessionId == null) {
            _uiState.value = SessionDetailUiState(
                isLoading = false,
                loadError = "La sesión ya no está disponible.",
            )
        } else {
            viewModelScope.launch(workDispatcher) {
                combine(
                    observeSession(validSessionId),
                    observeAllTechniques(),
                    observeObservationCatalog?.invoke() ?: flowOf(emptyList()),
                ) { observedSnapshot, observedTechniques, observedCatalogOptions ->
                    Triple(observedSnapshot, observedTechniques, observedCatalogOptions)
                }.catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadError = "No se pudo cargar la sesión.",
                        )
                    }
                }.collect { (observedSnapshot, observedTechniques, observedCatalogOptions) ->
                    snapshot = observedSnapshot
                    techniques = observedTechniques
                    _uiState.update { current ->
                        if (observedSnapshot == null) {
                            current.copy(
                                detail = null,
                                assessments = emptyList(),
                                techniqueOptions = emptyList(),
                                isLoading = false,
                                assessmentEditor = null,
                                showDiscardAssessmentChangesConfirmation = false,
                                loadError = "La sesión ya no está disponible.",
                            )
                        } else {
                            val detail = observedSnapshot.toUiModel(observedTechniques, observedCatalogOptions)
                            val assessments = observedSnapshot.toAssessmentUiModels()
                            val options = observedSnapshot.session.techniqueOptions(observedTechniques)
                            if (current.isEditing) {
                                current.copy(
                                    detail = detail,
                                    assessments = assessments,
                                    techniqueOptions = options,
                                    isLoading = false,
                                    loadError = null,
                                )
                            } else {
                                current.copy(
                                    detail = detail,
                                    assessments = assessments,
                                    techniqueOptions = options,
                                    isLoading = false,
                                    loadError = null,
                                    editDate = observedSnapshot.session.localDate,
                                    editDurationMinutes = observedSnapshot.session.durationMinutesText(),
                                    editTechniqueId = observedSnapshot.session.techniqueId?.value,
                                    editNote = observedSnapshot.session.shortNote.orEmpty(),
                                    editGratitudeText = observedSnapshot.session.gratitudeText.orEmpty(),
                                    isDurationEditable = observedSnapshot.session.isDurationEditable(),
                                    dateError = null,
                                    durationError = null,
                                    techniqueError = null,
                                    noteError = null,
                                    mutationError = null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun onEditClicked() {
        val session = snapshot?.session ?: return
        _uiState.update {
            it.copy(
                isEditing = true,
                editDate = session.localDate,
                editDurationMinutes = session.durationMinutesText(),
                editTechniqueId = session.techniqueId?.value,
                editNote = session.shortNote.orEmpty(),
                editGratitudeText = session.gratitudeText.orEmpty(),
                isDurationEditable = session.isDurationEditable(),
                dateError = null,
                durationError = if (session.isDurationEditable()) null else "La duración guardada no puede editarse sin perder precisión.",
                techniqueError = null,
                noteError = null,
                mutationError = null,
            )
        }
    }

    fun onDateChanged(date: LocalDate) {
        _uiState.update {
            it.copy(dateError = validateDate(date), editDate = date, mutationError = null)
        }
    }

    fun onDurationChanged(value: String) {
        _uiState.update {
            it.copy(
                editDurationMinutes = value,
                durationError = validateDuration(value),
                mutationError = null,
            )
        }
    }

    fun onTechniqueChanged(id: String?) {
        _uiState.update {
            it.copy(
                editTechniqueId = id,
                techniqueError = validateTechnique(id),
                mutationError = null,
            )
        }
    }

    fun onNoteChanged(value: String) {
        _uiState.update {
            it.copy(
                editNote = value,
                noteError = validateNote(value),
                mutationError = null,
            )
        }
    }

    fun onGratitudeChanged(value: String) {
        _uiState.update { it.copy(editGratitudeText = value, mutationError = null) }
    }

    fun onCancelEdit() {
        exitEditing()
    }

    fun onSaveClicked() {
        val current = _uiState.value
        if (current.isSaving) return
        val currentSnapshot = snapshot ?: run {
            _uiState.update { it.copy(mutationError = "La sesión ya no está disponible.") }
            return
        }
        val date = current.editDate
        val dateError = if (date == null) {
            "La fecha no puede estar vacía."
        } else {
            validateDate(date)
        }
        val durationError = if (current.isDurationEditable) {
            validateDuration(current.editDurationMinutes)
        } else {
            "La duración guardada no puede editarse sin perder precisión."
        }
        val techniqueError = validateTechnique(current.editTechniqueId)
        val noteError = validateNote(current.editNote)
        if (dateError != null || durationError != null || techniqueError != null || noteError != null) {
            _uiState.update {
                it.copy(
                    dateError = dateError,
                    durationError = durationError,
                    techniqueError = techniqueError,
                    noteError = noteError,
                    mutationError = null,
                )
            }
            return
        }

        val minutes = current.editDurationMinutes.trim().toLong()
        val newDate = requireNotNull(date)
        val newDurationSeconds = minutes * SecondsPerMinute
        val currentSession = currentSnapshot.session
        val now = timeProvider.now()
        val existingStartedAt = currentSession.startedAt
        val temporal = if (currentSession.timePrecision == TimePrecision.DATE_TIME && existingStartedAt != null) {
            val sessionZone = currentSession.zoneId
            val startTime = existingStartedAt.atZone(sessionZone).toLocalTime()
            val recomputedStartedAt = newDate.atTime(startTime).atZone(sessionZone).toInstant()
            val recomputedEndedAt = recomputedStartedAt.plusSeconds(newDurationSeconds)
            when {
                recomputedStartedAt.isAfter(now) ->
                    TemporalEditResult(null, null, "La fecha y hora no pueden ser futuras.", null)
                recomputedEndedAt.isAfter(now) ->
                    TemporalEditResult(null, null, null, "Con la hora guardada, esta duración terminaría en el futuro.")
                else ->
                    TemporalEditResult(recomputedStartedAt, recomputedEndedAt, null, null)
            }
        } else {
            TemporalEditResult(currentSession.startedAt, currentSession.endedAt, null, null)
        }
        if (temporal.dateError != null || temporal.durationError != null) {
            _uiState.update {
                it.copy(
                    dateError = temporal.dateError,
                    durationError = temporal.durationError,
                    mutationError = null,
                )
            }
            return
        }

        val updated = currentSession.copy(
            localDate = newDate,
            startedAt = temporal.startedAt,
            endedAt = temporal.endedAt,
            actualDurationSeconds = newDurationSeconds,
            techniqueId = current.editTechniqueId?.let(::CatalogItemId),
            shortNote = current.editNote.trim().ifBlank { null },
            gratitudeText = current.editGratitudeText.trim().ifBlank { null },
            updatedAt = now,
        )

        _uiState.update { it.copy(isSaving = true, mutationError = null) }
        viewModelScope.launch(workDispatcher) {
            when (val result = updateSession(currentSnapshot.session.id, updated)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditing = false,
                            dateError = null,
                            durationError = null,
                            techniqueError = null,
                            noteError = null,
                            mutationError = null,
                            userMessage = "Cambios guardados",
                        )
                    }
                }

                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            mutationError = result.error.toUserMessage(load = false),
                        )
                    }
                }
            }
        }
    }

    fun onMoveToTrashClicked() {
        _uiState.update { it.copy(showMoveToTrashConfirmation = true) }
    }

    fun onDismissMoveToTrash() {
        _uiState.update { it.copy(showMoveToTrashConfirmation = false) }
    }

    fun onConfirmMoveToTrash() {
        val id = snapshot?.session?.id ?: run {
            _uiState.update {
                it.copy(
                    showMoveToTrashConfirmation = false,
                    mutationError = "La sesión ya no está disponible.",
                )
            }
            return
        }
        if (_uiState.value.isMovingToTrash) return
        _uiState.update { it.copy(isMovingToTrash = true, mutationError = null) }
        viewModelScope.launch(workDispatcher) {
            when (val result = moveSessionToTrash(id)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMovingToTrash = false,
                            showMoveToTrashConfirmation = false,
                            navigateHomeMessage = "Sesión movida a la papelera",
                        )
                    }
                }

                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isMovingToTrash = false,
                            showMoveToTrashConfirmation = false,
                            mutationError = result.error.toUserMessage(load = false),
                        )
                    }
                }
            }
        }
    }

    fun onNavigationHandled() {
        _uiState.update { it.copy(navigateHomeMessage = null) }
    }

    fun onMessageConsumed() {
        _uiState.update { it.copy(userMessage = null) }
    }

    fun onAddAssessmentClicked(moment: AssessmentMoment) {
        openAssessmentEditor(moment)
    }

    fun onEditAssessmentClicked(moment: AssessmentMoment) {
        openAssessmentEditor(moment)
    }

    fun onAssessmentScoreChanged(field: SessionAssessmentField, value: Int?) {
        _uiState.update { current ->
            val editor = current.assessmentEditor ?: return@update current
            if (editor.isSaving) return@update current
            val values = editor.values.map {
                if (it.field == field) it.copy(value = value, valueText = value.toScoreText()) else it
            }
            current.copy(
                assessmentEditor = editor.copy(
                    values = values,
                    error = null,
                    hasChanges = hasAssessmentChanges(editor.moment, values),
                ),
            )
        }
    }

    fun onAssessmentEditorBack() {
        val editor = _uiState.value.assessmentEditor ?: return
        if (editor.isSaving) return
        if (editor.hasChanges) {
            _uiState.update { it.copy(showDiscardAssessmentChangesConfirmation = true) }
        } else {
            closeAssessmentEditor()
        }
    }

    fun onKeepAssessmentEditing() {
        _uiState.update { it.copy(showDiscardAssessmentChangesConfirmation = false) }
    }

    fun onDiscardAssessmentChanges() {
        _uiState.update { it.copy(showDiscardAssessmentChangesConfirmation = false) }
        closeAssessmentEditor()
    }

    fun onSaveAssessmentClicked() {
        val current = _uiState.value
        val editor = current.assessmentEditor ?: return
        if (editor.isSaving) return
        val currentSnapshot = snapshot ?: run {
            _uiState.updateEditorError("La sesion ya no esta disponible.")
            return
        }
        if (currentSnapshot.session.isDeleted()) {
            _uiState.updateEditorError("La sesion ya no esta disponible.")
            return
        }
        val existing = currentSnapshot.assessmentFor(editor.moment)
        if (existing == null && editor.values.all { it.value == null }) {
            _uiState.updateEditorError("Registra al menos un valor para guardar la evaluacion.")
            return
        }
        val now = timeProvider.now()
        val assessment = try {
            existing?.copy(
                moodScore = editor.valueFor(SessionAssessmentField.MOOD),
                stressScore = editor.valueFor(SessionAssessmentField.STRESS),
                anxietyScore = editor.valueFor(SessionAssessmentField.ANXIETY),
                energyScore = editor.valueFor(SessionAssessmentField.ENERGY),
                mentalNoiseScore = editor.valueFor(SessionAssessmentField.MENTAL_NOISE),
                focusScore = editor.valueFor(SessionAssessmentField.FOCUS),
                updatedAt = now,
            ) ?: SessionAssessment(
                id = uuidGenerator.newAssessmentId(),
                sessionId = currentSnapshot.session.id,
                moment = editor.moment,
                moodScore = editor.valueFor(SessionAssessmentField.MOOD),
                stressScore = editor.valueFor(SessionAssessmentField.STRESS),
                anxietyScore = editor.valueFor(SessionAssessmentField.ANXIETY),
                energyScore = editor.valueFor(SessionAssessmentField.ENERGY),
                mentalNoiseScore = editor.valueFor(SessionAssessmentField.MENTAL_NOISE),
                focusScore = editor.valueFor(SessionAssessmentField.FOCUS),
                createdAt = now,
                updatedAt = now,
            )
        } catch (_: IllegalArgumentException) {
            _uiState.updateEditorError("Revisa los valores ingresados.")
            return
        }

        _uiState.update { state ->
            val activeEditor = state.assessmentEditor ?: return@update state
            state.copy(assessmentEditor = activeEditor.copy(isSaving = true, error = null))
        }
        viewModelScope.launch(workDispatcher) {
            when (val result = saveAssessment(assessment)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            assessmentEditor = null,
                            showDiscardAssessmentChangesConfirmation = false,
                            userMessage = editor.moment.savedMessage(),
                        )
                    }
                }

                is DataResult.Failure -> {
                    _uiState.update { state ->
                        val activeEditor = state.assessmentEditor ?: return@update state
                        state.copy(
                            assessmentEditor = activeEditor.copy(
                                isSaving = false,
                                error = result.error.toAssessmentUserMessage(),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun onBackRequested(): Boolean {
        val current = _uiState.value
        return when {
            current.showDiscardAssessmentChangesConfirmation -> {
                _uiState.update { it.copy(showDiscardAssessmentChangesConfirmation = false) }
                false
            }

            current.assessmentEditor != null -> {
                onAssessmentEditorBack()
                false
            }

            current.showMoveToTrashConfirmation -> {
                onDismissMoveToTrash()
                false
            }

            current.showDiscardChangesConfirmation -> {
                _uiState.update { it.copy(showDiscardChangesConfirmation = false) }
                false
            }

            current.isEditing && hasUnsavedChanges() -> {
                _uiState.update { it.copy(showDiscardChangesConfirmation = true) }
                false
            }

            current.isEditing -> {
                exitEditing()
                false
            }

            else -> true
        }
    }

    fun onKeepEditing() {
        _uiState.update { it.copy(showDiscardChangesConfirmation = false) }
    }

    fun onDiscardChanges() {
        _uiState.update { it.copy(showDiscardChangesConfirmation = false) }
        exitEditing()
    }

    private fun exitEditing() {
        val session = snapshot?.session
        _uiState.update {
            it.copy(
                isEditing = false,
                editDate = session?.localDate,
                editDurationMinutes = session?.durationMinutesText().orEmpty(),
                editTechniqueId = session?.techniqueId?.value,
                editNote = session?.shortNote.orEmpty(),
                editGratitudeText = session?.gratitudeText.orEmpty(),
                isDurationEditable = session?.isDurationEditable() ?: true,
                dateError = null,
                durationError = null,
                techniqueError = null,
                noteError = null,
                mutationError = null,
            )
        }
    }

    private fun openAssessmentEditor(moment: AssessmentMoment) {
        val currentSnapshot = snapshot ?: run {
            _uiState.update { it.copy(mutationError = "La sesion ya no esta disponible.") }
            return
        }
        if (currentSnapshot.session.isDeleted()) {
            _uiState.update { it.copy(mutationError = "La sesion ya no esta disponible.") }
            return
        }
        val existing = currentSnapshot.assessmentFor(moment)
        val baseline = if (moment == AssessmentMoment.AFTER) {
            currentSnapshot.assessmentFor(AssessmentMoment.BEFORE)
        } else null
        _uiState.update {
            it.copy(
                assessmentEditor = SessionAssessmentEditorUiState(
                    moment = moment,
                    title = moment.editorTitle(),
                    values = assessmentValues(existing, baseline),
                    error = null,
                    isSaving = false,
                    hasChanges = false,
                ),
                showDiscardAssessmentChangesConfirmation = false,
                mutationError = null,
            )
        }
    }

    private fun closeAssessmentEditor() {
        _uiState.update {
            it.copy(
                assessmentEditor = null,
                showDiscardAssessmentChangesConfirmation = false,
            )
        }
    }

    private fun hasUnsavedChanges(): Boolean {
        val session = snapshot?.session ?: return false
        val current = _uiState.value
        return current.editDate != session.localDate ||
            current.editDurationMinutes != session.durationMinutesText() ||
            current.editTechniqueId != session.techniqueId?.value ||
            current.editNote != session.shortNote.orEmpty() ||
            current.editGratitudeText != session.gratitudeText.orEmpty()
    }

    private fun validateDate(date: LocalDate): String? =
        if (date.isAfter(today())) "La fecha no puede ser futura." else null

    private fun validateDuration(value: String): String? {
        val text = value.trim()
        if (text.isBlank()) return "Ingresa una duración en minutos."
        if (!text.matches(WholeNumberPattern)) return DurationRangeError
        val minutes = text.toLongOrNull() ?: return DurationRangeError
        return if (minutes in MinDurationMinutes..MaxDurationMinutes) null else DurationRangeError
    }

    private fun validateTechnique(value: String?): String? {
        if (value == null) return null
        val selected = runCatching { CatalogItemId(value) }.getOrNull() ?: return "Selecciona una técnica disponible."
        return if (_uiState.value.techniqueOptions.any { it.id == selected }) null else "Selecciona una técnica disponible."
    }

    private fun validateNote(value: String): String? =
        if (value.length > MaxNoteCharacters) "La nota puede tener hasta 500 caracteres." else null

    private fun today(): LocalDate = timeProvider.now().atZone(zoneId).toLocalDate()

    private fun SessionSnapshot.toUiModel(
        techniques: List<CatalogItem>,
        catalogOptions: List<ObservationCatalogOption>,
    ): SessionDetailUiModel {
        val currentSession = this.session
        val technique = currentSession.techniqueId?.let { id -> techniques.firstOrNull { it.id == id } }
        val techniqueText = when {
            currentSession.techniqueId == null -> "Sin especificar"
            technique == null -> "Técnica no disponible"
            technique.isActive -> technique.displayName
            else -> "${technique.displayName} (Inactiva)"
        }
        return SessionDetailUiModel(
            idText = currentSession.id.value,
            date = currentSession.localDate,
            dateText = currentSession.localDate.format(DateFormatter),
            timeText = currentSession.startedAt?.atZone(currentSession.zoneId)?.toLocalTime()?.format(TimeFormatter),
            durationText = currentSession.durationText(),
            techniqueText = techniqueText,
            noteText = currentSession.shortNote?.ifBlank { null } ?: "Sin nota",
            gratitudeText = currentSession.gratitudeText?.trim()?.ifBlank { null } ?: "Sin agradecimiento registrado",
            observationCount = observations.size,
            observations = observations.map { it.toDetailUiModel(catalogOptions) },
            sourceText = when (currentSession.source) {
                RecordSource.MANUAL -> "Registro manual"
                RecordSource.SYNTHETIC_FIXTURE -> "Registro sintético"
                RecordSource.LEGACY_IMPORT -> "Importación"
                RecordSource.RESTORE -> "Restauración"
            },
        )
    }

    private fun SessionObservation.toDetailUiModel(
        catalogOptions: List<ObservationCatalogOption>,
    ): SessionObservationDetailUiModel {
        val option = catalogItemId?.let { id -> catalogOptions.firstOrNull { it.item.id == id } }
        val categoryTitle = option?.conceptualCategory?.sectionTitle ?: category.spanishTitle()
        val label = when {
            option != null -> option.item.displayName
            rawText != null -> rawText!!
            else -> "Opción registrada (${categoryTitle.lowercase(Locale.ROOT)})"
        }
        val detailText = if (option != null) rawText else null
        return SessionObservationDetailUiModel(
            id = id.value,
            categoryTitle = categoryTitle,
            label = label,
            rawText = detailText,
            canonicalKey = option?.item?.canonicalKey,
        )
    }

    private fun ObservationCategory.spanishTitle(): String = when (this) {
        ObservationCategory.BODY_SENSATION -> "Sensaciones corporales"
        ObservationCategory.EMOTION -> "Emociones"
        ObservationCategory.DISTRACTION -> "Dificultades"
        ObservationCategory.CONTEXT -> "Contexto de la sesión"
        ObservationCategory.CUSTOM -> "Observación"
    }

    private data class TemporalEditResult(
        val startedAt: Instant?,
        val endedAt: Instant?,
        val dateError: String?,
        val durationError: String?,
    )

    private fun SessionSnapshot.toAssessmentUiModels(): List<SessionAssessmentUiModel> =
        listOf(AssessmentMoment.BEFORE, AssessmentMoment.AFTER).map { moment ->
            val assessment = assessmentFor(moment)
            SessionAssessmentUiModel(
                moment = moment,
                title = moment.sectionTitle(),
                emptyText = "Sin evaluacion registrada",
                actionText = if (assessment == null) "Agregar evaluacion" else "Editar evaluacion",
                hasAssessment = assessment != null,
                canEdit = !session.isDeleted(),
                values = assessmentValues(assessment),
            )
        }

    private fun SessionSnapshot.assessmentFor(moment: AssessmentMoment): SessionAssessment? =
        assessments.firstOrNull { it.moment == moment }

    private fun assessmentValues(
        assessment: SessionAssessment?,
        baselineAssessment: SessionAssessment? = null,
    ): List<SessionAssessmentScoreUiModel> =
        AssessmentFieldSpecs.map { spec ->
            val value = when (spec.field) {
                SessionAssessmentField.MOOD -> assessment?.moodScore
                SessionAssessmentField.STRESS -> assessment?.stressScore
                SessionAssessmentField.ANXIETY -> assessment?.anxietyScore
                SessionAssessmentField.ENERGY -> assessment?.energyScore
                SessionAssessmentField.MENTAL_NOISE -> assessment?.mentalNoiseScore
                SessionAssessmentField.FOCUS -> assessment?.focusScore
            }
            val baseline = when (spec.field) {
                SessionAssessmentField.MOOD -> baselineAssessment?.moodScore
                SessionAssessmentField.STRESS -> baselineAssessment?.stressScore
                SessionAssessmentField.ANXIETY -> baselineAssessment?.anxietyScore
                SessionAssessmentField.ENERGY -> baselineAssessment?.energyScore
                SessionAssessmentField.MENTAL_NOISE -> baselineAssessment?.mentalNoiseScore
                SessionAssessmentField.FOCUS -> baselineAssessment?.focusScore
            }
            SessionAssessmentScoreUiModel(
                field = spec.field,
                label = spec.label,
                value = value,
                valueText = value.toScoreText(),
                baselineScore = baseline,
            )
        }

    private fun SessionAssessmentEditorUiState.valueFor(field: SessionAssessmentField): Int? =
        values.first { it.field == field }.value

    private fun hasAssessmentChanges(
        moment: AssessmentMoment,
        values: List<SessionAssessmentScoreUiModel>,
    ): Boolean {
        val existing = snapshot?.assessmentFor(moment)
        return assessmentValues(existing).map { it.field to it.value } != values.map { it.field to it.value }
    }

    private fun MeditationSession.isDeleted(): Boolean =
        status == SessionStatus.DELETED || deletedAt != null

    private fun MeditationSession.techniqueOptions(techniques: List<CatalogItem>): List<SessionDetailTechniqueOption> {
        val active = techniques.filter { it.isActive }
        val currentInactive = techniqueId?.let { id -> techniques.firstOrNull { it.id == id && !it.isActive } }
        return listOf(SessionDetailTechniqueOption(null, "Sin especificar")) +
            (active + listOfNotNull(currentInactive))
                .distinctBy { it.id }
                .sortedWith(compareBy<CatalogItem> { it.sortOrder }.thenBy { it.displayName })
                .map {
                    SessionDetailTechniqueOption(
                        id = it.id,
                        name = if (it.isActive) it.displayName else "${it.displayName} (Inactiva)",
                    )
                }
    }

    private fun MeditationSession.durationText(): String =
        when (val seconds = actualDurationSeconds) {
            null -> "Sin duración"
            else -> if (seconds % SecondsPerMinute == 0L) "${seconds / SecondsPerMinute} min" else "$seconds s"
        }

    private fun MeditationSession.durationMinutesText(): String =
        actualDurationSeconds
            ?.takeIf { it % SecondsPerMinute == 0L }
            ?.div(SecondsPerMinute)
            ?.toString()
            .orEmpty()

    private fun MeditationSession.isDurationEditable(): Boolean =
        actualDurationSeconds?.let { it % SecondsPerMinute == 0L } ?: true

    private fun DataError.toUserMessage(load: Boolean): String = when (this) {
        is DataError.InvalidData -> "Revisa los datos ingresados."
        is DataError.NotFound -> "La sesión ya no está disponible."
        is DataError.Conflict,
        is DataError.ConstraintViolation -> "No se pudo guardar porque existe un conflicto con los datos."
        is DataError.StorageFailure -> "No se pudo completar la operación en el dispositivo."
        is DataError.MappingFailure -> if (load) {
            "No se pudo cargar la sesión."
        } else {
            "No se pudo interpretar la información almacenada."
        }
    }

    private fun DataError.toAssessmentUserMessage(): String = when (this) {
        is DataError.InvalidData -> "Revisa los valores ingresados."
        is DataError.NotFound -> "La sesion ya no esta disponible."
        is DataError.Conflict,
        is DataError.ConstraintViolation,
        is DataError.StorageFailure -> "No se pudo guardar la evaluacion en el dispositivo."
        is DataError.MappingFailure -> "No se pudo cargar la evaluacion."
    }

    private fun MutableStateFlow<SessionDetailUiState>.updateEditorError(message: String) {
        update { state ->
            val editor = state.assessmentEditor ?: return@update state
            state.copy(assessmentEditor = editor.copy(isSaving = false, error = message))
        }
    }

    private fun AssessmentMoment.sectionTitle(): String = when (this) {
        AssessmentMoment.BEFORE -> "Antes de la sesion"
        AssessmentMoment.AFTER -> "Despues de la sesion"
    }

    private fun AssessmentMoment.editorTitle(): String = when (this) {
        AssessmentMoment.BEFORE -> "Evaluacion antes de la sesion"
        AssessmentMoment.AFTER -> "Evaluacion despues de la sesion"
    }

    private fun AssessmentMoment.savedMessage(): String = when (this) {
        AssessmentMoment.BEFORE -> "Evaluacion antes de la sesion guardada"
        AssessmentMoment.AFTER -> "Evaluacion despues de la sesion guardada"
    }

    private fun Int?.toScoreText(): String = this?.toString() ?: "Sin registrar"

    private data class AssessmentFieldSpec(
        val field: SessionAssessmentField,
        val label: String,
    )

    private companion object {
        const val SecondsPerMinute = 60L
        const val MinDurationMinutes = 1L
        const val MaxDurationMinutes = 1440L
        const val MaxNoteCharacters = 500
        const val DurationRangeError = "Usa minutos enteros entre 1 y 1440."
        val WholeNumberPattern = Regex("""\d+""")
        val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
        val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        val AssessmentFieldSpecs = listOf(
            AssessmentFieldSpec(SessionAssessmentField.MOOD, "Estado de animo"),
            AssessmentFieldSpec(SessionAssessmentField.STRESS, "Estres"),
            AssessmentFieldSpec(SessionAssessmentField.ANXIETY, "Ansiedad"),
            AssessmentFieldSpec(SessionAssessmentField.ENERGY, "Energia"),
            AssessmentFieldSpec(SessionAssessmentField.MENTAL_NOISE, "Ruido mental"),
            AssessmentFieldSpec(SessionAssessmentField.FOCUS, "Foco"),
        )
    }
}
