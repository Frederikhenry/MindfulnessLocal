package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory

@Composable
fun PracticeGuideScreen(
    initialTab: Int = 0,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeInitialTab = initialTab.coerceIn(0, 2)
    var selectedTab by rememberSaveable(safeInitialTab) { mutableIntStateOf(safeInitialTab) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<ObservationConceptualCategory?>(null) }
    var activeHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }
    val isDarkTheme = isSystemInDarkTheme()

    val filteredDictionary = remember(searchQuery, selectedCategory) {
        PracticeGuideCatalog.filterDictionary(searchQuery, selectedCategory)
    }

    BackHandler(onBack = onNavigateBack)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("practice-guide-screen"),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("practice-guide-back-button"),
                    ) {
                        Text("Volver")
                    }
                    Text(
                        text = "Guía práctica",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    ContextualHelpButton(
                        topic = ContextualHelpTopic.RIR_CALIBRATION,
                        onClick = { activeHelpTopic = it },
                        testTag = "practice-guide-help-button",
                    )
                }
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Escala 0–10") },
                    modifier = Modifier.testTag("guide-tab-calibration"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Emociones y señales") },
                    modifier = Modifier.testTag("guide-tab-dictionary"),
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Ejemplos") },
                    modifier = Modifier.testTag("guide-tab-examples"),
                )
            }

            when (selectedTab) {
                0 -> CalibrationTabContent()
                1 -> DictionaryTabContent(
                    query = searchQuery,
                    selectedCategory = selectedCategory,
                    entries = filteredDictionary,
                    isDarkTheme = isDarkTheme,
                    onQueryChanged = { searchQuery = it },
                    onCategorySelected = { selectedCategory = it },
                )
                else -> ExamplesTabContent()
            }
        }
    }

    activeHelpTopic?.let { topic ->
        ContextualHelpSheet(
            topic = topic,
            onDismiss = { activeHelpTopic = null },
        )
    }
}

@Composable
private fun CalibrationTabContent() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("guide-calibration-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Cómo calificarte con criterio práctico (estilo RIR)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    PracticeGuideCatalog.calibrationIntroBullets.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
        items(
            items = PracticeGuideCatalog.scaleGuides,
            key = { it.field.name },
        ) { guide ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = guide.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = guide.whatItMeasures,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = guide.directionNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                    guide.anchors.forEach { anchor ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${anchor.rangeLabel} · ${anchor.title}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = anchor.concreteSignal,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = guide.practicalExample,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
        item {
            Text(
                text = "Diferencias clave para conocerte mejor",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        items(
            items = PracticeGuideCatalog.conceptDistinctions,
            key = { it.title },
        ) { distinction ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = distinction.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = distinction.comparison,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "En la práctica: ${distinction.realScenario}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DictionaryTabContent(
    query: String,
    selectedCategory: ObservationConceptualCategory?,
    entries: List<PracticeDictionaryEntry>,
    isDarkTheme: Boolean,
    onQueryChanged: (String) -> Unit,
    onCategorySelected: (ObservationConceptualCategory?) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("guide-dictionary-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guide-dictionary-search"),
                label = { Text("Buscar emoción, sensación o duda") },
                placeholder = { Text("Ej: ansiedad, tensión, calma, errante") },
                singleLine = true,
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { onQueryChanged("") },
                            modifier = Modifier.semantics { contentDescription = "Limpiar búsqueda de guía" },
                        ) {
                            Text("✕", fontWeight = FontWeight.Bold)
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onCategorySelected(null) },
                    label = { Text("Todas") },
                )
                ObservationConceptualCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onCategorySelected(if (selectedCategory == cat) null else cat) },
                        label = { Text(cat.sectionTitle) },
                    )
                }
            }
        }
        if (entries.isEmpty()) {
            item {
                Text(
                    text = "No encontramos coincidencias exactas para \"$query\". Si la sensación es propia tuya, recuerda que en el registro puedes crear cualquier opción en un toque.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = entries,
                key = { it.id },
            ) { entry ->
                val family = MnemonicColorPolicy.familyForObservationKey(entry.canonicalKey)
                val palette = MnemonicColorPolicy.semanticPaletteOrNull(family, isDarkTheme)
                Surface(
                    color = palette?.container?.copy(alpha = 0.55f)
                        ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        1.dp,
                        palette?.indicator ?: MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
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
                                text = if (palette != null) "${palette.symbol} ${entry.term}" else entry.term,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette?.content ?: MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = entry.category.sectionTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette?.content ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "Qué es: ${entry.whatItMeans}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Cómo se siente: ${entry.howItFeels}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Ejemplo real: ${entry.practicalExample}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "No confundir con: ${entry.dontConfuseWith}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun ExamplesTabContent() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("guide-examples-list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "No hace falta llenar todos los campos en cada sesión. Mira 4 formas reales de anotar rápido y aprender de tu práctica:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(
            items = PracticeGuideCatalog.guidedExamples,
            key = { it.title },
        ) { example ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = example.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = example.contextSummary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    HorizontalDivider()
                    example.suggestedEntries.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Para qué sirve: ${example.whyItHelps}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
