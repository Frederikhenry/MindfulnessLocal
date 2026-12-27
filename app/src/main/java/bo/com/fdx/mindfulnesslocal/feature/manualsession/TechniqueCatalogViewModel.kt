package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RenameTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SetTechniqueActiveUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TechniqueCatalogViewModel(
    private val ensureDefaultTechniques: EnsureDefaultTechniquesUseCase,
    observeAllTechniques: ObserveAllTechniquesUseCase,
    private val createTechnique: CreateTechniqueUseCase,
    private val renameTechnique: RenameTechniqueUseCase,
    private val setTechniqueActive: SetTechniqueActiveUseCase,
    private val timeProvider: TimeProvider,
    private val uuidGenerator: UuidGenerator,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TechniqueCatalogUiState())
    val uiState: StateFlow<TechniqueCatalogUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(workDispatcher) {
            observeAllTechniques()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadError = "No se pudieron cargar las técnicas.",
                        )
                    }
                }
                .collect { techniques ->
                    _uiState.update {
                        it.copy(
                            items = techniques.toUiModels(),
                            isLoading = false,
                            loadError = null,
                        )
                    }
                }
        }
        retrySeedDefaults()
    }

    fun retrySeedDefaults() {
        if (_uiState.value.isSeeding) return
        _uiState.update { it.copy(isSeeding = true, seedError = null) }
        viewModelScope.launch(workDispatcher) {
            when (ensureDefaultTechniques()) {
                is DataResult.Success -> {
                    _uiState.update { it.copy(isSeeding = false, seedError = null) }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSeeding = false,
                            seedError = "No se pudo preparar el catálogo de técnicas.",
                        )
                    }
                }
            }
        }
    }

    fun onOpenManagement() {
        _uiState.update { it.copy(isManagementOpen = true) }
    }

    fun onCloseManagement() {
        _uiState.update {
            it.copy(
                isManagementOpen = false,
                editorMode = null,
                editorTechniqueId = null,
                editorName = "",
                editorNameError = null,
            )
        }
    }

    fun onOpenAddEditor() {
        _uiState.update {
            it.copy(
                editorMode = TechniqueEditorMode.ADD,
                editorTechniqueId = null,
                editorName = "",
                editorNameError = null,
            )
        }
    }

    fun onOpenRenameEditor(id: CatalogItemId) {
        val item = _uiState.value.items.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                editorMode = TechniqueEditorMode.RENAME,
                editorTechniqueId = id.value,
                editorName = item.name,
                editorNameError = null,
            )
        }
    }

    fun onCloseEditor() {
        _uiState.update {
            it.copy(
                editorMode = null,
                editorTechniqueId = null,
                editorName = "",
                editorNameError = null,
            )
        }
    }

    fun onEditorNameChanged(value: String) {
        _uiState.update {
            it.copy(editorName = value, editorNameError = null)
        }
    }

    fun onSaveEditor() {
        val current = _uiState.value
        if (current.isMutating) return
        val mode = current.editorMode ?: return
        _uiState.update { it.copy(isMutating = true, editorNameError = null) }

        viewModelScope.launch(workDispatcher) {
            val result = when (mode) {
                TechniqueEditorMode.ADD -> createTechnique(
                    CatalogItemId(uuidGenerator.newSessionId().value),
                    current.editorName,
                )
                TechniqueEditorMode.RENAME -> {
                    val id = current.editorTechniqueId?.let(::CatalogItemId)
                    if (id == null) {
                        DataResult.Failure(DataError.NotFound("renameTechnique", "CatalogItem"))
                    } else {
                        renameTechnique(id, current.editorName)
                    }
                }
            }

            when (result) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            editorMode = null,
                            editorTechniqueId = null,
                            editorName = "",
                            editorNameError = null,
                            userMessage = if (mode == TechniqueEditorMode.ADD) {
                                "Técnica agregada"
                            } else {
                                "Técnica actualizada"
                            },
                        )
                    }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            editorNameError = result.error.toEditorMessage(),
                        )
                    }
                }
            }
        }
    }

    fun onSetActive(id: CatalogItemId, isActive: Boolean) {
        if (_uiState.value.isMutating) return
        _uiState.update { it.copy(isMutating = true) }
        viewModelScope.launch(workDispatcher) {
            when (val result = setTechniqueActive(id, isActive)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            userMessage = if (isActive) "Técnica activada" else "Técnica desactivada",
                        )
                    }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isMutating = false,
                            userMessage = result.error.toUserMessage(),
                        )
                    }
                }
            }
        }
    }

    fun onMessageConsumed() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun List<CatalogItem>.toUiModels(): List<TechniqueCatalogUiModel> =
        sortedWith(compareBy<CatalogItem> { it.sortOrder }.thenBy { it.displayName }.thenBy { it.id.value })
            .map { item ->
                TechniqueCatalogUiModel(
                    id = item.id,
                    name = item.displayName,
                    kindText = if (item.canonicalKey.startsWith(SystemTechniquePrefix)) "Incluida" else "Personalizada",
                    statusText = if (item.isActive) "Activa" else "Inactiva",
                    isActive = item.isActive,
                )
            }

    private fun DataError.toEditorMessage(): String = when (this) {
        is DataError.ConstraintViolation -> "Ya existe una técnica con ese nombre."
        is DataError.InvalidData -> "Ingresa un nombre válido."
        else -> toUserMessage()
    }

    private fun DataError.toUserMessage(): String = when (this) {
        is DataError.NotFound -> "La técnica ya no está disponible."
        is DataError.StorageFailure -> "No se pudo guardar el cambio en el dispositivo."
        is DataError.MappingFailure -> "No se pudo interpretar la información almacenada."
        is DataError.InvalidData -> "Ingresa un nombre válido."
        is DataError.ConstraintViolation -> "Ya existe una técnica con ese nombre."
        is DataError.Conflict -> "No se pudo guardar porque existe un conflicto con los datos."
    }

    private companion object {
        const val SystemTechniquePrefix = "system.technique."
    }
}
