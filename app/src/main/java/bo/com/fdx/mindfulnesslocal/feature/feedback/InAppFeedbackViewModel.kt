package bo.com.fdx.mindfulnesslocal.feature.feedback

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class InAppFeedbackUiState(
    val entries: List<InAppFeedbackEntry> = emptyList(),
    val isComposerOpen: Boolean = false,
    val composerContext: FeedbackCaptureContext? = null,
    val suggestedFocusAreas: List<String> = listOf("General"),
    val composerKind: FeedbackKind = FeedbackKind.MISSING,
    val composerFocusArea: String = "General",
    val composerText: String = "",
    val statusFilter: FeedbackStatus? = null,
    val kindFilter: FeedbackKind? = null,
    val feedbackMessage: String? = null,
) {
    val openCount: Int get() = entries.count { it.status == FeedbackStatus.OPEN }
    val filteredEntries: List<InAppFeedbackEntry>
        get() = entries.filter { entry ->
            (statusFilter == null || entry.status == statusFilter) &&
                (kindFilter == null || entry.kind == kindFilter)
        }
}

class InAppFeedbackViewModel(
    private val store: InAppFeedbackStore,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InAppFeedbackUiState())
    val uiState: StateFlow<InAppFeedbackUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = withContext(workDispatcher) {
                store.readEntries()
            }
            _uiState.update { it.copy(entries = loaded) }
        }
    }

    fun openComposer(
        context: FeedbackCaptureContext,
        suggestedFocusAreas: List<String> = listOf("General"),
        defaultKind: FeedbackKind = FeedbackKind.MISSING,
    ) {
        _uiState.update { current ->
            current.copy(
                isComposerOpen = true,
                composerContext = context,
                suggestedFocusAreas = suggestedFocusAreas.ifEmpty { listOf("General") },
                composerKind = defaultKind,
                composerFocusArea = context.focusArea.ifBlank { "General" },
            )
        }
    }

    fun dismissComposer() {
        _uiState.update { it.copy(isComposerOpen = false) }
    }

    fun onKindSelected(kind: FeedbackKind) {
        _uiState.update { it.copy(composerKind = kind) }
    }

    fun onFocusAreaChanged(focusArea: String) {
        _uiState.update { it.copy(composerFocusArea = focusArea) }
    }

    fun onTextChanged(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun saveFeedback(keepOpenForAnother: Boolean = false) {
        val snapshot = _uiState.value
        val trimmed = snapshot.composerText.trim()
        val ctx = snapshot.composerContext ?: return
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(feedbackMessage = "Escribe qué falta, qué sobra o qué te gustaría mejorar.") }
            return
        }

        val instant = timeProvider.now()
        val iso = instant.toString()
        val localLabel = instant.atZone(zoneId).format(LOCAL_DATE_TIME_FORMAT)
        val entry = InAppFeedbackEntry(
            id = idGenerator(),
            kind = snapshot.composerKind,
            status = FeedbackStatus.OPEN,
            bodyText = snapshot.composerText.trimEnd(),
            createdAtIso = iso,
            localDateTimeLabel = localLabel,
            zoneId = zoneId.id,
            captureContext = ctx.copy(
                focusArea = snapshot.composerFocusArea.trim().ifBlank { "General" },
            ),
            updatedAtIso = iso,
        )

        val updatedList = listOf(entry) + snapshot.entries
        _uiState.update { current ->
            current.copy(
                entries = updatedList,
                composerText = "",
                isComposerOpen = keepOpenForAnother,
                feedbackMessage = "Feedback guardado (${entry.kind.label} · ${ctx.screenTitle}).",
            )
        }
        persistEntries(updatedList)
    }

    fun onStatusFilterChanged(status: FeedbackStatus?) {
        _uiState.update { it.copy(statusFilter = status) }
    }

    fun onKindFilterChanged(kind: FeedbackKind?) {
        _uiState.update { it.copy(kindFilter = kind) }
    }

    fun updateEntryStatus(id: String, newStatus: FeedbackStatus) {
        val nowIso = timeProvider.now().toString()
        val updatedList = _uiState.value.entries.map { entry ->
            if (entry.id == id) entry.copy(status = newStatus, updatedAtIso = nowIso) else entry
        }
        _uiState.update { it.copy(entries = updatedList) }
        persistEntries(updatedList)
    }

    fun updateEscalationNote(id: String, note: String) {
        val nowIso = timeProvider.now().toString()
        val normalized = note.trim().ifBlank { null }
        val updatedList = _uiState.value.entries.map { entry ->
            if (entry.id == id) entry.copy(escalationNote = normalized, updatedAtIso = nowIso) else entry
        }
        _uiState.update { it.copy(entries = updatedList, feedbackMessage = "Nota de escalado guardada.") }
        persistEntries(updatedList)
    }

    fun deleteEntry(id: String) {
        val updatedList = _uiState.value.entries.filterNot { it.id == id }
        _uiState.update { it.copy(entries = updatedList, feedbackMessage = "Nota de feedback eliminada.") }
        persistEntries(updatedList)
    }

    fun formatMarkdownForAde(): String =
        InAppFeedbackMarkdownFormatter.formatBacklogMarkdown(_uiState.value.entries)

    fun dismissMessage() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    private fun persistEntries(entries: List<InAppFeedbackEntry>) {
        viewModelScope.launch(workDispatcher) {
            store.saveEntries(entries)
        }
    }

    companion object {
        private val LOCAL_DATE_TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    }
}

class InAppFeedbackViewModelFactory(
    private val store: InAppFeedbackStore,
    private val timeProvider: TimeProvider,
    private val zoneId: ZoneId,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(InAppFeedbackViewModel::class.java)) {
            return InAppFeedbackViewModel(
                store = store,
                timeProvider = timeProvider,
                zoneId = zoneId,
                workDispatcher = workDispatcher,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
