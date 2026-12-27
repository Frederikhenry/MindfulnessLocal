package bo.com.fdx.mindfulnesslocal.feature.history

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistorySourceFilter
import bo.com.fdx.mindfulnesslocal.domain.usecase.HistoryTechniqueFilter
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpButton
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpSheet
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpTopic
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SessionHistoryRoute(
    viewModel: SessionHistoryViewModel,
    navigationMessage: String? = null,
    onNavigationMessageConsumed: () -> Unit = {},
    onNavigateBack: () -> Unit,
    onSessionClicked: (MeditationSessionId) -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SessionHistoryScreen(
        state = state,
        navigationMessage = navigationMessage,
        onNavigationMessageConsumed = onNavigationMessageConsumed,
        onBackClicked = onNavigateBack,
        onQueryChanged = viewModel::onQueryChanged,
        onFromDateChanged = viewModel::onFromDateChanged,
        onToDateChanged = viewModel::onToDateChanged,
        onTechniqueFilterChanged = viewModel::onTechniqueFilterChanged,
        onSourceFilterChanged = viewModel::onSourceFilterChanged,
        onClearQuery = viewModel::onClearQuery,
        onClearFromDate = viewModel::onClearFromDate,
        onClearToDate = viewModel::onClearToDate,
        onClearTechnique = viewModel::onClearTechnique,
        onClearFilters = viewModel::onClearFilters,
        onMessageConsumed = viewModel::onMessageConsumed,
        onSessionClicked = onSessionClicked,
        onOpenPracticeGuide = onOpenPracticeGuide,
        showBackButton = showBackButton,
        modifier = modifier,
    )
}

@Composable
fun SessionHistoryScreen(
    state: SessionHistoryUiState,
    navigationMessage: String? = null,
    onNavigationMessageConsumed: () -> Unit = {},
    onBackClicked: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onFromDateChanged: (LocalDate) -> Unit,
    onToDateChanged: (LocalDate) -> Unit,
    onTechniqueFilterChanged: (HistoryTechniqueFilter) -> Unit,
    onSourceFilterChanged: (HistorySourceFilter) -> Unit = {},
    onClearQuery: () -> Unit,
    onClearFromDate: () -> Unit,
    onClearToDate: () -> Unit,
    onClearTechnique: () -> Unit,
    onClearFilters: () -> Unit,
    onMessageConsumed: () -> Unit,
    onSessionClicked: (MeditationSessionId) -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var activeHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }
    if (showBackButton) {
        BackHandler(onBack = onBackClicked)
    }
    LaunchedEffect(state.userMessage) {
        val message = state.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageConsumed()
        }
    }
    LaunchedEffect(navigationMessage) {
        val message = navigationMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onNavigationMessageConsumed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showBackButton) {
                        TextButton(onClick = onBackClicked) {
                            Text("Volver")
                        }
                    }
                    Text(
                        text = "Historial",
                        modifier = Modifier.padding(
                            start = if (showBackButton) 0.dp else 8.dp,
                            top = 9.dp,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HistoryFilters(
                    state = state,
                    onQueryChanged = onQueryChanged,
                    onFromDateChanged = onFromDateChanged,
                    onToDateChanged = onToDateChanged,
                    onTechniqueFilterChanged = onTechniqueFilterChanged,
                    onSourceFilterChanged = onSourceFilterChanged,
                    onClearQuery = onClearQuery,
                    onClearFromDate = onClearFromDate,
                    onClearToDate = onClearToDate,
                    onClearTechnique = onClearTechnique,
                    onClearFilters = onClearFilters,
                    onOpenHelp = { activeHelpTopic = it },
                )
            }
            item {
                HistoryStatus(state = state, onBackClicked = onBackClicked, onClearFilters = onClearFilters)
            }
            if (!state.isLoading && state.loadError == null && state.filterError == null) {
                items(
                    items = state.items,
                    key = { it.id.value },
                ) { session ->
                    SessionHistoryRow(
                        session = session,
                        onClick = { onSessionClicked(session.id) },
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    activeHelpTopic?.let { topic ->
        ContextualHelpSheet(
            topic = topic,
            onDismiss = { activeHelpTopic = null },
            onOpenPracticeGuide = onOpenPracticeGuide,
        )
    }
}

@Composable
private fun HistoryFilters(
    state: SessionHistoryUiState,
    onQueryChanged: (String) -> Unit,
    onFromDateChanged: (LocalDate) -> Unit,
    onToDateChanged: (LocalDate) -> Unit,
    onTechniqueFilterChanged: (HistoryTechniqueFilter) -> Unit,
    onSourceFilterChanged: (HistorySourceFilter) -> Unit = {},
    onClearQuery: () -> Unit,
    onClearFromDate: () -> Unit,
    onClearToDate: () -> Unit,
    onClearTechnique: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Buscar en notas") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
            trailingIcon = {
                if (state.query.isNotBlank()) {
                    TextButton(onClick = onClearQuery) {
                        Text("Limpiar")
                    }
                }
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Filtros", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            ContextualHelpButton(
                topic = ContextualHelpTopic.HISTORY_FILTERS,
                onClick = onOpenHelp,
                testTag = "help-button-history-filters",
            )
        }
        DateFilterButton(
            label = "Desde",
            selectedDate = state.fromDate,
            onDateChanged = onFromDateChanged,
            onClearDate = onClearFromDate,
        )
        DateFilterButton(
            label = "Hasta",
            selectedDate = state.toDate,
            onDateChanged = onToDateChanged,
            onClearDate = onClearToDate,
        )
        TechniqueFilterButton(
            selectedLabel = state.selectedTechniqueLabel,
            options = state.techniqueOptions,
            onTechniqueFilterChanged = onTechniqueFilterChanged,
            onClearTechnique = onClearTechnique,
        )
        SourceFilterRow(
            selected = state.selectedSourceFilter,
            onSelected = onSourceFilterChanged,
        )
        if (state.hasActiveFilters) {
            TextButton(onClick = onClearFilters, modifier = Modifier.fillMaxWidth()) {
                Text("Limpiar filtros")
            }
        }
    }
}

@Composable
private fun DateFilterButton(
    label: String,
    selectedDate: LocalDate?,
    onDateChanged: (LocalDate) -> Unit,
    onClearDate: () -> Unit,
) {
    val context = LocalContext.current
    val formatter = remember { DateFormatter }
    val pickerDate = selectedDate ?: LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            onDateChanged(LocalDate.of(year, month + 1, dayOfMonth))
                        },
                        pickerDate.year,
                        pickerDate.monthValue - 1,
                        pickerDate.dayOfMonth,
                    ).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = "$label ${
                            selectedDate?.format(formatter) ?: "sin fecha"
                        }"
                    },
            ) {
                Text(selectedDate?.format(formatter) ?: "Seleccionar")
            }
            TextButton(
                onClick = onClearDate,
                enabled = selectedDate != null,
            ) {
                Text("Borrar")
            }
        }
    }
}

