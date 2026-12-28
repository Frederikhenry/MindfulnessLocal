package bo.com.fdx.mindfulnesslocal.feature.insights

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightMetricType
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightsRange
import bo.com.fdx.mindfulnesslocal.domain.usecase.MetricComparisonStat
import bo.com.fdx.mindfulnesslocal.domain.usecase.MissingAuditDimension
import bo.com.fdx.mindfulnesslocal.domain.usecase.MissingFieldStat
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationInsightStat
import bo.com.fdx.mindfulnesslocal.domain.usecase.PracticeInsightsSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.TechniqueInsightStat
import bo.com.fdx.mindfulnesslocal.domain.usecase.WeeklyPracticeBucket
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitHeatmapCanvasCard
import bo.com.fdx.mindfulnesslocal.feature.habits.MonthlyEvolutionAndLevelsSection
import bo.com.fdx.mindfulnesslocal.feature.habits.WhatWorksBestSection
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpButton
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpSheet
import bo.com.fdx.mindfulnesslocal.feature.manualsession.ContextualHelpTopic
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MnemonicColorPolicy
import bo.com.fdx.mindfulnesslocal.feature.manualsession.MnemonicSemanticFamily
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.util.Locale
import kotlin.math.abs

@Composable
fun PracticeInsightsRoute(
    viewModel: PracticeInsightsViewModel,
    onNavigateBack: () -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    onOpenSessionDetail: (MeditationSessionId) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PracticeInsightsScreen(
        state = state,
        onBackClicked = onNavigateBack,
        onRangeSelected = viewModel::onRangeSelected,
        onOpenPracticeGuide = onOpenPracticeGuide,
        onOpenSessionDetail = onOpenSessionDetail,
        onOpenHistory = onOpenHistory,
        showBackButton = showBackButton,
        modifier = modifier,
    )
}

