package bo.com.fdx.mindfulnesslocal.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.PurgeSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RestoreSessionUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TrashViewModel(
    observeTrashSessions: ObserveTrashSessionsUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    private val restoreSession: RestoreSessionUseCase,
    private val purgeSession: PurgeSessionUseCase,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TrashUiState())
    val uiState: StateFlow<TrashUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(workDispatcher) {
            combine(
                observeTrashSessions(),
                observeAllTechniques(),
            ) { sessions, techniques ->
                sessions
                    .asSequence()
                    .take(TrashLimit)
                    .map { it.toUiModel(techniques) }
                    .toList()
            }.catch { throwable ->
                if (throwable is CancellationException) throw throwable
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = "No se pudo cargar la papelera.",
                    )
                }
            }.collect { items ->
                _uiState.update {
                    it.copy(
                        items = items,
                        isLoading = false,
                        loadError = null,
                        mutatingSessionIds = it.mutatingSessionIds.intersect(items.map { item -> item.id }.toSet()),
                    )
                }
            }
        }
    }

    fun onRestoreClicked(id: MeditationSessionId) {
        if (id in _uiState.value.mutatingSessionIds) return
        mutate(id, successMessage = "Sesión restaurada") {
            restoreSession(id, SessionStatus.COMPLETED)
        }
    }

    fun onPurgeClicked(id: MeditationSessionId) {
        _uiState.update { it.copy(purgeConfirmationId = id) }
    }

    fun onDismissPurge() {
        _uiState.update { it.copy(purgeConfirmationId = null) }
    }

    fun onConfirmPurge() {
        val id = _uiState.value.purgeConfirmationId ?: return
        if (id in _uiState.value.mutatingSessionIds) return
        _uiState.update { it.copy(purgeConfirmationId = null) }
        mutate(id, successMessage = "Sesión eliminada definitivamente") {
            purgeSession(id)
        }
    }

    fun onMessageConsumed() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun mutate(
        id: MeditationSessionId,
        successMessage: String,
        operation: suspend () -> DataResult<Unit>,
    ) {
        _uiState.update { it.copy(mutatingSessionIds = it.mutatingSessionIds + id) }
        viewModelScope.launch(workDispatcher) {
            when (val result = operation()) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            mutatingSessionIds = it.mutatingSessionIds - id,
                            userMessage = successMessage,
                        )
                    }
                }

                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            mutatingSessionIds = it.mutatingSessionIds - id,
                            userMessage = result.error.toUserMessage(),
                        )
                    }
                }
            }
        }
    }

    private fun MeditationSession.toUiModel(techniques: List<CatalogItem>): TrashSessionUiModel {
        val technique = techniqueId?.let { id -> techniques.firstOrNull { it.id == id } }
        val techniqueText = when {
            techniqueId == null -> "Sin especificar"
            technique != null -> technique.displayName
            else -> "Técnica no disponible"
        }
        val durationText = actualDurationSeconds?.let { seconds ->
            if (seconds % SecondsPerMinute == 0L) "${seconds / SecondsPerMinute} min" else "$seconds s"
        } ?: "Sin duración"
        val notePreview = shortNote?.trim()?.ifBlank { null }?.let {
            if (it.length > MaxNotePreviewCharacters) it.take(MaxNotePreviewCharacters).trimEnd() else it
        }
        return TrashSessionUiModel(
            id = id,
            dateText = localDate.format(DateFormatter),
            durationText = durationText,
            techniqueText = techniqueText,
            notePreview = notePreview,
        )
    }

    private fun DataError.toUserMessage(): String = when (this) {
        is DataError.InvalidData -> "Revisa los datos ingresados."
        is DataError.NotFound -> "La sesión ya no está disponible."
        is DataError.Conflict,
        is DataError.ConstraintViolation -> "No se pudo guardar porque existe un conflicto con los datos."
        is DataError.StorageFailure -> "No se pudo completar la operación en el dispositivo."
        is DataError.MappingFailure -> "No se pudo interpretar la información almacenada."
    }

    private companion object {
        const val TrashLimit = 100
        const val SecondsPerMinute = 60L
        const val MaxNotePreviewCharacters = 80
        val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
    }
}
