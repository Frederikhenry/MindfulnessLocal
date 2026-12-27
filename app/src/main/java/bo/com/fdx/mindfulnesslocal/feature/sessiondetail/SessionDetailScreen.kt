package bo.com.fdx.mindfulnesslocal.feature.sessiondetail

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.feature.manualsession.AnclaSelectableChip
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpButton
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpSheet
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpTopic
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MnemonicColorPolicy
import bo.com.fdx.mindfulnesslocal.model.AssessmentMoment
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

@Composable
fun SessionDetailRoute(
    viewModel: SessionDetailViewModel,
    onNavigateBack: () -> Unit,
    onMovedToTrash: (String) -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.navigateHomeMessage) {
        val message = state.navigateHomeMessage
        if (message != null) {
            viewModel.onNavigationHandled()
            onMovedToTrash(message)
        }
    }
    BackHandler {
        if (viewModel.onBackRequested()) onNavigateBack()
    }
    SessionDetailScreen(
        state = state,
        onBackClicked = {
            if (viewModel.onBackRequested()) onNavigateBack()
        },
        onEditClicked = viewModel::onEditClicked,
        onDateChanged = viewModel::onDateChanged,
        onDurationChanged = viewModel::onDurationChanged,
        onTechniqueChanged = viewModel::onTechniqueChanged,
        onNoteChanged = viewModel::onNoteChanged,
        onGratitudeChanged = viewModel::onGratitudeChanged,
        onSaveClicked = viewModel::onSaveClicked,
        onCancelEdit = viewModel::onCancelEdit,
        onMoveToTrashClicked = viewModel::onMoveToTrashClicked,
        onDismissMoveToTrash = viewModel::onDismissMoveToTrash,
        onConfirmMoveToTrash = viewModel::onConfirmMoveToTrash,
        onKeepEditing = viewModel::onKeepEditing,
        onDiscardChanges = viewModel::onDiscardChanges,
        onAddAssessmentClicked = viewModel::onAddAssessmentClicked,
        onEditAssessmentClicked = viewModel::onEditAssessmentClicked,
        onAssessmentScoreChanged = viewModel::onAssessmentScoreChanged,
        onAssessmentEditorBack = viewModel::onAssessmentEditorBack,
        onSaveAssessmentClicked = viewModel::onSaveAssessmentClicked,
        onKeepAssessmentEditing = viewModel::onKeepAssessmentEditing,
        onDiscardAssessmentChanges = viewModel::onDiscardAssessmentChanges,
        onMessageConsumed = viewModel::onMessageConsumed,
        onOpenPracticeGuide = onOpenPracticeGuide,
        modifier = modifier,
    )
}

