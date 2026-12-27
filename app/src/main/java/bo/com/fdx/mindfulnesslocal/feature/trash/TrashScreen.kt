package bo.com.fdx.mindfulnesslocal.feature.trash

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId

@Composable
fun TrashRoute(
    viewModel: TrashViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onNavigateBack)
    TrashScreen(
        state = state,
        onBackClicked = onNavigateBack,
        onRestoreClicked = viewModel::onRestoreClicked,
        onPurgeClicked = viewModel::onPurgeClicked,
        onDismissPurge = viewModel::onDismissPurge,
        onConfirmPurge = viewModel::onConfirmPurge,
        onMessageConsumed = viewModel::onMessageConsumed,
        modifier = modifier,
    )
}

@Composable
fun TrashScreen(
    state: TrashUiState,
    onBackClicked: () -> Unit,
    onRestoreClicked: (MeditationSessionId) -> Unit,
    onPurgeClicked: (MeditationSessionId) -> Unit,
    onDismissPurge: () -> Unit,
    onConfirmPurge: () -> Unit,
    onMessageConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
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
                        text = "Papelera",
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
            when {
                state.isLoading -> item {
                    Text("Cargando papelera...", style = MaterialTheme.typography.bodyMedium)
                }

                state.loadError != null -> item {
                    Text(
                        text = state.loadError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                state.items.isEmpty() -> item {
                    Text("La papelera está vacía.", style = MaterialTheme.typography.bodyLarge)
                }

                else -> items(
                    items = state.items,
                    key = { it.id.value },
                ) { session ->
                    TrashSessionRow(
                        session = session,
                        isMutating = session.id in state.mutatingSessionIds,
                        onRestoreClicked = onRestoreClicked,
                        onPurgeClicked = onPurgeClicked,
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (state.purgeConfirmationId != null) {
        AlertDialog(
            onDismissRequest = onDismissPurge,
            title = { Text("¿Eliminar esta sesión definitivamente?") },
            text = { Text("Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = onConfirmPurge) {
                    Text("Eliminar definitivamente")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPurge) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun TrashSessionRow(
    session: TrashSessionUiModel,
    isMutating: Boolean,
    onRestoreClicked: (MeditationSessionId) -> Unit,
    onPurgeClicked: (MeditationSessionId) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HorizontalDivider()
        Text(
            text = session.dateText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
        Row {
            Text(session.durationText, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(6.dp))
            Text("·", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(6.dp))
            Text(session.techniqueText, style = MaterialTheme.typography.bodyMedium)
        }
        if (session.notePreview != null) {
            Text(
                text = session.notePreview,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onRestoreClicked(session.id) },
                enabled = !isMutating,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Restaurar sesión del ${session.dateText}" },
            ) {
                Text("Restaurar")
            }
            TextButton(
                onClick = { onPurgeClicked(session.id) },
                enabled = !isMutating,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Eliminar definitivamente sesión del ${session.dateText}" },
            ) {
                Text("Eliminar definitivamente")
            }
        }
    }
}
