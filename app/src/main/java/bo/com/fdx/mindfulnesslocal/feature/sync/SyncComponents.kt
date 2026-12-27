package bo.com.fdx.mindfulnesslocal.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SyncStatusPill(
    status: SyncStatusSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presentation = status.toVisualPresentation()
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = presentation.containerColor,
        contentColor = presentation.contentColor,
        tonalElevation = 1.dp,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("home-sync-status-pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(presentation.dotColor),
            )
            Icon(
                painter = painterResource(presentation.iconRes),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = presentation.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SyncAccountCard(
    uiState: SyncAccountUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onModeSelected: (Boolean) -> Unit,
    onSubmitAuth: () -> Unit,
    onWifiOnlyToggled: (Boolean) -> Unit,
    onSyncNowClicked: () -> Unit,
    onSignOutClicked: () -> Unit,
    onDismissMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = uiState.status
    val presentation = status.toVisualPresentation()

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sync-account-card"),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cloud_sync),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Sincronización en tiempo real",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Una sola base local + Supabase con tu correo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    color = presentation.containerColor,
                    contentColor = presentation.contentColor,
                    shape = CircleShape,
                ) {
                    Text(
                        text = presentation.badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Text(
                text = presentation.detailText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (uiState.isSubmittingAuth || uiState.isTriggeringSync || status.connectionState == SyncConnectionState.SYNCING) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (val auth = status.authState) {
                is SyncAuthState.SignedIn -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Cuenta conectada: ${auth.email}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (status.pendingOutboxCount == 0) {
                                    "Cola local al día · 0 cambios pendientes"
                                } else {
                                    "Pendientes por subir: ${status.pendingOutboxCount} cambios"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            status.lastSyncedAtEpochMs?.let { epoch ->
                                Text(
                                    text = "Última sincronización: ${formatEpochForUi(epoch)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_wifi),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "Solo sincronizar con Wi-Fi",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = if (uiState.wifiOnlyEnabled) {
                                        "Pausa subida/realtime en datos móviles"
                                    } else {
                                        "Sincroniza en tiempo real con Wi-Fi o datos"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = uiState.wifiOnlyEnabled,
                            onCheckedChange = onWifiOnlyToggled,
                            modifier = Modifier.testTag("sync-wifi-only-switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onSyncNowClicked,
                            enabled = !uiState.isTriggeringSync,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sync-now-button"),
                        ) {
                            Text("Sincronizar ahora")
                        }
                        OutlinedButton(
                            onClick = onSignOutClicked,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sync-sign-out-button"),
                        ) {
                            Text("Cerrar sesión")
                        }
                    }
                }

                SyncAuthState.SignedOut -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilterChip(
                            selected = !uiState.isCreateAccountMode,
                            onClick = { onModeSelected(false) },
                            label = { Text("Iniciar sesión") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sync-mode-signin-chip"),
                        )
                        FilterChip(
                            selected = uiState.isCreateAccountMode,
                            onClick = { onModeSelected(true) },
                            label = { Text("Crear cuenta") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sync-mode-signup-chip"),
                        )
                    }

                    OutlinedTextField(
                        value = uiState.email,
                        onValueChange = onEmailChanged,
                        label = { Text("Correo electrónico") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync-email-field"),
                    )

                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = onPasswordChanged,
                        label = { Text("Contraseña (mín. 6 caracteres)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync-password-field"),
                    )

                    if (!status.isConfigured) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Modo compilación sin credenciales Supabase. Añade SUPABASE_URL y SUPABASE_PUBLISHABLE_KEY en local.properties (sin subirlo a Git) para activar sincronización entre tus teléfonos.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Button(
                        onClick = onSubmitAuth,
                        enabled = !uiState.isSubmittingAuth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("sync-submit-auth-button"),
                    ) {
                        Text(
                            text = if (uiState.isCreateAccountMode) {
                                "Crear cuenta y sincronizar"
                            } else {
                                "Conectar cuenta"
                            },
                        )
                    }
                }
            }

            uiState.infoMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissMessages) {
                            Text("OK")
                        }
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissMessages) {
                            Text("Cerrar")
                        }
                    }
                }
            }
        }
    }
}

private data class SyncVisualPresentation(
    val shortLabel: String,
    val badgeText: String,
    val detailText: String,
    val iconRes: Int,
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val dotColor: androidx.compose.ui.graphics.Color,
)

@Composable
private fun SyncStatusSnapshot.toVisualPresentation(): SyncVisualPresentation {
    val colors = MaterialTheme.colorScheme
    return when (connectionState) {
        SyncConnectionState.REALTIME_ACTIVE -> SyncVisualPresentation(
            shortLabel = "Sincronizado",
            badgeText = "En vivo",
            detailText = "Tus sesiones, notas, gratitudes y técnicas se actualizan al instante en tus dispositivos Android.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            dotColor = colors.primary,
        )
        SyncConnectionState.SYNCING -> SyncVisualPresentation(
            shortLabel = "Sincronizando…",
            badgeText = "Sincronizando",
            detailText = "Enviando y combinando cambios de forma segura con tu cuenta.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            dotColor = colors.primary,
        )
        SyncConnectionState.WAITING_FOR_WIFI -> SyncVisualPresentation(
            shortLabel = if (pendingOutboxCount > 0) "Esperando Wi-Fi ($pendingOutboxCount)" else "Solo Wi-Fi",
            badgeText = "Esperando Wi-Fi",
            detailText = "Tus cambios quedan guardados en Room (ancla.db) y se sincronizarán al entrar a la red Wi-Fi.",
            iconRes = R.drawable.ic_wifi,
            containerColor = colors.tertiaryContainer,
            contentColor = colors.onTertiaryContainer,
            dotColor = colors.tertiary,
        )
        SyncConnectionState.OFFLINE -> SyncVisualPresentation(
            shortLabel = if (pendingOutboxCount > 0) "Offline ($pendingOutboxCount)" else "Offline",
            badgeText = "Sin red",
            detailText = "Trabajando 100% offline. La cola local subirá tus cambios cuando vuelva internet.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurfaceVariant,
            dotColor = colors.outline,
        )
        SyncConnectionState.CONNECTING -> SyncVisualPresentation(
            shortLabel = "Conectando…",
            badgeText = "Conectando",
            detailText = "Estableciendo canal en tiempo real con Supabase…",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            dotColor = colors.primary,
        )
        SyncConnectionState.ERROR -> SyncVisualPresentation(
            shortLabel = "Sync pendiente",
            badgeText = "Reintentar",
            detailText = "No se pudo sincronizar recientemente. Tus datos locales siguen seguros y puedes reintentar manualmente.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.errorContainer,
            contentColor = colors.onErrorContainer,
            dotColor = colors.error,
        )
        SyncConnectionState.SIGNED_OUT -> SyncVisualPresentation(
            shortLabel = "Solo local · Conectar",
            badgeText = "Sin cuenta",
            detailText = "Tu historial se guarda en este dispositivo. Inicia sesión con tu correo para sincronizarlo entre teléfonos.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            dotColor = colors.outline,
        )
        SyncConnectionState.UNCONFIGURED -> SyncVisualPresentation(
            shortLabel = "Solo local",
            badgeText = "Local",
            detailText = "La compilación actual funciona 100% offline. Puedes mantener tus copias ZIP locales o configurar Supabase.",
            iconRes = R.drawable.ic_cloud_sync,
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurfaceVariant,
            dotColor = colors.outline,
        )
    }
}

private fun formatEpochForUi(epochMs: Long): String = runCatching {
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))
}.getOrDefault("Reciente")