@Composable
private fun TechniqueFilterButton(
    selectedLabel: String,
    options: List<SessionHistoryTechniqueOption>,
    onTechniqueFilterChanged: (HistoryTechniqueFilter) -> Unit,
    onClearTechnique: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Tecnica", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { expanded = true },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Tecnica: $selectedLabel" },
            ) {
                Text(selectedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(
                onClick = onClearTechnique,
                enabled = selectedLabel != "Todas",
            ) {
                Text("Borrar")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onTechniqueFilterChanged(option.filter)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun HistoryStatus(
    state: SessionHistoryUiState,
    onBackClicked: () -> Unit,
    onClearFilters: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.isLoading -> Text("Cargando historial...", style = MaterialTheme.typography.bodyMedium)
            state.loadError != null -> Text(
                text = state.loadError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            state.filterError != null -> Text(
                text = state.filterError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> Text(state.resultCountText, style = MaterialTheme.typography.bodyMedium)
        }
        if (state.techniqueLoadError != null) {
            Text(
                text = state.techniqueLoadError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        when {
            state.isTotalEmpty -> {
                Text("Aun no registraste sesiones.", style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = onBackClicked, modifier = Modifier.fillMaxWidth()) {
                    Text("Volver al inicio")
                }
            }
            state.isNoMatches -> {
                Text("No hay sesiones que coincidan con los filtros.", style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = onClearFilters, modifier = Modifier.fillMaxWidth()) {
                    Text("Limpiar filtros")
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(
    session: SessionHistoryUiModel,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Abrir sesion del ${session.dateText}" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = listOfNotNull(session.dateText, session.timeText).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Row {
                Text(
                    text = session.durationText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(6.dp))
                Text("·", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = session.techniqueText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (session.sourceBadge != null) {
                Text(
                    text = session.sourceBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (session.notePreview != null) {
                Text(
                    text = session.notePreview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SourceFilterRow(
    selected: HistorySourceFilter,
    onSelected: (HistorySourceFilter) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Origen", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selected == HistorySourceFilter.ALL,
                onClick = { onSelected(HistorySourceFilter.ALL) },
                label = { Text("Todos los orígenes") },
            )
            FilterChip(
                selected = selected == HistorySourceFilter.MANUAL,
                onClick = { onSelected(HistorySourceFilter.MANUAL) },
                label = { Text("Manuales") },
            )
            FilterChip(
                selected = selected == HistorySourceFilter.LEGACY_IMPORT,
                onClick = { onSelected(HistorySourceFilter.LEGACY_IMPORT) },
                label = { Text("Importadas") },
            )
        }
    }
}

private val DateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
