package bo.com.fdx.mindfulnesslocal.feature.habits

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.GratitudeCapsule
import bo.com.fdx.mindfulnesslocal.domain.usecase.HabitAndValueSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.WhatWorksBestInsight
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CAPSULE_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-BO"))

@Composable
private fun rememberHabitReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f,
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun SessionCelebrationCard(
    celebration: SessionCelebrationBannerState?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberHabitReducedMotion()
    AnimatedVisibility(
        visible = celebration != null,
        enter = if (reducedMotion) EnterTransition.None else fadeIn() + expandVertically(),
        exit = if (reducedMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
    ) {
        if (celebration != null) {
            val rippleProgress = remember(celebration.latestSessionId) { Animatable(if (reducedMotion) 1f else 0f) }
            LaunchedEffect(celebration.latestSessionId, reducedMotion) {
                if (!reducedMotion) {
                    rippleProgress.snapTo(0f)
                    rippleProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                    )
                }
            }

            val colors = MaterialTheme.colorScheme
            ElevatedCard(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("session-celebration-card"),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (!reducedMotion) {
                        val ringColor = colors.primary
                        val sparkColor = colors.tertiary
                        Canvas(
                            modifier = Modifier
                                .matchParentSize(),
                        ) {
                            val t = rippleProgress.value
                            val center = Offset(size.width * 0.86f, size.height * 0.34f)
                            val radius = (size.minDimension * 0.25f) + (size.minDimension * 0.45f * t)
                            val alpha = (1f - t).coerceIn(0f, 0.28f)
                            drawCircle(
                                color = ringColor.copy(alpha = alpha),
                                radius = radius,
                                center = center,
                                style = Stroke(width = 3.dp.toPx()),
                            )
                            drawCircle(
                                color = sparkColor.copy(alpha = alpha * 0.85f),
                                radius = radius * 0.62f,
                                center = center,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }

                    Surface(
                        color = colors.tertiaryContainer.copy(alpha = 0.72f),
                        contentColor = colors.onTertiaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_flame),
                                        contentDescription = null,
                                        tint = colors.onTertiaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = if (celebration.addedMinutes > 0) {
                                            "¡Pausa guardada (+${celebration.addedMinutes} min)!"
                                        } else {
                                            "¡Pausa guardada!"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("dismiss-celebration-button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Cerrar celebración",
                                    )
                                }
                            }

                            val streakText = if (celebration.streakDays == 1) {
                                "1 día seguido de anclaje"
                            } else {
                                "${celebration.streakDays} días seguidos de anclaje"
                            }
                            Text(
                                text = "$streakText · Meta semanal ${celebration.weeklyCompletedDays}/${celebration.weeklyGoalDays} días",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Nivel ${celebration.levelTitle} · Escudos de Pausa disponibles: ${celebration.availableShields}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitJourneyPulseSection(
    snapshot: HabitAndValueSnapshot,
    onOpenInsights: () -> Unit,
    onOpenGoalSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit-journey-pulse-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.testTag("habit-streak-badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = if (snapshot.practicedToday) {
                            colors.primaryContainer
                        } else {
                            colors.secondaryContainer
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_flame),
                            contentDescription = null,
                            tint = if (snapshot.practicedToday) {
                                colors.onPrimaryContainer
                            } else {
                                colors.onSecondaryContainer
                            },
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = when (snapshot.currentStreakDays) {
                                0 -> "Comienza una racha serena hoy"
                                1 -> "Racha actual: 1 día"
                                else -> "Racha actual: ${snapshot.currentStreakDays} días"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = when {
                                snapshot.practicedToday -> "Ya anclaste tu práctica de hoy. Mejor racha: ${snapshot.bestStreakDays} d."
                                snapshot.isStreakAtRisk -> "Aún puedes practicar hoy para proteger tu racha (${snapshot.currentStreakDays} d)."
                                else -> "Un respiro consciente hoy suma constancia sin presión."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("habit-shields-badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (snapshot.availableShields >= snapshot.maxShields) {
                                "Escudos de Pausa: ${snapshot.availableShields}/${snapshot.maxShields} (máx.)"
                            } else {
                                "Escudos: ${snapshot.availableShields}/${snapshot.maxShields} · ${snapshot.daysTowardsNextShield}/${snapshot.daysPerShieldTarget} d al próx."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface,
                        )
                    }
                }

                Surface(
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("habit-level-badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_trophy),
                            contentDescription = null,
                            tint = colors.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Nivel ${snapshot.currentLevel.index + 1}: ${snapshot.currentLevel.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface,
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("habit-weekly-goal-bar"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Meta semanal: ${snapshot.weeklyCompletedDays} de ${snapshot.weeklyGoalDays} días",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "${snapshot.weeklyMinutes} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val weeklyFraction = if (snapshot.weeklyGoalDays <= 0) {
                    1f
                } else {
                    (snapshot.weeklyCompletedDays.toFloat() / snapshot.weeklyGoalDays.toFloat()).coerceIn(0f, 1f)
                }
                LinearProgressIndicator(
                    progress = { weeklyFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                )
            }

            Surface(
                color = if (snapshot.weeklyChallenge.isCompleted) {
                    colors.tertiaryContainer
                } else {
                    colors.surfaceContainerLow
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("habit-weekly-challenge-card"),
            ) {
                val challengeContentColor = if (snapshot.weeklyChallenge.isCompleted) {
                    colors.onTertiaryContainer
                } else {
                    colors.onSurface
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reto de esta semana: ${snapshot.weeklyChallenge.title}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = challengeContentColor,
                        )
                        Text(
                            text = "${snapshot.weeklyChallenge.current}/${snapshot.weeklyChallenge.target}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = challengeContentColor,
                        )
                    }
                    Text(
                        text = snapshot.weeklyChallenge.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (snapshot.weeklyChallenge.isCompleted) {
                            colors.onTertiaryContainer
                        } else {
                            colors.onSurfaceVariant
                        },
                    )
                    LinearProgressIndicator(
                        progress = { snapshot.weeklyChallenge.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onOpenGoalSettings,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Ajustar meta (${snapshot.weeklyGoalDays} d/sem)")
                }
                TextButton(
                    onClick = onOpenInsights,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Ver camino y mapa")
                }
            }
        }
    }
}

@Composable
fun GratitudeCapsuleCard(
    capsule: GratitudeCapsule,
    onOpenSession: (MeditationSessionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.secondaryContainer.copy(alpha = 0.65f),
        contentColor = colors.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .testTag("gratitude-capsule-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (capsule.isGratitude) {
                    "Cápsula de gratitud"
                } else {
                    "Eco de tu práctica"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "“${capsule.text}”",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${capsule.date.format(CAPSULE_DATE_FORMAT)} · ${capsule.techniqueName}",
                    style = MaterialTheme.typography.labelSmall,
                )
                TextButton(
                    onClick = { onOpenSession(capsule.sessionId) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("gratitude-capsule-open-button"),
                ) {
                    Text("Abrir recuerdo")
                }
            }
        }
    }
}

@Composable
fun PersonalDiscoveryHighlightBanner(
    insight: WhatWorksBestInsight,
    onOpenInsights: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("personal-discovery-banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Lo que mejor te funciona · ${insight.categoryLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = insight.headline,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
            }
            TextButton(
                onClick = onOpenInsights,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("personal-discovery-open-insights-button"),
            ) {
                Text("Explorar")
            }
        }
    }
}

@Composable
fun HabitHeatmapCanvasCard(
    snapshot: HabitAndValueSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDarkTheme = isSystemInDarkTheme()

    val emptyCellColor = if (isDarkTheme) Color(0xFF283032) else Color(0xFFE7ECE9)
    val lowColor = if (isDarkTheme) Color(0xFF3E6B5D) else Color(0xFFA7D3C0)
    val midColor = if (isDarkTheme) Color(0xFF4F8E78) else Color(0xFF69B398)
    val highColor = if (isDarkTheme) Color(0xFF6EC2A4) else Color(0xFF2E7D63)
    val shieldFillColor = if (isDarkTheme) Color(0xFF5A4B2E) else Color(0xFFF6E7C3)
    val shieldBorderColor = if (isDarkTheme) Color(0xFFE4B95B) else Color(0xFFB37917)

    val activeDaysCount = snapshot.heatmapDays.count { it.sessionsCount > 0 }
    val shieldedCount = snapshot.heatmapDays.count { it.isShieldedDay }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit-heatmap-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Mapa de constancia (últimas 16 semanas)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "$activeDaysCount días practicados y $shieldedCount días protegidos con Escudo de Pausa en los últimos 112 días.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .testTag("habit-heatmap-canvas")
                    .semantics {
                        contentDescription =
                            "Calendario de constancia de 16 semanas: $activeDaysCount días con práctica y $shieldedCount días con escudo"
                    },
            ) {
                val columns = ComputeHabitAndValueUseCase.HEATMAP_WEEKS
                val rows = 7
                val spacing = 4.dp.toPx()
                val cellWidth = ((size.width - spacing * (columns - 1)) / columns).coerceAtLeast(4f)
                val cellHeight = ((size.height - spacing * (rows - 1)) / rows).coerceAtLeast(4f)
                val cellSide = minOf(cellWidth, cellHeight)
                val totalGridWidth = cellSide * columns + spacing * (columns - 1)
                val startX = ((size.width - totalGridWidth) / 2f).coerceAtLeast(0f)

                snapshot.heatmapDays.forEachIndexed { index, cell ->
                    val col = index / rows
                    val row = index % rows
                    if (col >= columns) return@forEachIndexed
                    val left = startX + col * (cellSide + spacing)
                    val top = row * (cellSide + spacing)
                    val corner = CornerRadius(cellSide * 0.24f, cellSide * 0.24f)

                    if (cell.isFuture) {
                        drawRoundRect(
                            color = emptyCellColor.copy(alpha = 0.28f),
                            topLeft = Offset(left, top),
                            size = Size(cellSide, cellSide),
                            cornerRadius = corner,
                        )
                    } else {
                        val fill = when {
                            cell.sessionsCount == 0 && cell.isShieldedDay -> shieldFillColor
                            cell.sessionsCount == 0 -> emptyCellColor
                            cell.minutes < 10 -> lowColor
                            cell.minutes < 25 -> midColor
                            else -> highColor
                        }
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, top),
                            size = Size(cellSide, cellSide),
                            cornerRadius = corner,
                        )
                        if (cell.isShieldedDay) {
                            drawRoundRect(
                                color = shieldBorderColor,
                                topLeft = Offset(left, top),
                                size = Size(cellSide, cellSide),
                                cornerRadius = corner,
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Menos minutos → Más minutos",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Borde dorado = Escudo usado",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun WhatWorksBestSection(
    snapshot: HabitAndValueSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("what-works-best-section"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Qué te funciona mejor (en este dispositivo)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            if (snapshot.whatWorksBest.isEmpty()) {
                Text(
                    text = "Completa al menos 2 sesiones con evaluación Antes y Después en una técnica, horario o duración para descubrir patrones reales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                snapshot.whatWorksBest.forEachIndexed { index, insight ->
                    Surface(
                        color = colors.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("what-works-best-card-$index"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = insight.categoryLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = insight.headline,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = insight.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyEvolutionAndLevelsSection(
    snapshot: HabitAndValueSnapshot,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val evo = snapshot.monthlyEvolution
    val hoursText = String.format(Locale.US, "%.1f", evo.lifetimeMinutes / 60.0)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("monthly-evolution-section"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Evolución mensual y tiempo acumulado",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Total acumulado: $hoursText horas (${evo.lifetimeSessions} sesiones)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary,
                )
                val deltaText = when {
                    evo.sessionsDelta > 0 -> "+${evo.sessionsDelta} sesiones vs el mes pasado"
                    evo.sessionsDelta < 0 -> "${evo.sessionsDelta} sesiones vs el mes pasado"
                    else -> "Mismo ritmo de sesiones que el mes pasado"
                }
                Text(
                    text = "Este mes: ${evo.currentMonthSessions} sesiones (${evo.currentMonthMinutes} min en ${evo.currentMonthActiveDays} días). $deltaText.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ancla-levels-badges-section"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trophy),
                        contentDescription = null,
                        tint = colors.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Camino de Ancla · Nivel ${snapshot.currentLevel.index + 1}: ${snapshot.currentLevel.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = snapshot.currentLevel.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { snapshot.levelProgressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                )
                val next = snapshot.nextLevel
                if (next != null) {
                    Text(
                        text = "Siguiente nivel (${next.title}): ${next.minSessions} sesiones y ${next.minMinutes} min acumulados.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Has alcanzado la cima serena del Camino de Ancla.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
                    )
                }

                HorizontalDivider(color = colors.outlineVariant)

                Text(
                    text = "Hitos de práctica",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    snapshot.unlockedBadges.forEach { badge ->
                        Surface(
                            color = if (badge.unlocked) {
                                colors.primaryContainer
                            } else {
                                colors.surfaceContainerLow
                            },
                            shape = MaterialTheme.shapes.small,
                            border = if (badge.unlocked) {
                                null
                            } else {
                                BorderStroke(1.dp, colors.outlineVariant)
                            },
                            modifier = Modifier.testTag("milestone-badge-${badge.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (badge.unlocked) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Desbloqueado",
                                        tint = colors.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Text(
                                    text = badge.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (badge.unlocked) {
                                        colors.onPrimaryContainer
                                    } else {
                                        colors.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitGoalsAndRemindersCard(
    habitState: HabitUiState,
    onWeeklyGoalSelected: (Int) -> Unit,
    onDailyReminderToggled: (Boolean) -> Unit,
    onReminderTimeChanged: (Int, Int) -> Unit,
    onStreakAtRiskReminderToggled: (Boolean) -> Unit,
    onShowGratitudeCapsuleChanged: (Boolean) -> Unit,
    onDismissFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = habitState.preferences
    var permissionDeniedWarning by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDeniedWarning = null
            onDailyReminderToggled(true)
        } else {
            permissionDeniedWarning =
                "Sin permiso de notificaciones no podemos enviar el recordatorio diario. Puedes habilitarlo luego en Ajustes del sistema."
            onDailyReminderToggled(false)
        }
    }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit-goals-reminders-card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Hábito, meta semanal y recordatorios",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Meta semanal flexible (con Escudos de Pausa automáticos cada 5 días practicados):",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (ComputeHabitAndValueUseCase.MIN_WEEKLY_GOAL_DAYS..ComputeHabitAndValueUseCase.MAX_WEEKLY_GOAL_DAYS).forEach { days ->
                    FilterChip(
                        selected = prefs.weeklyGoalDays == days,
                        onClick = { onWeeklyGoalSelected(days) },
                        label = { Text("$days días") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("weekly-goal-chip-$days"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Recordatorio diario amable",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Notificación local suave solo si todavía no registraste práctica hoy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = prefs.dailyReminderEnabled,
                    onCheckedChange = { wantEnabled ->
                        permissionDeniedWarning = null
                        if (!wantEnabled) {
                            onDailyReminderToggled(false)
                        } else if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onDailyReminderToggled(true)
                        }
                    },
                    modifier = Modifier.testTag("daily-reminder-switch"),
                )
            }

            if (prefs.dailyReminderEnabled) {
                val timeLabel = String.format(
                    Locale.ROOT,
                    "%02d:%02d",
                    prefs.reminderHour,
                    prefs.reminderMinute,
                )
                OutlinedButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, pickedHour, pickedMinute ->
                                onReminderTimeChanged(pickedHour, pickedMinute)
                            },
                            prefs.reminderHour,
                            prefs.reminderMinute,
                            true,
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("reminder-time-button"),
                ) {
                    Text("Hora del recordatorio: $timeLabel")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Aviso de racha o escudo",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Menciona suavemente cuando tu racha esté lista para protegerse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.streakAtRiskReminderEnabled,
                        onCheckedChange = onStreakAtRiskReminderToggled,
                        modifier = Modifier.testTag("streak-risk-reminder-switch"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Cápsula de gratitud en Inicio",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Muestra una nota o gratitud pasada para reconectar con tu propósito.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = prefs.showGratitudeCapsuleOnHome,
                    onCheckedChange = onShowGratitudeCapsuleChanged,
                    modifier = Modifier.testTag("home-gratitude-capsule-switch"),
                )
            }

            val messageToShow = permissionDeniedWarning ?: habitState.reminderFeedback
            if (messageToShow != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            permissionDeniedWarning = null
                            onDismissFeedback()
                        },
                ) {
                    Text(
                        text = messageToShow,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}