@Composable
fun SessionDetailScreen(
    state: SessionDetailUiState,
    onBackClicked: () -> Unit,
    onEditClicked: () -> Unit,
    onDateChanged: (LocalDate) -> Unit,
    onDurationChanged: (String) -> Unit,
    onTechniqueChanged: (String?) -> Unit,
    onNoteChanged: (String) -> Unit,
    onGratitudeChanged: (String) -> Unit = {},
    onSaveClicked: () -> Unit,
    onCancelEdit: () -> Unit,
    onMoveToTrashClicked: () -> Unit,
    onDismissMoveToTrash: () -> Unit,
    onConfirmMoveToTrash: () -> Unit,
    onKeepEditing: () -> Unit,
    onDiscardChanges: () -> Unit,
    onAddAssessmentClicked: (AssessmentMoment) -> Unit,
    onEditAssessmentClicked: (AssessmentMoment) -> Unit,
    onAssessmentScoreChanged: (SessionAssessmentField, Int?) -> Unit,
    onAssessmentEditorBack: () -> Unit,
    onSaveAssessmentClicked: () -> Unit,
    onKeepAssessmentEditing: () -> Unit,
    onDiscardAssessmentChanges: () -> Unit,
    onMessageConsumed: () -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var activeHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }
    LaunchedEffect(state.userMessage) {
        val message = state.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageConsumed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onBackClicked) {
                        Text("Volver")
                    }
                    Text(
                        text = "Detalle de sesión",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.isLoading -> Text("Cargando sesión...", style = MaterialTheme.typography.bodyMedium)
                state.loadError != null -> Text(
                    text = state.loadError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.detail == null -> Text(
                    text = "La sesión ya no está disponible.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.isEditing -> SessionEditContent(
                    state = state,
                    onDateChanged = onDateChanged,
                    onDurationChanged = onDurationChanged,
                    onTechniqueChanged = onTechniqueChanged,
                    onNoteChanged = onNoteChanged,
                    onGratitudeChanged = onGratitudeChanged,
                    onSaveClicked = onSaveClicked,
                    onCancelEdit = onCancelEdit,
                )
                else -> SessionReadContent(
                    detail = state.detail,
                    assessments = state.assessments,
                    mutationError = state.mutationError,
                    isMovingToTrash = state.isMovingToTrash,
                    onEditClicked = onEditClicked,
                    onMoveToTrashClicked = onMoveToTrashClicked,
                    onAddAssessmentClicked = onAddAssessmentClicked,
                    onEditAssessmentClicked = onEditAssessmentClicked,
                    onOpenHelp = { activeHelpTopic = it },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (state.showMoveToTrashConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissMoveToTrash,
            title = { Text("¿Mover esta sesión a la papelera?") },
            text = { Text("Podrás restaurarla más adelante.") },
            confirmButton = {
                TextButton(
                    onClick = onConfirmMoveToTrash,
                    enabled = !state.isMovingToTrash,
                ) {
                    Text("Mover a papelera")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissMoveToTrash,
                    enabled = !state.isMovingToTrash,
                ) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (state.showDiscardChangesConfirmation) {
        AlertDialog(
            onDismissRequest = onKeepEditing,
            title = { Text("¿Descartar los cambios?") },
            confirmButton = {
                TextButton(onClick = onDiscardChanges) {
                    Text("Descartar")
                }
            },
            dismissButton = {
                TextButton(onClick = onKeepEditing) {
                    Text("Seguir editando")
                }
            },
        )
    }

    state.assessmentEditor?.let { editor ->
        BackHandler {
            onAssessmentEditorBack()
        }
        AssessmentEditorDialog(
            editor = editor,
            onScoreChanged = onAssessmentScoreChanged,
            onDismiss = onAssessmentEditorBack,
            onSave = onSaveAssessmentClicked,
            onOpenPracticeGuide = onOpenPracticeGuide,
        )
    }

    if (state.showDiscardAssessmentChangesConfirmation) {
        AlertDialog(
            onDismissRequest = onKeepAssessmentEditing,
            title = { Text("Descartar cambios de evaluacion?") },
            confirmButton = {
                TextButton(onClick = onDiscardAssessmentChanges) {
                    Text("Descartar")
                }
            },
            dismissButton = {
                TextButton(onClick = onKeepAssessmentEditing) {
                    Text("Seguir editando")
                }
            },
        )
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
private fun SessionReadContent(
    detail: SessionDetailUiModel,
    assessments: List<SessionAssessmentUiModel>,
    mutationError: String?,
    isMovingToTrash: Boolean,
    onEditClicked: () -> Unit,
    onMoveToTrashClicked: () -> Unit,
    onAddAssessmentClicked: (AssessmentMoment) -> Unit,
    onEditAssessmentClicked: (AssessmentMoment) -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DetailField("Fecha", detail.dateText)
        if (detail.timeText != null) {
            DetailField("Hora de inicio", detail.timeText)
        }
        DetailField("Duración", detail.durationText)
        DetailField("Técnica", detail.techniqueText)
        DetailField("Nota", detail.noteText)
        DetailField("Agradecimiento", detail.gratitudeText)
        when {
            detail.observations.isNotEmpty() -> DetailObservationsSection(
                observations = detail.observations,
                observationCount = detail.observationCount,
            )
            detail.observationCount > 0 -> DetailField("Reflexión", "${detail.observationCount} observaciones registradas")
        }
        Text("Origen: ${detail.sourceText}", style = MaterialTheme.typography.bodyMedium)
        AssessmentsSection(
            assessments = assessments,
            onAddAssessmentClicked = onAddAssessmentClicked,
            onEditAssessmentClicked = onEditAssessmentClicked,
            onOpenHelp = onOpenHelp,
        )
        if (mutationError != null) {
            Text(mutationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = onEditClicked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Editar")
        }
        TextButton(
            onClick = onMoveToTrashClicked,
            enabled = !isMovingToTrash,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Mover sesión a papelera" },
        ) {
            Text("Mover a papelera")
        }
    }
}

@Composable
private fun SessionEditContent(
    state: SessionDetailUiState,
    onDateChanged: (LocalDate) -> Unit,
    onDurationChanged: (String) -> Unit,
    onTechniqueChanged: (String?) -> Unit,
    onNoteChanged: (String) -> Unit,
    onGratitudeChanged: (String) -> Unit,
    onSaveClicked: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SessionDateSelector(
            selectedDate = state.editDate ?: LocalDate.now(),
            dateError = state.dateError,
            onDateChanged = onDateChanged,
        )
        OutlinedTextField(
            value = state.editDurationMinutes,
            onValueChange = onDurationChanged,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Duración en minutos" },
            label = { Text("Duración en minutos") },
            trailingIcon = { Text("min", modifier = Modifier.padding(end = 12.dp)) },
            singleLine = true,
            enabled = state.isDurationEditable && !state.isSaving,
            isError = state.durationError != null,
            supportingText = { FieldMessage(state.durationError) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        SessionTechniqueSelector(
            options = state.techniqueOptions,
            selectedTechniqueId = state.editTechniqueId,
            error = state.techniqueError,
            enabled = !state.isSaving,
            onTechniqueChanged = onTechniqueChanged,
        )
        OutlinedTextField(
            value = state.editNote,
            onValueChange = onNoteChanged,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 180.dp),
            label = { Text("Nota") },
            placeholder = { Text("Ej: Qué ocurrió, qué cambió y qué aprendiste") },
            enabled = !state.isSaving,
            isError = state.noteError != null,
            trailingIcon = if (state.editNote.isNotBlank()) {
                {
                    IconButton(
                        onClick = { onNoteChanged("") },
                        enabled = !state.isSaving,
                        modifier = Modifier.semantics { contentDescription = "Limpiar nota" },
                    ) {
                        Text("✕", fontWeight = FontWeight.Bold)
                    }
                }
            } else null,
            supportingText = { FieldMessage(state.noteError) },
            minLines = 3,
            maxLines = 6,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default,
            ),
        )
        OutlinedTextField(
            value = state.editGratitudeText,
            onValueChange = onGratitudeChanged,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp, max = 160.dp),
            label = { Text("Agradecimiento") },
            placeholder = { Text("Ej: Poder pausar unos minutos hoy") },
            enabled = !state.isSaving,
            trailingIcon = if (state.editGratitudeText.isNotBlank()) {
                {
                    IconButton(
                        onClick = { onGratitudeChanged("") },
                        enabled = !state.isSaving,
                        modifier = Modifier.semantics { contentDescription = "Limpiar agradecimiento" },
                    ) {
                        Text("✕", fontWeight = FontWeight.Bold)
                    }
                }
            } else null,
            minLines = 2,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default,
            ),
        )
        if (state.mutationError != null) {
            Text(state.mutationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = onCancelEdit,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            ) {
                Text("Cancelar")
            }
            Button(
                onClick = onSaveClicked,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (state.isSaving) "Guardando..." else "Guardar cambios")
            }
        }
    }
}

@Composable
private fun DetailField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DetailObservationsSection(
    observations: List<SessionObservationDetailUiModel>,
    observationCount: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        Text(
            text = "Reflexión ($observationCount)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        observations.forEach { obs ->
            val family = MnemonicColorPolicy.familyForObservationKey(obs.canonicalKey)
            val palette = MnemonicColorPolicy.paletteOrNull(family)
            Surface(
                color = palette?.container ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = if (palette != null) {
                            "${obs.categoryTitle}: ${obs.label}, ${palette.categoryCue}"
                        } else {
                            "${obs.categoryTitle}: ${obs.label}"
                        }
                    },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (palette != null) {
                            Text(
                                text = palette.symbol,
                                color = palette.indicator,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Text(
                            text = "${obs.categoryTitle}: ${obs.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = palette?.content ?: MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (!obs.rawText.isNullOrBlank()) {
                        Text(
                            text = obs.rawText,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette?.content ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssessmentsSection(
    assessments: List<SessionAssessmentUiModel>,
    onAddAssessmentClicked: (AssessmentMoment) -> Unit,
    onEditAssessmentClicked: (AssessmentMoment) -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Evaluaciones", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            ContextualHelpButton(
                topic = ContextualHelpTopic.ASSESSMENTS,
                onClick = onOpenHelp,
                testTag = "help-button-assessments",
            )
        }
        assessments.forEach { assessment ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(assessment.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (!assessment.hasAssessment) {
                    Text(assessment.emptyText, style = MaterialTheme.typography.bodyMedium)
                } else {
                    assessment.values.forEach { score ->
                        val palette = MnemonicColorPolicy.paletteOrNull(
                            MnemonicColorPolicy.familyForAssessmentField(score.field),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (palette != null) {
                                    Text(
                                        text = palette.symbol,
                                        color = palette.indicator,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text(score.label, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(score.valueText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (assessment.hasAssessment && assessment.values.any { it.value == null } && assessment.canEdit) {
                    Text(
                        text = "Puedes completar las escalas pendientes desde \"Editar evaluacion\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        if (assessment.hasAssessment) {
                            onEditAssessmentClicked(assessment.moment)
                        } else {
                            onAddAssessmentClicked(assessment.moment)
                        }
                    },
                    enabled = assessment.canEdit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "${assessment.actionText}: ${assessment.title}" },
                ) {
                    Text(assessment.actionText)
                }
            }
        }
    }
}

@Composable
private fun AssessmentEditorDialog(
    editor: SessionAssessmentEditorUiState,
    onScoreChanged: (SessionAssessmentField, Int?) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
) {
    var dialogHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(editor.title, modifier = Modifier.weight(1f))
                ContextualHelpButton(
                    topic = ContextualHelpTopic.RIR_CALIBRATION,
                    onClick = { dialogHelpTopic = it },
                    testTag = "help-button-rir-calibration",
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (editor.moment == AssessmentMoment.BEFORE) {
                        "Registra cómo estabas justo antes de comenzar. Selecciona cómo te sentías antes de meditar, no cómo te sientes ahora (escala opcional 0–10)."
                    } else {
                        "Registra cómo terminaste para comparar el cambio respecto al inicio (escala opcional 0–10)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                editor.values.forEach { score ->
                    AssessmentScoreSelector(
                        score = score,
                        enabled = !editor.isSaving,
                        onScoreChanged = onScoreChanged,
                        onOpenHelp = { dialogHelpTopic = it },
                    )
                }
                if (editor.error != null) {
                    Text(editor.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !editor.isSaving,
            ) {
                Text(if (editor.isSaving) "Guardando..." else "Guardar evaluacion")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !editor.isSaving,
            ) {
                Text("Cancelar")
            }
        },
    )

    dialogHelpTopic?.let { topic ->
        ContextualHelpSheet(
            topic = topic,
            onDismiss = { dialogHelpTopic = null },
            onOpenPracticeGuide = onOpenPracticeGuide,
        )
    }
}

@Composable
private fun AssessmentScoreSelector(
    score: SessionAssessmentScoreUiModel,
    enabled: Boolean,
    onScoreChanged: (SessionAssessmentField, Int?) -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val palette = MnemonicColorPolicy.paletteOrNull(
        MnemonicColorPolicy.familyForAssessmentField(score.field),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (palette != null) {
                    Text(
                        text = palette.symbol,
                        color = palette.indicator,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(
                    text = if (palette != null) "${score.label} · ${palette.categoryCue}" else score.label,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            ContextualHelpButton(
                topic = ContextualHelpTopic.forAssessmentField(score.field),
                onClick = onOpenHelp,
                testTag = "help-button-scale-${score.field.name}",
            )
        }
        if (score.baselineScore != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "vs inicio (${score.baselineScore}):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(-2, -1, 0, 1, 2).forEach { delta ->
                    val target = (score.baselineScore + delta).coerceIn(0, 10)
                    val deltaLabel = when {
                        delta < 0 -> "$delta ($target)"
                        delta == 0 -> "= ($target)"
                        else -> "+$delta ($target)"
                    }
                    val isSelected = score.value == target
                    AnclaSelectableChip(
                        label = deltaLabel,
                        isSelected = isSelected,
                        enabled = enabled,
                        onClick = { onScoreChanged(score.field, target) },
                        testTag = "detail-assessment-${score.field.name}-delta-$delta",
                    )
                }
            }
        }
        Button(
            onClick = { expanded = true },
            enabled = enabled,
            colors = if (palette != null && score.value != null) {
                ButtonDefaults.buttonColors(
                    containerColor = palette.container,
                    contentColor = palette.content,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "${score.label}: ${score.valueText}" },
        ) {
            Text(score.valueText)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Sin registrar") },
                onClick = {
                    onScoreChanged(score.field, null)
                    expanded = false
                },
            )
            (0..10).forEach { value ->
                DropdownMenuItem(
                    text = { Text(value.toString()) },
                    onClick = {
                        onScoreChanged(score.field, value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun SessionDateSelector(
    selectedDate: LocalDate,
    dateError: String?,
    onDateChanged: (LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val formatter = remember { DateFormatter }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Fecha", style = MaterialTheme.typography.bodyMedium)
        TextButton(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth -> onDateChanged(LocalDate.of(year, month + 1, dayOfMonth)) },
                    selectedDate.year,
                    selectedDate.monthValue - 1,
                    selectedDate.dayOfMonth,
                ).apply {
                    datePicker.maxDate = Calendar.getInstance().timeInMillis
                }.show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Fecha seleccionada ${selectedDate.format(formatter)}" },
        ) {
            Text(selectedDate.format(formatter))
        }
        FieldMessage(dateError)
    }
}

@Composable
private fun SessionTechniqueSelector(
    options: List<SessionDetailTechniqueOption>,
    selectedTechniqueId: String?,
    error: String?,
    enabled: Boolean,
    onTechniqueChanged: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { it.id?.value == selectedTechniqueId }?.name ?: "Sin especificar"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Técnica", style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Técnica: $selectedName" },
        ) {
            Text(selectedName)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.name) },
                    onClick = {
                        onTechniqueChanged(option.id?.value)
                        expanded = false
                    },
                )
            }
        }
        FieldMessage(error)
    }
}

@Composable
private fun FieldMessage(message: String?) {
    if (message != null) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private val DateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO"))