@Composable
fun PracticeInsightsScreen(
    state: PracticeInsightsUiState,
    onBackClicked: () -> Unit,
    onRangeSelected: (InsightsRange) -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    onOpenSessionDetail: (MeditationSessionId) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (showBackButton) {
        BackHandler(onBack = onBackClicked)
    }
    val isDarkTheme = isSystemInDarkTheme()
    var activeHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("insights-screen"),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showBackButton) {
                            TextButton(onClick = onBackClicked) {
                                Text("Volver")
                            }
                        }
                        Text(
                            text = "Análisis local",
                            modifier = Modifier.padding(start = if (showBackButton) 0.dp else 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenPracticeGuide(0) }) {
                            Text("Guía 0–10")
                        }
                        ContextualHelpButton(
                            topic = ContextualHelpTopic.INSIGHTS_OVERVIEW,
                            onClick = { activeHelpTopic = it },
                            testTag = "help-button-insights-overview",
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .testTag("insights-lazy-list"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Spacer(Modifier.height(4.dp))
                RangeSelectorRow(
                    selected = state.selectedRange,
                    onRangeSelected = onRangeSelected,
                )
            }

            when {
                state.isLoading -> item {
                    Text(
                        text = "Calculando estadísticas en este dispositivo...",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                state.loadError != null -> item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.loadError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                state.snapshot != null -> {
                    val snapshot = state.snapshot
                    state.habitSnapshot?.let { habit ->
                        item {
                            MonthlyEvolutionAndLevelsSection(snapshot = habit)
                        }
                        item {
                            HabitHeatmapCanvasCard(snapshot = habit)
                        }
                        item {
                            WhatWorksBestSection(snapshot = habit)
                        }
                    }

                    item {
                        KpiOverviewCard(snapshot = snapshot)
                    }

                    item {
                        StrengthsAndWatchAreasSection(
                            snapshot = snapshot,
                            isDarkTheme = isDarkTheme,
                            onOpenHelp = { activeHelpTopic = it },
                        )
                    }

                    item {
                        BeforeAfterComparisonCard(
                            snapshot = snapshot,
                            isDarkTheme = isDarkTheme,
                            onOpenHelp = { activeHelpTopic = it },
                        )
                    }

                    item {
                        MissingDataAuditCard(
                            snapshot = snapshot,
                            onCompleteLatestMissing = onOpenSessionDetail,
                            onOpenHistory = onOpenHistory,
                            onOpenHelp = { activeHelpTopic = it },
                        )
                    }

                    item {
                        WeeklyPracticeChartCard(
                            buckets = snapshot.weeklyBuckets,
                        )
                    }

                    item {
                        TechniqueBreakdownCard(
                            techniques = snapshot.techniqueBreakdown,
                        )
                    }

                    item {
                        ObservationBreakdownCard(
                            topObservations = snapshot.topObservations,
                            topDifficulties = snapshot.topDifficulties,
                            isDarkTheme = isDarkTheme,
                        )
                    }

                    item {
                        Spacer(Modifier.height(16.dp))
                    }
                }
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
private fun RangeSelectorRow(
    selected: InsightsRange,
    onRangeSelected: (InsightsRange) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InsightsRange.entries.forEach { range ->
            val isSelected = range == selected
            Surface(
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .testTag("insights-range-${range.name}")
                    .clickable(role = Role.Tab, onClick = { onRangeSelected(range) })
                    .semantics {
                        this.selected = isSelected
                        contentDescription = "Rango ${range.label}"
                    },
            ) {
                Text(
                    text = range.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KpiOverviewCard(
    snapshot: PracticeInsightsSnapshot,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-kpi-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Resumen (${snapshot.range.label})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KpiMetricPill("Sesiones", snapshot.totalSessionsInRange.toString())
                KpiMetricPill("Minutos", "${snapshot.totalMinutesInRange} min")
                KpiMetricPill(
                    "Promedio",
                    "${String.format(Locale.US, "%.1f", snapshot.averageMinutesPerSession)} min",
                )
                KpiMetricPill("Días activos", snapshot.activeDaysCount.toString())
                KpiMetricPill("Completitud", "${snapshot.overallCompletenessPercent}%")
            }
            Text(
                text = "Privacidad: análisis 100% local sobre ${snapshot.totalActiveSessionsAllTime} sesiones activas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KpiMetricPill(
    label: String,
    value: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun StrengthsAndWatchAreasSection(
    snapshot: PracticeInsightsSnapshot,
    isDarkTheme: Boolean,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    val calmPalette = MnemonicColorPolicy.semanticPaletteOrNull(MnemonicSemanticFamily.CALM, isDarkTheme)
    val stressPalette = MnemonicColorPolicy.semanticPaletteOrNull(MnemonicSemanticFamily.STRESS, isDarkTheme)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = calmPalette?.container ?: MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("insights-strengths-card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${calmPalette?.symbol ?: "●"} Tus fortalezas observadas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = calmPalette?.content ?: MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    ContextualHelpButton(
                        topic = ContextualHelpTopic.INSIGHTS_OVERVIEW,
                        onClick = onOpenHelp,
                    )
                }
                if (snapshot.strengths.isEmpty()) {
                    Text(
                        text = "Registra sesiones con evaluaciones Antes y Después para descubrir dónde progresas más.",
                        style = MaterialTheme.typography.bodySmall,
                        color = calmPalette?.content ?: MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    snapshot.strengths.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = calmPalette?.content ?: MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        if (snapshot.watchAreas.isNotEmpty()) {
            Surface(
                color = stressPalette?.container ?: MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("insights-watch-areas-card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${stressPalette?.symbol ?: "■"} Puntos a mejorar o observar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = stressPalette?.content ?: MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    snapshot.watchAreas.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = stressPalette?.content ?: MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterComparisonCard(
    snapshot: PracticeInsightsSnapshot,
    isDarkTheme: Boolean,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-before-after-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comparativa Antes → Después (0–10)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${snapshot.pairedSessionsAnyMetric} sesiones comparables (solo pares completos; 0 cuenta como dato real).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ContextualHelpButton(
                    topic = ContextualHelpTopic.RIR_CALIBRATION,
                    onClick = onOpenHelp,
                )
            }

            if (!snapshot.hasAnyPairedComparison) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Aún no tienes sesiones con puntaje Antes y Después en el mismo registro para este rango. Ábrelas en tu historial para completar los valores faltantes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            } else {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val beforeBarColor = MaterialTheme.colorScheme.outline
                val positiveColor = if (isDarkTheme) Color(0xFF70D181) else Color(0xFF1F6E34)
                val neutralColor = MaterialTheme.colorScheme.primary
                val watchColor = if (isDarkTheme) Color(0xFFF09A43) else Color(0xFFA24B00)

                snapshot.metricComparisons.forEach { stat ->
                    BeforeAfterMetricRow(
                        stat = stat,
                        isDarkTheme = isDarkTheme,
                        trackColor = trackColor,
                        beforeBarColor = beforeBarColor,
                        positiveColor = positiveColor,
                        neutralColor = neutralColor,
                        watchColor = watchColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterMetricRow(
    stat: MetricComparisonStat,
    isDarkTheme: Boolean,
    trackColor: Color,
    beforeBarColor: Color,
    positiveColor: Color,
    neutralColor: Color,
    watchColor: Color,
) {
    val field = when (stat.metric) {
        InsightMetricType.STRESS -> SessionAssessmentField.STRESS
        InsightMetricType.ANXIETY -> SessionAssessmentField.ANXIETY
        InsightMetricType.MENTAL_NOISE -> SessionAssessmentField.MENTAL_NOISE
        InsightMetricType.MOOD -> SessionAssessmentField.MOOD
        InsightMetricType.ENERGY -> SessionAssessmentField.ENERGY
        InsightMetricType.FOCUS -> SessionAssessmentField.FOCUS
    }
    val palette = MnemonicColorPolicy.semanticPaletteOrNull(
        MnemonicColorPolicy.familyForAssessmentField(field),
        darkTheme = isDarkTheme,
    )

    val beforeAvg = stat.beforeAverage
    val afterAvg = stat.afterAverage

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${palette?.symbol?.plus(" ") ?: ""}${stat.metric.label}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (stat.pairedCount > 0 && beforeAvg != null && afterAvg != null) {
                val delta = stat.rawDelta ?: 0.0
                val improvement = stat.improvementMagnitude ?: 0.0
                val sign = if (delta >= 0) "+" else ""
                val badge = when {
                    improvement >= 0.4 -> "Mejora"
                    improvement <= -0.3 -> "Atención"
                    else -> "Estable"
                }
                val afterText = String.format(Locale.US, "%.1f", afterAvg)
                val beforeText = String.format(Locale.US, "%.1f", beforeAvg)
                val deltaText = "$sign${String.format(Locale.US, "%.1f", delta)}"
                Text(
                    text = "$beforeText → $afterText ($deltaText · $badge · n=${stat.pairedCount})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = when {
                        improvement >= 0.4 -> positiveColor
                        improvement <= -0.3 -> watchColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            } else {
                val partialHint = when {
                    stat.beforeOnlyCount > 0 || stat.afterOnlyCount > 0 ->
                        "Sin pares (solo Antes: ${stat.beforeOnlyCount}, solo Después: ${stat.afterOnlyCount})"
                    else -> "Sin datos registrados"
                }
                Text(
                    text = partialHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (stat.pairedCount > 0 && beforeAvg != null && afterAvg != null) {
            val improvement = stat.improvementMagnitude ?: 0.0
            val afterBarColor = when {
                improvement >= 0.4 -> positiveColor
                improvement <= -0.3 -> watchColor
                else -> neutralColor
            }
            val beforeFraction = (beforeAvg / 10.0).toFloat().coerceIn(0f, 1f)
            val afterFraction = (afterAvg / 10.0).toFloat().coerceIn(0f, 1f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .semantics {
                        contentDescription = "${stat.metric.label}: Antes ${String.format(Locale.US, "%.1f", beforeAvg)}, Después ${String.format(Locale.US, "%.1f", afterAvg)}"
                    },
            ) {
                val barHeight = 8.dp.toPx()
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, 2.dp.toPx()),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = beforeBarColor,
                    topLeft = Offset(0f, 2.dp.toPx()),
                    size = Size(size.width * beforeFraction, barHeight),
                    cornerRadius = radius,
                )
                val secondTop = 13.dp.toPx()
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, secondTop),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = afterBarColor,
                    topLeft = Offset(0f, secondTop),
                    size = Size(size.width * afterFraction, barHeight),
                    cornerRadius = radius,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Barra superior: Antes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Barra inferior: Después",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MissingDataAuditCard(
    snapshot: PracticeInsightsSnapshot,
    onCompleteLatestMissing: (MeditationSessionId) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-missing-audit-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "¿Qué datos no estás incluyendo?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Auditoría sobre ${snapshot.totalSessionsInRange} sesiones en ${snapshot.range.label}. Completitud general: ${snapshot.overallCompletenessPercent}%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ContextualHelpButton(
                    topic = ContextualHelpTopic.MISSING_DATA_AUDIT,
                    onClick = onOpenHelp,
                    testTag = "help-button-missing-audit",
                )
            }

            if (snapshot.totalSessionsInRange == 0) {
                Text(
                    text = "No hay sesiones en este rango para auditar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val shortNoteStat = snapshot.missingFieldStats.firstOrNull { it.dimension == MissingAuditDimension.SHORT_NOTE }
                val observationsStat = snapshot.missingFieldStats.firstOrNull { it.dimension == MissingAuditDimension.OBSERVATIONS }
                val assessmentStat = snapshot.missingFieldStats.firstOrNull { it.dimension == MissingAuditDimension.ASSESSMENT_AFTER }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (observationsStat != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "${observationsStat.completionPercent}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Reflexiones",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (shortNoteStat != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "${shortNoteStat.completionPercent}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Text(
                                    text = "Notas breves",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (assessmentStat != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "${assessmentStat.completionPercent}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                                Text(
                                    text = "Evaluaciones",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val fillColor = MaterialTheme.colorScheme.primary
                val gapColor = MaterialTheme.colorScheme.error

                snapshot.missingFieldStats.forEach { stat ->
                    MissingFieldRow(
                        stat = stat,
                        trackColor = trackColor,
                        fillColor = fillColor,
                        gapColor = gapColor,
                    )
                }

                val targetId = snapshot.latestSessionMissingPairedAssessmentId
                if (targetId != null) {
                    Button(
                        onClick = { onCompleteLatestMissing(targetId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("insights-complete-latest-button"),
                    ) {
                        Text("Completar última sesión sin evaluación")
                    }
                } else {
                    TextButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Revisar sesiones en el historial")
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingFieldRow(
    stat: MissingFieldStat,
    trackColor: Color,
    fillColor: Color,
    gapColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stat.dimension.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${stat.filledCount}/${stat.totalSessions} · falta ${stat.missingPercent}%",
                style = MaterialTheme.typography.labelMedium,
                color = if (stat.missingPercent >= 50) gapColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .semantics {
                    contentDescription = "${stat.dimension.label}: ${stat.completionPercent}% completo, falta ${stat.missingPercent}%"
                },
        ) {
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = radius,
            )
            val filledWidth = size.width * stat.completionFraction.coerceIn(0f, 1f)
            if (filledWidth > 0f) {
                drawRoundRect(
                    color = fillColor,
                    size = Size(filledWidth, size.height),
                    cornerRadius = radius,
                )
            }
        }
        if (stat.missingCount > 0) {
            Text(
                text = stat.dimension.suggestion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeeklyPracticeChartCard(
    buckets: List<WeeklyPracticeBucket>,
) {
    val peakBarColor = MaterialTheme.colorScheme.primary
    val regularBarColor = peakBarColor.copy(alpha = 0.7f)
    val zeroColor = MaterialTheme.colorScheme.surfaceVariant
    val gridlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val maxMinutes = remember(buckets) { buckets.maxOfOrNull { it.totalMinutes }?.coerceAtLeast(1) ?: 1 }
    val totalPeriodMinutes = remember(buckets) { buckets.sumOf { it.totalMinutes } }
    val activeWeeksCount = remember(buckets) { buckets.count { it.totalMinutes > 0 } }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-weekly-chart-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Actividad semanal (últimas 8 semanas)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$totalPeriodMinutes min totales · $activeWeeksCount semanas activas · Máx: ${maxMinutes}m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .semantics {
                        val summary = buckets.joinToString(", ") { "${it.label}: ${it.totalMinutes} min" }
                        contentDescription = "Gráfico semanal de minutos: $summary"
                    },
            ) {
                val chartTop = 8.dp.toPx()
                val chartBottom = size.height - 4.dp.toPx()
                val usableHeight = chartBottom - chartTop

                // Draw reference horizontal guidelines at 100%, 50%, and 0%
                drawLine(
                    color = gridlineColor,
                    start = Offset(0f, chartTop),
                    end = Offset(size.width, chartTop),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = gridlineColor.copy(alpha = 0.25f),
                    start = Offset(0f, chartTop + usableHeight / 2f),
                    end = Offset(size.width, chartTop + usableHeight / 2f),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = gridlineColor,
                    start = Offset(0f, chartBottom),
                    end = Offset(size.width, chartBottom),
                    strokeWidth = 1.dp.toPx(),
                )

                if (buckets.isNotEmpty()) {
                    val slotWidth = size.width / buckets.size.toFloat()
                    val barWidth = (slotWidth * 0.54f).coerceIn(10.dp.toPx(), 26.dp.toPx())
                    buckets.forEachIndexed { index, bucket ->
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val isPeak = bucket.totalMinutes == maxMinutes && maxMinutes > 0
                        val ratio = if (maxMinutes > 0) bucket.totalMinutes.toFloat() / maxMinutes.toFloat() else 0f
                        val barHeight = if (bucket.totalMinutes == 0) {
                            4.dp.toPx()
                        } else {
                            (usableHeight * ratio).coerceAtLeast(8.dp.toPx())
                        }
                        val top = chartBottom - barHeight
                        val fill = when {
                            bucket.totalMinutes == 0 -> zeroColor
                            isPeak -> peakBarColor
                            else -> regularBarColor
                        }
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                buckets.forEach { bucket ->
                    val isPeak = bucket.totalMinutes == maxMinutes && maxMinutes > 0
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "${bucket.totalMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                            color = if (isPeak) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TechniqueBreakdownCard(
    techniques: List<TechniqueInsightStat>,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-techniques-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Constancia y distribución de técnicas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Porcentaje de sesiones y tiempo dedicado por técnica",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (techniques.isEmpty()) {
                Text(
                    text = "Aún no hay sesiones en este rango.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val primaryBarColor = MaterialTheme.colorScheme.primary
                val secondaryBarColor = MaterialTheme.colorScheme.secondary
                techniques.forEachIndexed { index, tech ->
                    val isTop = index == 0
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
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
                                Surface(
                                    color = if (isTop) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.extraSmall,
                                ) {
                                    Text(
                                        text = "#${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTop) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = tech.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isTop) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${tech.sessionsCount} ses · ${tech.totalMinutes} min (${tech.sharePercent}%)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isTop) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isTop) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .semantics {
                                    contentDescription = "${tech.name}: ${tech.sharePercent}% (${tech.sessionsCount} sesiones, ${tech.totalMinutes} min)"
                                },
                        ) {
                            val r = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            drawRoundRect(color = trackColor, size = size, cornerRadius = r)
                            val fillWidth = (size.width * (tech.sharePercent / 100f).coerceIn(0f, 1f))
                            if (fillWidth > 0f) {
                                drawRoundRect(
                                    color = if (isTop) primaryBarColor else secondaryBarColor,
                                    size = Size(fillWidth, size.height),
                                    cornerRadius = r,
                                )
                            }
                        }
                        if (tech.pairedImprovementCount > 0) {
                            val notes = buildList {
                                tech.averageStressDelta?.let { d ->
                                    val prefix = if (d >= 0) "+" else "-"
                                    add("Estrés $prefix${String.format(Locale.US, "%.1f", abs(d))}")
                                }
                                tech.averageFocusDelta?.let { d ->
                                    val prefix = if (d >= 0) "+" else "-"
                                    add("Foco $prefix${String.format(Locale.US, "%.1f", abs(d))}")
                                }
                            }
                            if (notes.isNotEmpty()) {
                                Text(
                                    text = "Cambio promedio (${tech.pairedImprovementCount} comparadas): ${notes.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObservationBreakdownCard(
    topObservations: List<ObservationInsightStat>,
    topDifficulties: List<ObservationInsightStat>,
    isDarkTheme: Boolean,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights-observations-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Emociones, sensaciones y obstáculos frecuentes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (topObservations.isEmpty()) {
                Text(
                    text = "Todavía no registraste etiquetas de reflexión en este rango.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                topObservations.forEach { obs ->
                    val family = MnemonicColorPolicy.familyForObservationKey(obs.canonicalKey)
                    val palette = MnemonicColorPolicy.semanticPaletteOrNull(family, darkTheme = isDarkTheme)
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
                                text = obs.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${obs.sessionsCount} ses (${obs.sharePercent}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (topDifficulties.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Obstáculos más repetidos: ${topDifficulties.joinToString(", ") { "${it.name} (${it.sessionsCount})" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
