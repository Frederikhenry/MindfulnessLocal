package bo.com.fdx.mindfulnesslocal.feature.manualsession

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.res.painterResource
import bo.com.fdx.mindfulnesslocal.R
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.feature.sync.SyncStatusPill
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationCatalogDefaults
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.feature.habits.GratitudeCapsuleCard
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitJourneyPulseSection
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitUiState
import bo.com.fdx.mindfulnesslocal.feature.habits.PersonalDiscoveryHighlightBanner
import bo.com.fdx.mindfulnesslocal.feature.habits.SessionCelebrationCard
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField
import bo.com.fdx.mindfulnesslocal.feature.share.ApkShareHelper
import bo.com.fdx.mindfulnesslocal.feature.share.ApkSharePreparationResult
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

enum class ManualSessionPresentationMode {
    FULL,
    HOME_ONLY,
    REGISTER_ONLY,
}

@Composable
fun ManualSessionRoute(
    viewModel: ManualSessionViewModel,
    techniqueCatalogViewModel: TechniqueCatalogViewModel,
    navigationMessage: String? = null,
    showContinuityNotice: Boolean = false,
    onConfigureContinuity: () -> Unit = {},
    onNavigationMessageConsumed: () -> Unit = {},
    onRecentSessionClicked: (MeditationSessionId) -> Unit = {},
    onHistoryClicked: () -> Unit = {},
    onInsightsClicked: () -> Unit = {},
    onPracticeGuideClicked: (Int) -> Unit = {},
    onTrashClicked: () -> Unit = {},
    onBackupClicked: () -> Unit = {},
    presentationMode: ManualSessionPresentationMode = ManualSessionPresentationMode.FULL,
    syncStatus: SyncStatusSnapshot? = null,
    habitState: HabitUiState = HabitUiState(isLoading = false),
    onDismissHabitCelebration: () -> Unit = {},
    onOpenGoalSettings: () -> Unit = {},
    onOpenRegisterSession: () -> Unit = {},
    onOpenSyncSettings: () -> Unit = {},
    onNavigateBack: () -> Unit = {},
    onSessionSaved: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val techniqueCatalogState by techniqueCatalogViewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    if (presentationMode == ManualSessionPresentationMode.REGISTER_ONLY) {
        BackHandler {
            viewModel.flushDraftNow()
            onNavigateBack()
        }
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushDraftNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    ManualSessionScreen(
        state = state,
        techniqueCatalogState = techniqueCatalogState,
        onDateChanged = viewModel::onDateChanged,
        onTimeModeChanged = viewModel::onTimeModeChanged,
        onStartTimeChanged = viewModel::onStartTimeChanged,
        onStartTimePicked = viewModel::onStartTimePicked,
        onDurationChanged = viewModel::onDurationChanged,
        onDurationPresetSelected = viewModel::onDurationPresetSelected,
        onTechniqueChanged = viewModel::onTechniqueChanged,
        onNoteChanged = viewModel::onNoteChanged,
        onClearNoteClicked = viewModel::onClearNoteClicked,
        onGratitudeChanged = viewModel::onGratitudeChanged,
        onClearGratitudeClicked = viewModel::onClearGratitudeClicked,
        onReflectionExpandedChanged = viewModel::onReflectionExpandedChanged,
        onBeforeSectionExpandedChanged = viewModel::onBeforeSectionExpandedChanged,
        onDuringSectionExpandedChanged = viewModel::onDuringSectionExpandedChanged,
        onAfterSectionExpandedChanged = viewModel::onAfterSectionExpandedChanged,
        onFormEntryModeChanged = viewModel::onFormEntryModeChanged,
        onUseLastSessionConfigClicked = viewModel::onUseLastSessionConfigClicked,
        onObservationFilterQueryChanged = viewModel::onObservationFilterQueryChanged,
        onObservationToggled = viewModel::onObservationToggled,
        onObservationRawTextChanged = viewModel::onObservationRawTextChanged,
        onClearObservationRawTextClicked = viewModel::onClearObservationRawTextClicked,
        onCustomObservationCategoryChanged = viewModel::onCustomObservationCategoryChanged,
        onCustomObservationNameChanged = viewModel::onCustomObservationNameChanged,
        onCreateCustomObservationClicked = viewModel::onCreateCustomObservationClicked,
        onSaveClicked = viewModel::onSaveClicked,
        onJumpToNextErrorClicked = viewModel::onJumpToNextErrorClicked,
        onContinueDraftClicked = viewModel::onContinueDraftClicked,
        onViewDraftSummaryClicked = viewModel::onViewDraftSummaryClicked,
        onDismissDraftSummaryClicked = viewModel::onDismissDraftSummaryClicked,
        onRequestDiscardDraftClicked = viewModel::onRequestDiscardDraftClicked,
        onDismissDiscardDraftClicked = viewModel::onDismissDiscardDraftClicked,
        onConfirmDiscardDraftClicked = viewModel::onConfirmDiscardDraftClicked,
        onApplySuggestedTechniqueClicked = viewModel::onApplySuggestedTechniqueClicked,
        onApplyLastUsedTechniqueClicked = viewModel::onApplyLastUsedTechniqueClicked,
        onApplyFavoriteTechniqueClicked = viewModel::onApplyFavoriteTechniqueClicked,
        onApplyFrequentPatternClicked = viewModel::onApplyFrequentPatternClicked,
        onQuick5MinSessionClicked = viewModel::onQuick5MinSessionClicked,
        onToggleCategoryExpanded = viewModel::onToggleCategoryExpanded,
        onCompleteExperienceClicked = viewModel::onCompleteExperienceClicked,
        onViewAllOptionsFromQuickClicked = viewModel::onViewAllOptionsFromQuickClicked,
        onDismissAllObservationsSheet = viewModel::onDismissAllObservationsSheet,
        onAllObservationsCategoryFilterChanged = viewModel::onAllObservationsCategoryFilterChanged,
        onInlineCustomCategoryChanged = viewModel::onInlineCustomCategoryChanged,
        onCreateInlineCustomObservationClicked = viewModel::onCreateInlineCustomObservationClicked,
        onRequestRepeatLastObservationsClicked = viewModel::onRequestRepeatLastObservationsClicked,
        onDismissRepeatLastObservationsPreview = viewModel::onDismissRepeatLastObservationsPreview,
        onConfirmRepeatLastObservationsClicked = viewModel::onConfirmRepeatLastObservationsClicked,
        onOpenCustomizeRegistrationClicked = viewModel::onOpenCustomizeRegistrationClicked,
        onDismissCustomizeRegistrationClicked = viewModel::onDismissCustomizeRegistrationClicked,
        onSuggestionsEnabledChanged = viewModel::onSuggestionsEnabledChanged,
        onFavoriteTechniqueSelected = viewModel::onFavoriteTechniqueSelected,
        onFavoriteDurationSelected = viewModel::onFavoriteDurationSelected,
        onToggleFavoriteObservationClicked = viewModel::onToggleFavoriteObservationClicked,
        onDismissWelcomeClicked = viewModel::onDismissWelcomeClicked,
        onDismissPostSaveAssessmentClicked = viewModel::onDismissPostSaveAssessmentPrompt,
        onPostSaveStressChanged = viewModel::onPostSaveStressChanged,
        onPostSaveEnergyChanged = viewModel::onPostSaveEnergyChanged,
        onPostSaveFocusChanged = viewModel::onPostSaveFocusChanged,
        onSavePostSaveAssessmentClicked = viewModel::onSavePostSaveAssessmentClicked,
        onResetPersonalizationClicked = viewModel::onResetPersonalizationClicked,
        onMessageConsumed = viewModel::onMessageConsumed,
        onCatalogMessageConsumed = techniqueCatalogViewModel::onMessageConsumed,
        navigationMessage = navigationMessage,
        showContinuityNotice = showContinuityNotice,
        onConfigureContinuity = onConfigureContinuity,
        onNavigationMessageConsumed = onNavigationMessageConsumed,
        onRecentSessionClicked = onRecentSessionClicked,
        onHistoryClicked = onHistoryClicked,
        onInsightsClicked = onInsightsClicked,
        onPracticeGuideClicked = onPracticeGuideClicked,
        onTrashClicked = onTrashClicked,
        onBackupClicked = onBackupClicked,
        onManageTechniquesClicked = techniqueCatalogViewModel::onOpenManagement,
        onCloseTechniqueManagement = techniqueCatalogViewModel::onCloseManagement,
        onRetryTechniqueSeed = techniqueCatalogViewModel::retrySeedDefaults,
        onAddTechniqueClicked = techniqueCatalogViewModel::onOpenAddEditor,
        onRenameTechniqueClicked = techniqueCatalogViewModel::onOpenRenameEditor,
        onSetTechniqueActive = techniqueCatalogViewModel::onSetActive,
        onCloseTechniqueEditor = techniqueCatalogViewModel::onCloseEditor,
        onTechniqueEditorNameChanged = techniqueCatalogViewModel::onEditorNameChanged,
        onSaveTechniqueEditor = techniqueCatalogViewModel::onSaveEditor,
        presentationMode = presentationMode,
        syncStatus = syncStatus,
        habitState = habitState,
        onDismissHabitCelebration = onDismissHabitCelebration,
        onOpenGoalSettings = onOpenGoalSettings,
        onOpenRegisterSession = onOpenRegisterSession,
        onOpenSyncSettings = onOpenSyncSettings,
        onNavigateBack = {
            viewModel.flushDraftNow()
            onNavigateBack()
        },
        onSessionSaved = onSessionSaved,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSessionScreen(
    state: ManualSessionUiState,
    techniqueCatalogState: TechniqueCatalogUiState,
    onDateChanged: (LocalDate) -> Unit,
    onTimeModeChanged: (ManualSessionTimeMode) -> Unit = {},
    onStartTimeChanged: (String) -> Unit = {},
    onStartTimePicked: (Int, Int) -> Unit = { hour, minute ->
        onStartTimeChanged(String.format(Locale.ROOT, "%02d:%02d", hour, minute))
    },
    onDurationChanged: (String) -> Unit,
    onDurationPresetSelected: (Int) -> Unit = {},
    onTechniqueChanged: (String?) -> Unit,
    onNoteChanged: (String) -> Unit,
    onClearNoteClicked: () -> Unit = {},
    onGratitudeChanged: (String) -> Unit = {},
    onClearGratitudeClicked: () -> Unit = {},
    onReflectionExpandedChanged: (Boolean) -> Unit = {},
    onBeforeSectionExpandedChanged: (Boolean) -> Unit = {},
    onDuringSectionExpandedChanged: (Boolean) -> Unit = {},
    onAfterSectionExpandedChanged: (Boolean) -> Unit = {},
    onFormEntryModeChanged: (FormEntryMode) -> Unit = {},
    onUseLastSessionConfigClicked: () -> Unit = {},
    onObservationFilterQueryChanged: (String) -> Unit = {},
    onObservationToggled: (ObservationOptionUiModel) -> Unit = {},
    onObservationRawTextChanged: (String, String) -> Unit = { _, _ -> },
    onClearObservationRawTextClicked: (String) -> Unit = {},
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit = {},
    onCustomObservationNameChanged: (String) -> Unit = {},
    onCreateCustomObservationClicked: () -> Unit = {},
    onSaveClicked: () -> Unit,
    onJumpToNextErrorClicked: () -> Unit = {},
    onContinueDraftClicked: () -> Unit = {},
    onViewDraftSummaryClicked: () -> Unit = {},
    onDismissDraftSummaryClicked: () -> Unit = {},
    onRequestDiscardDraftClicked: () -> Unit = {},
    onDismissDiscardDraftClicked: () -> Unit = {},
    onConfirmDiscardDraftClicked: () -> Unit = {},
    onApplySuggestedTechniqueClicked: () -> Unit = {},
    onApplyLastUsedTechniqueClicked: () -> Unit = {},
    onApplyFavoriteTechniqueClicked: () -> Unit = {},
    onApplyFrequentPatternClicked: () -> Unit = {},
    onQuick5MinSessionClicked: () -> Unit = {},
    onToggleCategoryExpanded: (ObservationConceptualCategory) -> Unit = {},
    onCompleteExperienceClicked: () -> Unit = {},
    onViewAllOptionsFromQuickClicked: () -> Unit = {},
    onDismissAllObservationsSheet: () -> Unit = {},
    onAllObservationsCategoryFilterChanged: (ObservationConceptualCategory?) -> Unit = {},
    onInlineCustomCategoryChanged: (ObservationConceptualCategory) -> Unit = {},
    onCreateInlineCustomObservationClicked: () -> Unit = {},
    onRequestRepeatLastObservationsClicked: () -> Unit = {},
    onDismissRepeatLastObservationsPreview: () -> Unit = {},
    onConfirmRepeatLastObservationsClicked: () -> Unit = {},
    onOpenCustomizeRegistrationClicked: () -> Unit = {},
    onDismissCustomizeRegistrationClicked: () -> Unit = {},
    onSuggestionsEnabledChanged: (Boolean) -> Unit = {},
    onFavoriteTechniqueSelected: (String?) -> Unit = {},
    onFavoriteDurationSelected: (Int?) -> Unit = {},
    onToggleFavoriteObservationClicked: (String) -> Unit = {},
    onDismissWelcomeClicked: () -> Unit = {},
    onDismissPostSaveAssessmentClicked: () -> Unit = {},
    onPostSaveStressChanged: (Int?) -> Unit = {},
    onPostSaveEnergyChanged: (Int?) -> Unit = {},
    onPostSaveFocusChanged: (Int?) -> Unit = {},
    onSavePostSaveAssessmentClicked: () -> Unit = {},
    onResetPersonalizationClicked: () -> Unit = {},
    onMessageConsumed: () -> Unit,
    onCatalogMessageConsumed: () -> Unit,
    navigationMessage: String? = null,
    showContinuityNotice: Boolean = false,
    onConfigureContinuity: () -> Unit = {},
    onNavigationMessageConsumed: () -> Unit = {},
    onRecentSessionClicked: (MeditationSessionId) -> Unit = {},
    onHistoryClicked: () -> Unit = {},
    onInsightsClicked: () -> Unit = {},
    onPracticeGuideClicked: (Int) -> Unit = {},
    onTrashClicked: () -> Unit = {},
    onBackupClicked: () -> Unit = {},
    onManageTechniquesClicked: () -> Unit,
    onCloseTechniqueManagement: () -> Unit,
    onRetryTechniqueSeed: () -> Unit,
    onAddTechniqueClicked: () -> Unit,
    onRenameTechniqueClicked: (CatalogItemId) -> Unit,
    onSetTechniqueActive: (CatalogItemId, Boolean) -> Unit,
    onCloseTechniqueEditor: () -> Unit,
    onTechniqueEditorNameChanged: (String) -> Unit,
    onSaveTechniqueEditor: () -> Unit,
    presentationMode: ManualSessionPresentationMode = ManualSessionPresentationMode.FULL,
    syncStatus: SyncStatusSnapshot? = null,
    habitState: HabitUiState = HabitUiState(isLoading = false),
    onDismissHabitCelebration: () -> Unit = {},
    onOpenGoalSettings: () -> Unit = {},
    onOpenRegisterSession: () -> Unit = {},
    onOpenSyncSettings: () -> Unit = {},
    onNavigateBack: () -> Unit = {},
    onSessionSaved: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDarkTheme = isSystemInDarkTheme()
    var activeHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }
    var showShareAppDialog by remember { mutableStateOf(false) }
    var isPreparingShare by remember { mutableStateOf(false) }

    LaunchedEffect(state.userMessage, presentationMode) {
        val message = state.userMessage
        if (message != null) {
            if (presentationMode == ManualSessionPresentationMode.REGISTER_ONLY && message == "Sesión guardada") {
                onMessageConsumed()
                onSessionSaved()
            } else {
                snackbarHostState.showSnackbar(message)
                onMessageConsumed()
            }
        }
    }
    LaunchedEffect(techniqueCatalogState.userMessage) {
        val message = techniqueCatalogState.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onCatalogMessageConsumed()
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
        modifier = modifier
            .fillMaxSize()
            .let { base ->
                if (presentationMode == ManualSessionPresentationMode.REGISTER_ONLY) {
                    base.testTag("register-session-screen")
                } else {
                    base
                }
            },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            when (presentationMode) {
                ManualSessionPresentationMode.FULL -> AnclaHomeHeader(
                    onInsightsClicked = onInsightsClicked,
                    onGuideClicked = { onPracticeGuideClicked(0) },
                    onSettingsClicked = onOpenCustomizeRegistrationClicked,
                )
                ManualSessionPresentationMode.HOME_ONLY -> AnclaSereneHomeHeader(
                    syncStatus = syncStatus,
                    onSyncStatusClicked = onOpenSyncSettings,
                    onGuideClicked = { onPracticeGuideClicked(0) },
                )
                ManualSessionPresentationMode.REGISTER_ONLY -> TopAppBar(
                    title = {
                        Text(
                            text = "Registrar sesión",
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver",
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { onPracticeGuideClicked(0) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("open-practice-guide-button"),
                        ) {
                            Text("Guía")
                        }
                        IconButton(
                            onClick = onOpenCustomizeRegistrationClicked,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("customize-registration-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Personalizar registro",
                            )
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                ManualSessionForm(
                    state = state,
                    listState = listState,
                    isDarkTheme = isDarkTheme,
                    onDateChanged = onDateChanged,
                    onTimeModeChanged = onTimeModeChanged,
                    onStartTimeChanged = onStartTimeChanged,
                    onStartTimePicked = onStartTimePicked,
                    onDurationChanged = onDurationChanged,
                    onDurationPresetSelected = onDurationPresetSelected,
                    onTechniqueChanged = onTechniqueChanged,
                    onNoteChanged = onNoteChanged,
                    onClearNoteClicked = onClearNoteClicked,
                    onGratitudeChanged = onGratitudeChanged,
                    onClearGratitudeClicked = onClearGratitudeClicked,
                    onReflectionExpandedChanged = onReflectionExpandedChanged,
                    onBeforeSectionExpandedChanged = onBeforeSectionExpandedChanged,
                    onDuringSectionExpandedChanged = onDuringSectionExpandedChanged,
                    onAfterSectionExpandedChanged = onAfterSectionExpandedChanged,
                    onFormEntryModeChanged = onFormEntryModeChanged,
                    onUseLastSessionConfigClicked = onUseLastSessionConfigClicked,
                    onObservationFilterQueryChanged = onObservationFilterQueryChanged,
                    onInlineCustomCategoryChanged = onInlineCustomCategoryChanged,
                    onCreateInlineCustomObservationClicked = onCreateInlineCustomObservationClicked,
                    onObservationToggled = onObservationToggled,
                    onObservationRawTextChanged = onObservationRawTextChanged,
                    onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                    onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                    onCustomObservationNameChanged = onCustomObservationNameChanged,
                    onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                    onSaveClicked = onSaveClicked,
                    onJumpToNextErrorClicked = onJumpToNextErrorClicked,
                    onContinueDraftClicked = onContinueDraftClicked,
                    onViewDraftSummaryClicked = onViewDraftSummaryClicked,
                    onRequestDiscardDraftClicked = onRequestDiscardDraftClicked,
                    onApplySuggestedTechniqueClicked = onApplySuggestedTechniqueClicked,
                    onApplyLastUsedTechniqueClicked = onApplyLastUsedTechniqueClicked,
                    onApplyFavoriteTechniqueClicked = onApplyFavoriteTechniqueClicked,
                    onApplyFrequentPatternClicked = onApplyFrequentPatternClicked,
                    onQuick5MinSessionClicked = onQuick5MinSessionClicked,
                    onToggleCategoryExpanded = onToggleCategoryExpanded,
                    onCompleteExperienceClicked = onCompleteExperienceClicked,
                    onViewAllOptionsFromQuickClicked = onViewAllOptionsFromQuickClicked,
                    onRequestRepeatLastObservationsClicked = onRequestRepeatLastObservationsClicked,
                    onOpenCustomizeRegistrationClicked = onOpenCustomizeRegistrationClicked,
                    onDismissWelcomeClicked = onDismissWelcomeClicked,
                    onDismissPostSaveAssessmentClicked = onDismissPostSaveAssessmentClicked,
                    onPostSaveStressChanged = onPostSaveStressChanged,
                    onPostSaveEnergyChanged = onPostSaveEnergyChanged,
                    onPostSaveFocusChanged = onPostSaveFocusChanged,
                    onSavePostSaveAssessmentClicked = onSavePostSaveAssessmentClicked,
                    onOpenSessionDetailClicked = onRecentSessionClicked,
                    onOpenHelp = { activeHelpTopic = it },
                    onManageTechniquesClicked = onManageTechniquesClicked,
                    showHomeCards = presentationMode != ManualSessionPresentationMode.REGISTER_ONLY,
                    showRegistrationForm = presentationMode != ManualSessionPresentationMode.HOME_ONLY,
                    showHomePrimaryRegisterCta = presentationMode == ManualSessionPresentationMode.HOME_ONLY,
                    habitState = habitState,
                    onDismissHabitCelebration = onDismissHabitCelebration,
                    onOpenInsights = onInsightsClicked,
                    onOpenGoalSettings = onOpenGoalSettings,
                    onOpenRegisterSession = onOpenRegisterSession,
                )
            }
            if (presentationMode != ManualSessionPresentationMode.REGISTER_ONLY) {
                if (showContinuityNotice) {
                    item {
                        ContinuityNotice(onConfigureContinuity)
                    }
                }
                item {
                    RecentSessionsHeader(
                        isLoading = state.isLoading,
                        loadError = state.loadError,
                        onHistoryClicked = onHistoryClicked,
                        onTrashClicked = onTrashClicked,
                        onBackupClicked = onBackupClicked,
                        compactHomeMode = presentationMode == ManualSessionPresentationMode.HOME_ONLY,
                    )
                }
                if (!state.isLoading && state.loadError == null && state.recentSessions.isEmpty()) {
                    item {
                        EmptyRecentSessions()
                    }
                }
                items(
                    items = state.recentSessions,
                    key = { it.id.value },
                ) { session ->
                    RecentSessionRow(
                        session = session,
                        onClick = { onRecentSessionClicked(session.id) },
                    )
                }
            }
            item {
                Spacer(Modifier.height(72.dp))
            }
        }
    }

    if (techniqueCatalogState.isManagementOpen) {
        TechniqueManagementDialog(
            state = techniqueCatalogState,
            onDismiss = onCloseTechniqueManagement,
            onRetrySeed = onRetryTechniqueSeed,
            onAddTechniqueClicked = onAddTechniqueClicked,
            onRenameTechniqueClicked = onRenameTechniqueClicked,
            onSetTechniqueActive = onSetTechniqueActive,
        )
    }
    if (techniqueCatalogState.editorMode != null) {
        TechniqueEditorDialog(
            state = techniqueCatalogState,
            onDismiss = onCloseTechniqueEditor,
            onNameChanged = onTechniqueEditorNameChanged,
            onSave = onSaveTechniqueEditor,
        )
    }
    val draftSummary = state.pendingDraftRecovery
    if (state.showDraftSummaryDialog && draftSummary != null) {
        DraftSummaryDialog(
            summary = draftSummary,
            onContinue = onContinueDraftClicked,
            onDismiss = onDismissDraftSummaryClicked,
        )
    }
    if (state.showDiscardDraftConfirmation) {
        DiscardDraftConfirmationDialog(
            onConfirm = onConfirmDiscardDraftClicked,
            onDismiss = onDismissDiscardDraftClicked,
        )
    }
    val repeatPreview = state.lastSessionObservationPreview
    if (state.showRepeatLastObservationsPreview && repeatPreview != null) {
        RepeatObservationsPreviewDialog(
            preview = repeatPreview,
            onConfirm = onConfirmRepeatLastObservationsClicked,
            onDismiss = onDismissRepeatLastObservationsPreview,
        )
    }
    if (state.showAllObservationsSheet) {
        AllObservationOptionsSheet(
            state = state,
            isDarkTheme = isDarkTheme,
            onFilterQueryChanged = onObservationFilterQueryChanged,
            onCategoryFilterChanged = onAllObservationsCategoryFilterChanged,
            onInlineCustomCategoryChanged = onInlineCustomCategoryChanged,
            onCreateInlineCustomObservationClicked = onCreateInlineCustomObservationClicked,
            onObservationToggled = onObservationToggled,
            onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
            onCustomObservationNameChanged = onCustomObservationNameChanged,
            onCreateCustomObservationClicked = onCreateCustomObservationClicked,
            onOpenHelp = { activeHelpTopic = it },
            onDismiss = onDismissAllObservationsSheet,
        )
    }
    if (state.showCustomizeRegistrationDialog) {
        CustomizeRegistrationDialog(
            state = state,
            isDarkTheme = isDarkTheme,
            onSuggestionsEnabledChanged = onSuggestionsEnabledChanged,
            onFavoriteTechniqueSelected = onFavoriteTechniqueSelected,
            onFavoriteDurationSelected = onFavoriteDurationSelected,
            onToggleFavoriteObservationClicked = onToggleFavoriteObservationClicked,
            onResetPersonalizationClicked = onResetPersonalizationClicked,
            onOpenPracticeGuide = { tab ->
                onDismissCustomizeRegistrationClicked()
                onPracticeGuideClicked(tab)
            },
            onBackupClicked = {
                onDismissCustomizeRegistrationClicked()
                onBackupClicked()
            },
            onShareAppClicked = {
                onDismissCustomizeRegistrationClicked()
                showShareAppDialog = true
            },
            onDismiss = onDismissCustomizeRegistrationClicked,
        )
    }
    if (showShareAppDialog) {
        ShareAppDialog(
            isPreparing = isPreparingShare,
            onShare = { preferWhatsApp ->
                if (isPreparingShare) return@ShareAppDialog
                isPreparingShare = true
                coroutineScope.launch {
                    val prepared = ApkShareHelper.prepareShareableApk(context)
                    isPreparingShare = false
                    when (prepared) {
                        is ApkSharePreparationResult.Ready -> {
                            showShareAppDialog = false
                            val (intent, viaWhatsApp) = ApkShareHelper.buildShareChooserOrWhatsAppIntent(
                                context = context,
                                uri = prepared.uri,
                                preferWhatsApp = preferWhatsApp,
                            )
                            runCatching {
                                context.startActivity(intent)
                            }.onFailure {
                                snackbarHostState.showSnackbar("No se encontró una aplicación disponible para enviar el instalador.")
                            }
                            if (preferWhatsApp && !viaWhatsApp) {
                                snackbarHostState.showSnackbar("WhatsApp no respondió directo; elige dónde compartir el instalador.")
                            }
                        }
                        is ApkSharePreparationResult.Failure -> {
                            showShareAppDialog = false
                            snackbarHostState.showSnackbar(prepared.userMessage)
                        }
                    }
                }
            },
            onDismiss = {
                if (!isPreparingShare) showShareAppDialog = false
            },
        )
    }
    activeHelpTopic?.let { topic ->
        ContextualHelpSheet(
            topic = topic,
            onDismiss = { activeHelpTopic = null },
            onOpenPracticeGuide = onPracticeGuideClicked,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnclaSereneHomeHeader(
    syncStatus: SyncStatusSnapshot?,
    onSyncStatusClicked: () -> Unit,
    onGuideClicked: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_spa),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Column {
                        Text(
                            text = "Ancla",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Bitácora de práctica",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (syncStatus != null) {
                        SyncStatusPill(
                            status = syncStatus,
                            onClick = onSyncStatusClicked,
                        )
                    }
                    TextButton(
                        onClick = onGuideClicked,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open-practice-guide-button"),
                    ) {
                        Text("Guía")
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnclaHomeHeader(
    onInsightsClicked: () -> Unit,
    onGuideClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Ancla",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    TextButton(
                        onClick = onSettingsClicked,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open-settings-button"),
                    ) {
                        Text("Ajustes")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onInsightsClicked,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open-insights-button"),
                    ) {
                        Text("Análisis")
                    }
                    OutlinedButton(
                        onClick = onGuideClicked,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open-practice-guide-button"),
                    ) {
                        Text("Guía de práctica")
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ManualSessionForm(
    state: ManualSessionUiState,
    listState: LazyListState,
    isDarkTheme: Boolean,
    onDateChanged: (LocalDate) -> Unit,
    onTimeModeChanged: (ManualSessionTimeMode) -> Unit,
    onStartTimeChanged: (String) -> Unit,
    onStartTimePicked: (Int, Int) -> Unit,
    onDurationChanged: (String) -> Unit,
    onDurationPresetSelected: (Int) -> Unit,
    onTechniqueChanged: (String?) -> Unit,
    onNoteChanged: (String) -> Unit,
    onClearNoteClicked: () -> Unit,
    onGratitudeChanged: (String) -> Unit,
    onClearGratitudeClicked: () -> Unit,
    onReflectionExpandedChanged: (Boolean) -> Unit,
    onBeforeSectionExpandedChanged: (Boolean) -> Unit,
    onDuringSectionExpandedChanged: (Boolean) -> Unit,
    onAfterSectionExpandedChanged: (Boolean) -> Unit,
    onFormEntryModeChanged: (FormEntryMode) -> Unit,
    onUseLastSessionConfigClicked: () -> Unit,
    onObservationFilterQueryChanged: (String) -> Unit,
    onInlineCustomCategoryChanged: (ObservationConceptualCategory) -> Unit,
    onCreateInlineCustomObservationClicked: () -> Unit,
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onObservationRawTextChanged: (String, String) -> Unit,
    onClearObservationRawTextClicked: (String) -> Unit,
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit,
    onCustomObservationNameChanged: (String) -> Unit,
    onCreateCustomObservationClicked: () -> Unit,
    onSaveClicked: () -> Unit,
    onJumpToNextErrorClicked: () -> Unit,
    onContinueDraftClicked: () -> Unit,
    onViewDraftSummaryClicked: () -> Unit,
    onRequestDiscardDraftClicked: () -> Unit,
    onApplySuggestedTechniqueClicked: () -> Unit,
    onApplyLastUsedTechniqueClicked: () -> Unit,
    onApplyFavoriteTechniqueClicked: () -> Unit,
    onApplyFrequentPatternClicked: () -> Unit = {},
    onQuick5MinSessionClicked: () -> Unit = {},
    onToggleCategoryExpanded: (ObservationConceptualCategory) -> Unit,
    onCompleteExperienceClicked: () -> Unit,
    onViewAllOptionsFromQuickClicked: () -> Unit,
    onRequestRepeatLastObservationsClicked: () -> Unit,
    onOpenCustomizeRegistrationClicked: () -> Unit,
    onDismissWelcomeClicked: () -> Unit,
    onDismissPostSaveAssessmentClicked: () -> Unit,
    onPostSaveStressChanged: (Int?) -> Unit,
    onPostSaveEnergyChanged: (Int?) -> Unit,
    onPostSaveFocusChanged: (Int?) -> Unit,
    onSavePostSaveAssessmentClicked: () -> Unit,
    onOpenSessionDetailClicked: (MeditationSessionId) -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
    onManageTechniquesClicked: () -> Unit,
    showHomeCards: Boolean = true,
    showRegistrationForm: Boolean = true,
    showHomePrimaryRegisterCta: Boolean = false,
    habitState: HabitUiState = HabitUiState(isLoading = false),
    onDismissHabitCelebration: () -> Unit = {},
    onOpenInsights: () -> Unit = {},
    onOpenGoalSettings: () -> Unit = {},
    onOpenRegisterSession: () -> Unit = {},
) {
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val optionsByCategory = remember(state.observationOptions) {
        state.observationOptions.groupBy { it.conceptualCategory }
    }
    val formBringIntoView = remember { BringIntoViewRequester() }
    val dateBringIntoView = remember { BringIntoViewRequester() }
    val dateFocusRequester = remember { FocusRequester() }
    val timeBringIntoView = remember { BringIntoViewRequester() }
    val timeFocusRequester = remember { FocusRequester() }
    val durationBringIntoView = remember { BringIntoViewRequester() }
    val durationFocusRequester = remember { FocusRequester() }
    val techniqueBringIntoView = remember { BringIntoViewRequester() }
    val techniqueFocusRequester = remember { FocusRequester() }
    val gratitudeBringIntoView = remember { BringIntoViewRequester() }
    val gratitudeFocusRequester = remember { FocusRequester() }
    val noteBringIntoView = remember { BringIntoViewRequester() }
    val noteFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.focusRequestToken) {
        if (state.focusRequestToken > 0L && state.firstErrorFieldId != null) {
            withFrameNanos { }
            withFrameNanos { }
            when (state.firstErrorFieldId) {
                FormFieldId.DATE -> {
                    if (prefersReducedMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                    dateBringIntoView.bringIntoView()
                    runCatching { dateFocusRequester.requestFocus() }
                }
                FormFieldId.START_TIME -> {
                    if (prefersReducedMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                    timeBringIntoView.bringIntoView()
                    runCatching { timeFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
                FormFieldId.DURATION -> {
                    if (prefersReducedMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                    durationBringIntoView.bringIntoView()
                    runCatching { durationFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
                FormFieldId.TECHNIQUE -> {
                    techniqueBringIntoView.bringIntoView()
                    runCatching { techniqueFocusRequester.requestFocus() }
                }
                FormFieldId.GRATITUDE -> {
                    gratitudeBringIntoView.bringIntoView()
                    runCatching { gratitudeFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
                FormFieldId.NOTE -> {
                    noteBringIntoView.bringIntoView()
                    runCatching { noteFocusRequester.requestFocus() }
                    keyboardController?.show()
                }
                FormFieldId.REFLECTION -> {
                    noteBringIntoView.bringIntoView()
                }
            }
        }
    }

    val firstError = state.fieldErrors.minByOrNull { it.priority }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showHomeCards) {
            SessionCelebrationCard(
                celebration = habitState.celebration,
                onDismiss = onDismissHabitCelebration,
            )

            val showWelcome = !state.adaptivePreferences.dismissedWelcome &&
                state.practicePulse.totalActiveSessions == 0 &&
                !state.isLoading
            AnimatedVisibility(
                visible = showWelcome,
                enter = if (prefersReducedMotion) EnterTransition.None else fadeIn() + expandVertically(),
                exit = if (prefersReducedMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
            ) {
                WelcomeOnboardingCard(
                    onStartNow = {
                        onDismissWelcomeClicked()
                        if (showHomePrimaryRegisterCta) {
                            onOpenRegisterSession()
                        } else {
                            runCatching { durationFocusRequester.requestFocus() }
                        }
                    },
                    onSkip = onDismissWelcomeClicked,
                )
            }

            if (state.practicePulse.totalActiveSessions > 0) {
                HomePracticePulseCard(
                    pulse = state.practicePulse,
                    hasPendingDraft = state.pendingDraftRecovery != null,
                    onContinueDraft = {
                        onContinueDraftClicked()
                        if (showHomePrimaryRegisterCta) onOpenRegisterSession()
                    },
                    onQuick5MinSession = {
                        onQuick5MinSessionClicked()
                        if (showHomePrimaryRegisterCta) {
                            onOpenRegisterSession()
                        } else {
                            coroutineScope.launch { formBringIntoView.bringIntoView() }
                        }
                    },
                )

                habitState.snapshot?.let { snapshot ->
                    HabitJourneyPulseSection(
                        snapshot = snapshot,
                        onOpenInsights = onOpenInsights,
                        onOpenGoalSettings = onOpenGoalSettings,
                    )
                }
            }

            if (showHomePrimaryRegisterCta) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenRegisterSession,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("open-register-session-button"),
                        ) {
                            Text("+ Registrar sesión")
                        }
                        if (state.practicePulse.totalActiveSessions == 0) {
                            FilledTonalButton(
                                onClick = {
                                    onQuick5MinSessionClicked()
                                    onOpenRegisterSession()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("home-quick-5min-button"),
                            ) {
                                Text("Registro rápido 5 min")
                            }
                        }
                    }
                }
            }

            state.frequentPatternSuggestion?.let { pattern ->
                FrequentPatternBanner(
                    pattern = pattern,
                    onApply = {
                        onApplyFrequentPatternClicked()
                        if (showHomePrimaryRegisterCta) onOpenRegisterSession()
                    },
                )
            }

            state.postSaveAssessmentPrompt?.let { prompt ->
                PostSaveAssessmentCard(
                    prompt = prompt,
                    isDarkTheme = isDarkTheme,
                    onStressChanged = onPostSaveStressChanged,
                    onEnergyChanged = onPostSaveEnergyChanged,
                    onFocusChanged = onPostSaveFocusChanged,
                    onSaveClicked = onSavePostSaveAssessmentClicked,
                    onOpenDetailClicked = {
                        onDismissPostSaveAssessmentClicked()
                        onOpenSessionDetailClicked(prompt.sessionId)
                    },
                    onDismissClicked = onDismissPostSaveAssessmentClicked,
                    onOpenHelp = onOpenHelp,
                )
            }

            if (state.pendingDraftRecovery != null) {
                DraftRecoveryBanner(
                    summary = state.pendingDraftRecovery,
                    onContinue = {
                        onContinueDraftClicked()
                        if (showHomePrimaryRegisterCta) onOpenRegisterSession()
                    },
                    onViewSummary = onViewDraftSummaryClicked,
                    onDiscard = onRequestDiscardDraftClicked,
                )
            }

            if (habitState.preferences.showGratitudeCapsuleOnHome) {
                habitState.snapshot?.gratitudeCapsule?.let { capsule ->
                    GratitudeCapsuleCard(
                        capsule = capsule,
                        onOpenSession = onOpenSessionDetailClicked,
                    )
                }
            }

            habitState.snapshot?.whatWorksBest?.firstOrNull()?.let { topInsight ->
                PersonalDiscoveryHighlightBanner(
                    insight = topInsight,
                    onOpenInsights = onOpenInsights,
                )
            }
        }

        if (showRegistrationForm) {
            Column(
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(formBringIntoView),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
            Text(
                text = "Registrar sesión",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = state.formEntryMode == FormEntryMode.QUICK,
                    onClick = { onFormEntryModeChanged(FormEntryMode.QUICK) },
                    label = { Text("Rápido") },
                    modifier = Modifier.semantics {
                        selected = (state.formEntryMode == FormEntryMode.QUICK)
                        contentDescription = "Modo rápido de registro"
                    },
                )
                FilterChip(
                    selected = state.formEntryMode == FormEntryMode.DETAILED,
                    onClick = { onFormEntryModeChanged(FormEntryMode.DETAILED) },
                    label = { Text("Detallado") },
                    modifier = Modifier.semantics {
                        selected = (state.formEntryMode == FormEntryMode.DETAILED)
                        contentDescription = "Modo detallado con reflexión"
                    },
                )
                ContextualHelpButton(
                    topic = ContextualHelpTopic.QUICK_VS_DETAILED,
                    onClick = onOpenHelp,
                    testTag = "help-button-entry-mode",
                )
            }
        }

        state.externalPrefillSource?.let { source ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("external-prefill-banner"),
            ) {
                Text(
                    text = "Sesión prellenada desde $source; revisa y confirma antes de guardar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onOpenCustomizeRegistrationClicked,
                modifier = Modifier.testTag("customize-registration-button"),
            ) {
                Text("Personalizar registro")
            }
        }

        if (state.validationSummaryMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("validation-summary-banner")
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = state.validationSummaryMessage
                    },
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "⚠",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = state.validationSummaryMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            val action = firstError?.recoveryAction
                            if (!action.isNullOrBlank()) {
                                Text(
                                    text = action,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                    if (state.fieldErrors.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = onJumpToNextErrorClicked,
                                modifier = Modifier.testTag("next-error-button"),
                            ) {
                                Text(
                                    text = "Ir al siguiente",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.recentSessions.isNotEmpty()) {
            TextButton(
                onClick = onUseLastSessionConfigClicked,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Usar configuración base de la última sesión" },
            ) {
                Text("↺ Usar configuración de última sesión")
            }
        }

        if (state.formEntryMode == FormEntryMode.DETAILED) {
            CollapsibleSectionHeader(
                title = "A. Antes de la sesión",
                expanded = state.isBeforeSectionExpanded,
                onToggle = { onBeforeSectionExpandedChanged(!state.isBeforeSectionExpanded) },
                testTag = "before-section-header",
            )
            if (state.isBeforeSectionExpanded) {
                Text(
                    text = "Registra cómo estabas justo antes de comenzar. Esto permite comparar si la sesión produjo algún cambio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BeforeSessionCoreFields(
                    state = state,
                    dateBringIntoView = dateBringIntoView,
                    dateFocusRequester = dateFocusRequester,
                    timeBringIntoView = timeBringIntoView,
                    timeFocusRequester = timeFocusRequester,
                    durationBringIntoView = durationBringIntoView,
                    durationFocusRequester = durationFocusRequester,
                    techniqueBringIntoView = techniqueBringIntoView,
                    techniqueFocusRequester = techniqueFocusRequester,
                    onDateChanged = onDateChanged,
                    onTimeModeChanged = onTimeModeChanged,
                    onStartTimeChanged = onStartTimeChanged,
                    onStartTimePicked = onStartTimePicked,
                    onDurationChanged = onDurationChanged,
                    onDurationPresetSelected = onDurationPresetSelected,
                    onTechniqueChanged = onTechniqueChanged,
                    onApplySuggestedTechniqueClicked = onApplySuggestedTechniqueClicked,
                    onApplyLastUsedTechniqueClicked = onApplyLastUsedTechniqueClicked,
                    onApplyFavoriteTechniqueClicked = onApplyFavoriteTechniqueClicked,
                    onOpenHelp = onOpenHelp,
                    onManageTechniquesClicked = onManageTechniquesClicked,
                )
                val physicalRawOptions = optionsByCategory[ObservationConceptualCategory.PHYSICAL_STATE].orEmpty()
                val physicalOptions = remember(physicalRawOptions, state.observationFilterQuery, state.selectedObservationIds) {
                    physicalRawOptions.filterByQuery(state.observationFilterQuery, state.selectedObservationIds)
                }
                if (physicalOptions.isNotEmpty() || state.customObservationCategory == ObservationConceptualCategory.PHYSICAL_STATE) {
                    ObservationCategoryGroup(
                        category = ObservationConceptualCategory.PHYSICAL_STATE,
                        title = "Estado físico previo (opcional)",
                        question = "¿Cómo se sentía tu cuerpo al iniciar?",
                        formula = null,
                        examplePlaceholder = "Ej: Cansancio leve en la espalda",
                        options = physicalOptions,
                        state = state,
                        isDarkTheme = isDarkTheme,
                        onToggleCategoryExpanded = onToggleCategoryExpanded,
                        onObservationToggled = onObservationToggled,
                        onObservationRawTextChanged = onObservationRawTextChanged,
                        onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                        onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                        onCustomObservationNameChanged = onCustomObservationNameChanged,
                        onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                        onOpenHelp = onOpenHelp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Las evaluaciones numéricas (0–10) de ánimo, estrés, energía y enfoque se registran al abrir el detalle de la sesión.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    ContextualHelpButton(
                        topic = ContextualHelpTopic.ASSESSMENTS,
                        onClick = onOpenHelp,
                        testTag = "help-button-assessments",
                    )
                }
            }

            CollapsibleSectionHeader(
                title = "B. Durante la sesión",
                expanded = state.isDuringSectionExpanded,
                onToggle = { onDuringSectionExpandedChanged(!state.isDuringSectionExpanded) },
                testTag = "during-section-header",
            )
            if (state.isDuringSectionExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Registra lo que ocurrió mientras meditabas. Completa solo lo que haya sido relevante.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    ContextualHelpButton(
                        topic = ContextualHelpTopic.REFLECTION,
                        onClick = onOpenHelp,
                        testTag = "help-button-reflection",
                    )
                }
                if (state.lastSessionObservationPreview != null) {
                    TextButton(
                        onClick = onRequestRepeatLastObservationsClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repeat-last-observations-button"),
                    ) {
                        Text("Repetir selecciones de la última sesión")
                    }
                }
                DuringObservationFields(
                    state = state,
                    optionsByCategory = optionsByCategory,
                    isDarkTheme = isDarkTheme,
                    onObservationFilterQueryChanged = onObservationFilterQueryChanged,
                    onInlineCustomCategoryChanged = onInlineCustomCategoryChanged,
                    onCreateInlineCustomObservationClicked = onCreateInlineCustomObservationClicked,
                    onToggleCategoryExpanded = onToggleCategoryExpanded,
                    onObservationToggled = onObservationToggled,
                    onObservationRawTextChanged = onObservationRawTextChanged,
                    onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                    onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                    onCustomObservationNameChanged = onCustomObservationNameChanged,
                    onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                    onOpenHelp = onOpenHelp,
                )
            }

            CollapsibleSectionHeader(
                title = "C. Después de la sesión",
                expanded = state.isAfterSectionExpanded,
                onToggle = { onAfterSectionExpandedChanged(!state.isAfterSectionExpanded) },
                testTag = "after-section-header",
            )
            if (state.isAfterSectionExpanded) {
                Text(
                    text = "Registra cómo terminaste para comparar el cambio respecto al inicio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val emotionRawOptions = optionsByCategory[ObservationConceptualCategory.EMOTION].orEmpty()
                val emotionOptions = remember(emotionRawOptions, state.observationFilterQuery, state.selectedObservationIds) {
                    emotionRawOptions.filterByQuery(state.observationFilterQuery, state.selectedObservationIds)
                }
                if (emotionOptions.isNotEmpty() || state.customObservationCategory == ObservationConceptualCategory.EMOTION) {
                    ObservationCategoryGroup(
                        category = ObservationConceptualCategory.EMOTION,
                        title = "Emociones al terminar (opcional)",
                        question = "¿Qué emociones notaste más presentes?",
                        formula = null,
                        examplePlaceholder = "Ej: Más calma y alivio hacia el final",
                        options = emotionOptions,
                        state = state,
                        isDarkTheme = isDarkTheme,
                        onToggleCategoryExpanded = onToggleCategoryExpanded,
                        onObservationToggled = onObservationToggled,
                        onObservationRawTextChanged = onObservationRawTextChanged,
                        onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                        onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                        onCustomObservationNameChanged = onCustomObservationNameChanged,
                        onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                        onOpenHelp = onOpenHelp,
                    )
                }
                GratitudeInputField(
                    value = state.gratitudeText,
                    onValueChange = onGratitudeChanged,
                    onClearClicked = onClearGratitudeClicked,
                    onOpenHelp = onOpenHelp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(gratitudeBringIntoView)
                        .focusRequester(gratitudeFocusRequester)
                        .testTag("gratitude-field"),
                )
                if (state.reflectionError != null) {
                    Text(state.reflectionError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                NoteInputField(
                    value = state.note,
                    noteError = state.noteError,
                    isDetailedMode = true,
                    onValueChange = onNoteChanged,
                    onClearClicked = onClearNoteClicked,
                    bringIntoViewRequester = noteBringIntoView,
                    focusRequester = noteFocusRequester,
                )
            }
        } else {
            BeforeSessionCoreFields(
                state = state,
                dateBringIntoView = dateBringIntoView,
                dateFocusRequester = dateFocusRequester,
                timeBringIntoView = timeBringIntoView,
                timeFocusRequester = timeFocusRequester,
                durationBringIntoView = durationBringIntoView,
                durationFocusRequester = durationFocusRequester,
                techniqueBringIntoView = techniqueBringIntoView,
                techniqueFocusRequester = techniqueFocusRequester,
                onDateChanged = onDateChanged,
                onTimeModeChanged = onTimeModeChanged,
                onStartTimeChanged = onStartTimeChanged,
                onStartTimePicked = onStartTimePicked,
                onDurationChanged = onDurationChanged,
                onDurationPresetSelected = onDurationPresetSelected,
                onTechniqueChanged = onTechniqueChanged,
                onApplySuggestedTechniqueClicked = onApplySuggestedTechniqueClicked,
                onApplyLastUsedTechniqueClicked = onApplyLastUsedTechniqueClicked,
                onApplyFavoriteTechniqueClicked = onApplyFavoriteTechniqueClicked,
                onOpenHelp = onOpenHelp,
                onManageTechniquesClicked = onManageTechniquesClicked,
            )
            if (state.adaptivePreferences.suggestionsEnabled && state.quickFrequentObservations.isNotEmpty()) {
                QuickFrequentObservationsBlock(
                    options = state.quickFrequentObservations,
                    selectedIds = state.selectedObservationIds,
                    hasLastSessionPreview = state.lastSessionObservationPreview != null,
                    isDarkTheme = isDarkTheme,
                    onObservationToggled = onObservationToggled,
                    onRepeatLastObservationsClicked = onRequestRepeatLastObservationsClicked,
                    onCompleteExperienceClicked = onCompleteExperienceClicked,
                    onViewAllOptionsClicked = onViewAllOptionsFromQuickClicked,
                )
            } else if (state.lastSessionObservationPreview != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = onRequestRepeatLastObservationsClicked,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("repeat-last-observations-button"),
                    ) {
                        Text("Repetir selecciones de última sesión")
                    }
                    TextButton(
                        onClick = onCompleteExperienceClicked,
                        modifier = Modifier.testTag("complete-experience-button"),
                    ) {
                        Text("Completar experiencia")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onReflectionExpandedChanged(!state.isReflectionExpanded) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (state.isReflectionExpanded) "Ocultar reflexión" else "Añadir reflexión ▾")
                }
                ContextualHelpButton(
                    topic = ContextualHelpTopic.REFLECTION,
                    onClick = onOpenHelp,
                    testTag = "help-button-reflection",
                )
            }
            if (state.isReflectionExpanded) {
                QuickReflectionFields(
                    state = state,
                    optionsByCategory = optionsByCategory,
                    isDarkTheme = isDarkTheme,
                    onObservationFilterQueryChanged = onObservationFilterQueryChanged,
                    onInlineCustomCategoryChanged = onInlineCustomCategoryChanged,
                    onCreateInlineCustomObservationClicked = onCreateInlineCustomObservationClicked,
                    onToggleCategoryExpanded = onToggleCategoryExpanded,
                    onGratitudeChanged = onGratitudeChanged,
                    onClearGratitudeClicked = onClearGratitudeClicked,
                    onObservationToggled = onObservationToggled,
                    onObservationRawTextChanged = onObservationRawTextChanged,
                    onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                    onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                    onCustomObservationNameChanged = onCustomObservationNameChanged,
                    onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                    onOpenHelp = onOpenHelp,
                )
            }
            NoteInputField(
                value = state.note,
                noteError = state.noteError,
                isDetailedMode = false,
                onValueChange = onNoteChanged,
                onClearClicked = onClearNoteClicked,
                bringIntoViewRequester = noteBringIntoView,
                focusRequester = noteFocusRequester,
            )
        }

        if (state.saveError != null) {
            Text(
                text = state.saveError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(
            onClick = onSaveClicked,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("save-session-button"),
        ) {
            Text(if (state.isSaving) "Guardando..." else "Guardar sesión")
        }

        if (state.hasMeaningfulUnsavedContent && state.pendingDraftRecovery == null && !state.isSaving) {
            TextButton(
                onClick = onRequestDiscardDraftClicked,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discard-unsaved-button"),
            ) {
                Text("Descartar borrador")
            }
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BeforeSessionCoreFields(
    state: ManualSessionUiState,
    dateBringIntoView: BringIntoViewRequester,
    dateFocusRequester: FocusRequester,
    timeBringIntoView: BringIntoViewRequester,
    timeFocusRequester: FocusRequester,
    durationBringIntoView: BringIntoViewRequester,
    durationFocusRequester: FocusRequester,
    techniqueBringIntoView: BringIntoViewRequester,
    techniqueFocusRequester: FocusRequester,
    onDateChanged: (LocalDate) -> Unit,
    onTimeModeChanged: (ManualSessionTimeMode) -> Unit,
    onStartTimeChanged: (String) -> Unit,
    onStartTimePicked: (Int, Int) -> Unit,
    onDurationChanged: (String) -> Unit,
    onDurationPresetSelected: (Int) -> Unit,
    onTechniqueChanged: (String?) -> Unit,
    onApplySuggestedTechniqueClicked: () -> Unit,
    onApplyLastUsedTechniqueClicked: () -> Unit,
    onApplyFavoriteTechniqueClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
    onManageTechniquesClicked: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(dateBringIntoView),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DateSelector(
                selectedDate = state.selectedDate,
                dateError = state.dateError,
                focusRequester = dateFocusRequester,
                onDateChanged = onDateChanged,
            )
        }

        TimeModeSelector(
            mode = state.timeMode,
            onChanged = onTimeModeChanged,
            onOpenHelp = { onOpenHelp(ContextualHelpTopic.TIME_MODE) },
        )
        if (state.formEntryMode == FormEntryMode.QUICK && state.timeMode != ManualSessionTimeMode.JUST_FINISHED) {
            FilterChip(
                selected = false,
                onClick = { onTimeModeChanged(ManualSessionTimeMode.JUST_FINISHED) },
                label = { Text("Usar ahora (acabo de terminar)") },
                modifier = Modifier.testTag("quick-just-finished-chip"),
            )
        }
        if (state.timeMode == ManualSessionTimeMode.JUST_FINISHED) {
            Text(
                text = "Se usará la fecha y hora actuales al guardar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.timeMode == ManualSessionTimeMode.CHOOSE_DATE_TIME) {
            val context = LocalContext.current
            OutlinedTextField(
                value = state.startTime,
                onValueChange = onStartTimeChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(timeBringIntoView)
                    .focusRequester(timeFocusRequester)
                    .testTag("start-time-field"),
                label = { Text("Hora de inicio (HH:mm)") },
                placeholder = { Text("Ej: 07:30") },
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val match = Regex("""(\d{1,2}):(\d{2})""").matchEntire(state.startTime.trim())
                            val parsedHour = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..23 }
                            val parsedMinute = match?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it in 0..59 }
                            val cal = Calendar.getInstance()
                            val initHour = parsedHour ?: cal.get(Calendar.HOUR_OF_DAY)
                            val initMinute = parsedMinute ?: cal.get(Calendar.MINUTE)
                            TimePickerDialog(
                                context,
                                { _, hourOfDay, minute ->
                                    onStartTimePicked(hourOfDay, minute)
                                },
                                initHour,
                                initMinute,
                                true,
                            ).show()
                        },
                        modifier = Modifier.semantics { contentDescription = "Elegir hora de inicio" },
                    ) {
                        Text("Elegir")
                    }
                },
                supportingText = {
                    if (state.timeError != null) {
                        FieldMessage(state.timeError)
                    } else {
                        Text(
                            text = "Formato 24 h (HH:mm)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                singleLine = true,
                isError = state.timeError != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next,
                ),
            )
        } else {
            FieldMessage(state.timeError)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(durationBringIntoView),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Duración en minutos", style = MaterialTheme.typography.bodyMedium)
                ContextualHelpButton(
                    topic = ContextualHelpTopic.DURATION,
                    onClick = onOpenHelp,
                    testTag = "help-button-duration",
                )
            }
            if (state.durationReason != null) {
                Text(
                    text = state.durationReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("duration-reason-text"),
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                state.commonDurations.forEach { minutes ->
                    val isSelected = state.durationMinutes == minutes.toString()
                    FilterChip(
                        selected = isSelected,
                        onClick = { onDurationPresetSelected(minutes) },
                        label = { Text("$minutes min") },
                        leadingIcon = if (isSelected) {
                            { Text("✓", fontWeight = FontWeight.Bold) }
                        } else null,
                        modifier = Modifier.semantics {
                            selected = isSelected
                            contentDescription = "Duración predeterminada $minutes minutos"
                        },
                    )
                }
                val isCustomSelected = state.durationMinutes.isNotBlank() &&
                    state.durationMinutes.toIntOrNull() !in state.commonDurations
                FilterChip(
                    selected = isCustomSelected,
                    onClick = {
                        runCatching { durationFocusRequester.requestFocus() }
                    },
                    label = { Text(if (isCustomSelected) "Otra (${state.durationMinutes} min)" else "Otra") },
                    leadingIcon = if (isCustomSelected) {
                        { Text("✓", fontWeight = FontWeight.Bold) }
                    } else null,
                    modifier = Modifier
                        .testTag("duration-chip-other")
                        .semantics {
                            selected = isCustomSelected
                            contentDescription = "Duración personalizada u otra"
                        },
                )
            }
            OutlinedTextField(
                value = state.durationMinutes,
                onValueChange = onDurationChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(durationFocusRequester)
                    .testTag("duration-field")
                    .semantics { contentDescription = "Duración en minutos" },
                label = { Text("Duración personalizada") },
                trailingIcon = { Text("min", modifier = Modifier.padding(end = 12.dp)) },
                singleLine = true,
                isError = state.durationError != null,
                supportingText = { FieldMessage(state.durationError) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(techniqueBringIntoView),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val suggested = state.suggestedTechnique
            val lastUsed = state.lastUsedTechnique
            val favorite = state.favoriteTechnique
            if (suggested != null || lastUsed != null || favorite != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (suggested != null) {
                        FilterChip(
                            selected = state.selectedTechniqueId == suggested.id,
                            onClick = onApplySuggestedTechniqueClicked,
                            label = { Text("Sugerida: ${suggested.name}") },
                            modifier = Modifier.testTag("suggested-technique-chip"),
                        )
                    } else if (lastUsed != null) {
                        FilterChip(
                            selected = state.selectedTechniqueId == lastUsed.id,
                            onClick = onApplyLastUsedTechniqueClicked,
                            label = { Text("Usar última técnica: ${lastUsed.name}") },
                            modifier = Modifier.testTag("last-used-technique-chip"),
                        )
                    }
                    if (favorite != null && favorite.id != suggested?.id && favorite.id != lastUsed?.id) {
                        FilterChip(
                            selected = state.selectedTechniqueId == favorite.id,
                            onClick = onApplyFavoriteTechniqueClicked,
                            label = { Text("★ ${favorite.name}") },
                            modifier = Modifier.testTag("favorite-technique-chip"),
                        )
                    }
                }
                if (suggested != null) {
                    Text(
                        text = suggested.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("suggested-technique-reason"),
                    )
                }
            }
            TechniqueSelector(
                techniques = state.availableTechniques,
                selectedTechniqueId = state.selectedTechniqueId,
                focusRequester = techniqueFocusRequester,
                onTechniqueChanged = onTechniqueChanged,
                onOpenHelp = { onOpenHelp(ContextualHelpTopic.TECHNIQUE) },
            )
        }
        TextButton(
            onClick = onManageTechniquesClicked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Gestionar técnicas")
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = if (expanded) "▾" else "▸",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DuringObservationFields(
    state: ManualSessionUiState,
    optionsByCategory: Map<ObservationConceptualCategory, List<ObservationOptionUiModel>>,
    isDarkTheme: Boolean,
    onObservationFilterQueryChanged: (String) -> Unit,
    onInlineCustomCategoryChanged: (ObservationConceptualCategory) -> Unit,
    onCreateInlineCustomObservationClicked: () -> Unit,
    onToggleCategoryExpanded: (ObservationConceptualCategory) -> Unit,
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onObservationRawTextChanged: (String, String) -> Unit,
    onClearObservationRawTextClicked: (String) -> Unit,
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit,
    onCustomObservationNameChanged: (String) -> Unit,
    onCreateCustomObservationClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.reflectionLoadError != null) {
            Text(state.reflectionLoadError, color = MaterialTheme.colorScheme.error)
        }
        if (state.observationOptions.isNotEmpty()) {
            ObservationFilterBox(
                query = state.observationFilterQuery,
                onQueryChanged = onObservationFilterQueryChanged,
            )
            InlineCustomObservationBar(
                query = state.observationFilterQuery,
                observationOptions = state.observationOptions,
                selectedCategory = state.inlineCustomObservationCategory,
                onCategorySelected = onInlineCustomCategoryChanged,
                onCreateClicked = onCreateInlineCustomObservationClicked,
            )
        }
        DuringCategorySpecs.forEach { spec ->
            val rawOptions = optionsByCategory[spec.category].orEmpty()
            val categoryOptions = remember(rawOptions, state.observationFilterQuery, state.selectedObservationIds) {
                rawOptions.filterByQuery(state.observationFilterQuery, state.selectedObservationIds)
            }
            if (categoryOptions.isNotEmpty() || state.customObservationCategory == spec.category) {
                ObservationCategoryGroup(
                    category = spec.category,
                    title = spec.title,
                    question = spec.question,
                    formula = spec.formula,
                    examplePlaceholder = spec.examplePlaceholder,
                    options = categoryOptions,
                    state = state,
                    isDarkTheme = isDarkTheme,
                    onToggleCategoryExpanded = onToggleCategoryExpanded,
                    onObservationToggled = onObservationToggled,
                    onObservationRawTextChanged = onObservationRawTextChanged,
                    onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                    onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                    onCustomObservationNameChanged = onCustomObservationNameChanged,
                    onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                    onOpenHelp = onOpenHelp,
                )
            }
        }
        if (state.reflectionError != null) {
            Text(state.reflectionError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun QuickReflectionFields(
    state: ManualSessionUiState,
    optionsByCategory: Map<ObservationConceptualCategory, List<ObservationOptionUiModel>>,
    isDarkTheme: Boolean,
    onObservationFilterQueryChanged: (String) -> Unit,
    onInlineCustomCategoryChanged: (ObservationConceptualCategory) -> Unit,
    onCreateInlineCustomObservationClicked: () -> Unit,
    onToggleCategoryExpanded: (ObservationConceptualCategory) -> Unit,
    onGratitudeChanged: (String) -> Unit,
    onClearGratitudeClicked: () -> Unit,
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onObservationRawTextChanged: (String, String) -> Unit,
    onClearObservationRawTextClicked: (String) -> Unit,
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit,
    onCustomObservationNameChanged: (String) -> Unit,
    onCreateCustomObservationClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.reflectionLoadError != null) {
            Text(state.reflectionLoadError, color = MaterialTheme.colorScheme.error)
        }
        if (state.observationOptions.isNotEmpty()) {
            ObservationFilterBox(
                query = state.observationFilterQuery,
                onQueryChanged = onObservationFilterQueryChanged,
            )
            InlineCustomObservationBar(
                query = state.observationFilterQuery,
                observationOptions = state.observationOptions,
                selectedCategory = state.inlineCustomObservationCategory,
                onCategorySelected = onInlineCustomCategoryChanged,
                onCreateClicked = onCreateInlineCustomObservationClicked,
            )
            ObservationConceptualCategory.entries.forEach { category ->
                val rawOptions = optionsByCategory[category].orEmpty()
                val categoryOptions = remember(rawOptions, state.observationFilterQuery, state.selectedObservationIds) {
                    rawOptions.filterByQuery(state.observationFilterQuery, state.selectedObservationIds)
                }
                if (categoryOptions.isNotEmpty() || state.customObservationCategory == category) {
                    val spec = AllCategorySpecs[category]
                    ObservationCategoryGroup(
                        category = category,
                        title = spec?.title ?: category.sectionTitle,
                        question = spec?.question,
                        formula = spec?.formula,
                        examplePlaceholder = spec?.examplePlaceholder ?: "Detalle breve opcional",
                        options = categoryOptions,
                        state = state,
                        isDarkTheme = isDarkTheme,
                        onToggleCategoryExpanded = onToggleCategoryExpanded,
                        onObservationToggled = onObservationToggled,
                        onObservationRawTextChanged = onObservationRawTextChanged,
                        onClearObservationRawTextClicked = onClearObservationRawTextClicked,
                        onCustomObservationCategoryChanged = onCustomObservationCategoryChanged,
                        onCustomObservationNameChanged = onCustomObservationNameChanged,
                        onCreateCustomObservationClicked = onCreateCustomObservationClicked,
                        onOpenHelp = onOpenHelp,
                    )
                }
            }
        }
        GratitudeInputField(
            value = state.gratitudeText,
            onValueChange = onGratitudeChanged,
            onClearClicked = onClearGratitudeClicked,
            onOpenHelp = onOpenHelp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gratitude-field"),
        )
        if (state.reflectionError != null) {
            Text(state.reflectionError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ObservationFilterBox(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("observation-filter-field"),
        label = { Text("Filtrar o crear opción de reflexión") },
        singleLine = true,
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onQueryChanged("") },
                    modifier = Modifier.semantics { contentDescription = "Limpiar filtro de opciones" },
                ) {
                    Text("✕", fontWeight = FontWeight.Bold)
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineCustomObservationBar(
    query: String,
    observationOptions: List<ObservationOptionUiModel>,
    selectedCategory: ObservationConceptualCategory,
    onCategorySelected: (ObservationConceptualCategory) -> Unit,
    onCreateClicked: () -> Unit,
) {
    val cleanQuery = query.trim()
    val hasExactMatch = remember(cleanQuery, observationOptions) {
        cleanQuery.isBlank() || observationOptions.any { it.name.equals(cleanQuery, ignoreCase = true) }
    }
    if (cleanQuery.length < 2 || hasExactMatch) return

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline-custom-observation-bar"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "¿No aparece \"$cleanQuery\"? Agrégala al instante a tu catálogo local:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ObservationConceptualCategory.entries.forEach { category ->
                    AnclaSelectableChip(
                        label = category.sectionTitle,
                        isSelected = selectedCategory == category,
                        onClick = { onCategorySelected(category) },
                        testTag = "inline-custom-cat-${category.name}",
                    )
                }
            }
            Button(
                onClick = onCreateClicked,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inline-create-observation-button"),
            ) {
                Text("+ Crear \"$cleanQuery\" en ${selectedCategory.sectionTitle}")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObservationCategoryGroup(
    category: ObservationConceptualCategory,
    title: String,
    question: String?,
    formula: String?,
    examplePlaceholder: String,
    options: List<ObservationOptionUiModel>,
    state: ManualSessionUiState,
    isDarkTheme: Boolean,
    onToggleCategoryExpanded: (ObservationConceptualCategory) -> Unit = {},
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onObservationRawTextChanged: (String, String) -> Unit,
    onClearObservationRawTextClicked: (String) -> Unit,
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit,
    onCustomObservationNameChanged: (String) -> Unit,
    onCreateCustomObservationClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit = {},
) {
    val tiers = state.observationTiersByCategory[category]
    val isFilterBlank = state.observationFilterQuery.isBlank()
    val isExpanded = category in state.expandedObservationCategories
    val showTieredSubset = isFilterBlank && !isExpanded && tiers != null && tiers.hasTieredSubset

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            ContextualHelpButton(
                topic = ContextualHelpTopic.forObservationCategory(category),
                onClick = onOpenHelp,
                testTag = "help-button-obs-${category.name}",
            )
        }
        if (question != null) {
            Text(
                text = if (formula != null) "$question · Fórmula: $formula" else question,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showTieredSubset && tiers != null) {
            val selectedOptions = remember(options, state.selectedObservationIds) {
                options.filter { it.id.value in state.selectedObservationIds }
            }
            val selectedIds = state.selectedObservationIds
            val remainingFavorites = remember(tiers.favorites, selectedIds) {
                tiers.favorites.filter { it.id.value !in selectedIds }
            }
            val excludeForFrequent = remember(selectedIds, tiers.favorites) {
                selectedIds + tiers.favorites.map { it.id.value }
            }
            val remainingFrequent = remember(tiers.frequent, excludeForFrequent) {
                tiers.frequent.filter { it.id.value !in excludeForFrequent }
            }
            val excludeForRecent = remember(excludeForFrequent, tiers.frequent) {
                excludeForFrequent + tiers.frequent.map { it.id.value }
            }
            val remainingRecent = remember(tiers.recent, excludeForRecent) {
                tiers.recent.filter { it.id.value !in excludeForRecent }
            }

            if (selectedOptions.isNotEmpty()) {
                ObservationTierSection(
                    label = "Seleccionadas",
                    options = selectedOptions,
                    selectedIds = state.selectedObservationIds,
                    isDarkTheme = isDarkTheme,
                    onToggle = onObservationToggled,
                )
            }
            if (remainingFavorites.isNotEmpty()) {
                ObservationTierSection(
                    label = "Favoritas",
                    options = remainingFavorites,
                    selectedIds = state.selectedObservationIds,
                    isDarkTheme = isDarkTheme,
                    onToggle = onObservationToggled,
                )
            }
            if (remainingFrequent.isNotEmpty()) {
                ObservationTierSection(
                    label = "Frecuentes",
                    options = remainingFrequent,
                    selectedIds = state.selectedObservationIds,
                    isDarkTheme = isDarkTheme,
                    onToggle = onObservationToggled,
                )
            }
            if (remainingRecent.isNotEmpty()) {
                ObservationTierSection(
                    label = "Recientes",
                    options = remainingRecent,
                    selectedIds = state.selectedObservationIds,
                    isDarkTheme = isDarkTheme,
                    onToggle = onObservationToggled,
                )
            }
            val shownCount = selectedOptions.size + remainingFavorites.size + remainingFrequent.size + remainingRecent.size
            if (tiers.all.size > shownCount) {
                TextButton(
                    onClick = { onToggleCategoryExpanded(category) },
                    modifier = Modifier.testTag("expand-category-${category.name}"),
                ) {
                    Text("Ver todas (${tiers.all.size})")
                }
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { option ->
                    key(option.id.value) {
                        ObservationOptionChip(
                            option = option,
                            isSelected = option.id.value in state.selectedObservationIds,
                            isDarkTheme = isDarkTheme,
                            onToggle = { onObservationToggled(option) },
                        )
                    }
                }
            }
            if (isFilterBlank && isExpanded && tiers != null && tiers.hasTieredSubset) {
                TextButton(
                    onClick = { onToggleCategoryExpanded(category) },
                    modifier = Modifier.testTag("collapse-category-${category.name}"),
                ) {
                    Text("Mostrar solo frecuentes y recientes")
                }
            }
        }
        options.filter { it.id.value in state.selectedObservationIds }.forEach { selectedOption ->
            val rawValue = state.observationRawTextById[selectedOption.id.value].orEmpty()
            OutlinedTextField(
                value = rawValue,
                onValueChange = { onObservationRawTextChanged(selectedOption.id.value, it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp, max = 140.dp),
                label = { Text("Detalle breve sobre ${selectedOption.name} (opcional)") },
                placeholder = { Text(examplePlaceholder) },
                trailingIcon = if (rawValue.isNotBlank()) {
                    {
                        IconButton(
                            onClick = { onClearObservationRawTextClicked(selectedOption.id.value) },
                            modifier = Modifier.semantics { contentDescription = "Limpiar detalle de ${selectedOption.name}" },
                        ) {
                            Text("✕", fontWeight = FontWeight.Bold)
                        }
                    }
                } else null,
                minLines = 1,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Default,
                ),
            )
        }
        if (state.customObservationCategory == category) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = state.customObservationName,
                    onValueChange = onCustomObservationNameChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nueva opción en $title") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onCreateCustomObservationClicked() }),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { onCustomObservationCategoryChanged(null) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = onCreateCustomObservationClicked,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Agregar opción")
                    }
                }
            }
        } else {
            TextButton(
                onClick = { onCustomObservationCategoryChanged(category) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Otro en $title…")
            }
        }
    }
}

@Composable
private fun GratitudeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    onClearClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Espacio personal de agradecimiento",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ContextualHelpButton(
                topic = ContextualHelpTopic.GRATITUDE,
                onClick = onOpenHelp,
                testTag = "help-button-gratitude",
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.heightIn(min = 76.dp, max = 152.dp),
            label = { Text("Agradecimiento (opcional)") },
            placeholder = { Text("¿Por qué te sientes agradecido hoy? (ej. Poder pausar 10 minutos)") },
            trailingIcon = if (value.isNotBlank()) {
                {
                    IconButton(
                        onClick = onClearClicked,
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteInputField(
    value: String,
    noteError: String?,
    isDetailedMode: Boolean,
    onValueChange: (String) -> Unit,
    onClearClicked: () -> Unit,
    bringIntoViewRequester: BringIntoViewRequester,
    focusRequester: FocusRequester,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (isDetailedMode) {
            Text(
                text = "¿Qué quieres recordar de esta sesión? · Fórmula: Qué ocurrió + qué cambió + qué aprendiste.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp, max = 160.dp)
                .focusRequester(focusRequester)
                .testTag("note-field"),
            label = { Text("Nota breve (opcional)") },
            placeholder = {
                Text(
                    text = if (isDetailedMode) {
                        "Ej: Me costó comenzar, pero después de cinco minutos sentí más calma."
                    } else {
                        "Ej: Hombros con tensión; disminuyó al final."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            },
            isError = noteError != null,
            trailingIcon = if (value.isNotBlank()) {
                {
                    IconButton(
                        onClick = onClearClicked,
                        modifier = Modifier.semantics { contentDescription = "Limpiar nota" },
                    ) {
                        Text("✕", fontWeight = FontWeight.Bold)
                    }
                }
            } else null,
            supportingText = {
                if (noteError != null) {
                    FieldMessage(noteError)
                } else {
                    Text(
                        text = "Fórmula sugerida: Zona + sensación + intensidad + cambio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            minLines = 3,
            maxLines = 6,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default,
            ),
        )
    }
}

private fun List<ObservationOptionUiModel>.filterByQuery(
    query: String,
    selectedIds: Set<String> = emptySet(),
): List<ObservationOptionUiModel> {
    val clean = query.trim()
    if (clean.isBlank()) return this
    return filter { it.id.value in selectedIds || it.name.contains(clean, ignoreCase = true) }
}

private data class CategoryGuideSpec(
    val category: ObservationConceptualCategory,
    val title: String,
    val question: String,
    val formula: String?,
    val examplePlaceholder: String,
)

private val DuringCategorySpecs = listOf(
    CategoryGuideSpec(
        category = ObservationConceptualCategory.BREATH_OBSERVATION,
        title = "Respiración",
        question = "¿Cómo estuvo tu respiración durante la sesión?",
        formula = "Ritmo + profundidad + cambio",
        examplePlaceholder = "Ej: Comenzó superficial y luego se volvió lenta y profunda.",
    ),
    CategoryGuideSpec(
        category = ObservationConceptualCategory.BODY_SENSATION,
        title = "Sensaciones corporales",
        question = "¿Qué sensación corporal fue más relevante?",
        formula = "Zona + sensación + intensidad + cambio",
        examplePlaceholder = "Ej: Hombros, tensión moderada, disminuyó al final.",
    ),
    CategoryGuideSpec(
        category = ObservationConceptualCategory.ATTENTION_STATE,
        title = "Atención y foco",
        question = "¿Cómo estuvo tu atención durante la práctica?",
        formula = null,
        examplePlaceholder = "Ej: Me distraje al principio y luego volví con calma.",
    ),
    CategoryGuideSpec(
        category = ObservationConceptualCategory.DIFFICULTY,
        title = "Distracciones y dificultades",
        question = "¿Qué te distrajo y qué pasó después?",
        formula = "Distracción + facilidad para volver",
        examplePlaceholder = "Ej: Pensamientos sobre pendientes; volví fácilmente.",
    ),
    CategoryGuideSpec(
        category = ObservationConceptualCategory.MENTAL_TOPIC,
        title = "Temas de pensamiento",
        question = "¿Qué temas aparecieron con frecuencia?",
        formula = null,
        examplePlaceholder = "Ej: Planes de la semana.",
    ),
)

private val AllCategorySpecs = (DuringCategorySpecs + listOf(
    CategoryGuideSpec(
        category = ObservationConceptualCategory.PHYSICAL_STATE,
        title = "Estado físico previo",
        question = "¿Cómo estaba tu cuerpo antes de comenzar?",
        formula = null,
        examplePlaceholder = "Ej: Cansancio leve en espalda.",
    ),
    CategoryGuideSpec(
        category = ObservationConceptualCategory.EMOTION,
        title = "Emociones",
        question = "¿Qué emociones estuvieron presentes?",
        formula = null,
        examplePlaceholder = "Ej: Serenidad al cierre.",
    ),
)).associateBy { it.category }

@Composable
private fun TimeModeSelector(
    mode: ManualSessionTimeMode,
    onChanged: (ManualSessionTimeMode) -> Unit,
    onOpenHelp: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = when (mode) {
        ManualSessionTimeMode.JUST_FINISHED -> "Acabo de terminar"
        ManualSessionTimeMode.CHOOSE_DATE_TIME -> "Elegir fecha y hora"
        ManualSessionTimeMode.DATE_ONLY -> "No recuerdo la hora"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Momento de la sesión", style = MaterialTheme.typography.bodyMedium)
            ContextualHelpButton(
                topic = ContextualHelpTopic.TIME_MODE,
                onClick = { onOpenHelp() },
                testTag = "help-button-time-mode",
            )
        }
        Button(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(selectedLabel)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            listOf(
                ManualSessionTimeMode.JUST_FINISHED to "Acabo de terminar",
                ManualSessionTimeMode.CHOOSE_DATE_TIME to "Elegir fecha y hora",
                ManualSessionTimeMode.DATE_ONLY to "No recuerdo la hora",
            ).forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onChanged(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun TechniqueManagementDialog(
    state: TechniqueCatalogUiState,
    onDismiss: () -> Unit,
    onRetrySeed: () -> Unit,
    onAddTechniqueClicked: () -> Unit,
    onRenameTechniqueClicked: (CatalogItemId) -> Unit,
    onSetTechniqueActive: (CatalogItemId, Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gestionar técnicas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.seedError != null) {
                    Text(
                        text = state.seedError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(
                        onClick = onRetrySeed,
                        enabled = !state.isSeeding,
                    ) {
                        Text("Reintentar")
                    }
                }
                Button(
                    onClick = onAddTechniqueClicked,
                    enabled = !state.isMutating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Agregar técnica")
                }
                when {
                    state.isLoading -> Text("Cargando técnicas...", style = MaterialTheme.typography.bodyMedium)
                    state.loadError != null -> Text(
                        text = state.loadError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = state.items,
                            key = { it.id.value },
                        ) { technique ->
                            TechniqueManagementRow(
                                technique = technique,
                                isMutating = state.isMutating,
                                onRenameTechniqueClicked = onRenameTechniqueClicked,
                                onSetTechniqueActive = onSetTechniqueActive,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun TechniqueManagementRow(
    technique: TechniqueCatalogUiModel,
    isMutating: Boolean,
    onRenameTechniqueClicked: (CatalogItemId) -> Unit,
    onSetTechniqueActive: (CatalogItemId, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HorizontalDivider()
        Text(
            text = technique.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "${technique.kindText} · ${technique.statusText}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { onRenameTechniqueClicked(technique.id) },
                enabled = !isMutating,
                modifier = Modifier.semantics {
                    contentDescription = "Renombrar ${technique.name}"
                },
            ) {
                Text("Renombrar")
            }
            val actionText = if (technique.isActive) "Desactivar" else "Activar"
            TextButton(
                onClick = { onSetTechniqueActive(technique.id, !technique.isActive) },
                enabled = !isMutating,
                modifier = Modifier.semantics {
                    contentDescription = "$actionText ${technique.name}"
                },
            ) {
                Text(actionText)
            }
        }
    }
}

@Composable
internal fun TechniqueEditorDialog(
    state: TechniqueCatalogUiState,
    onDismiss: () -> Unit,
    onNameChanged: (String) -> Unit,
    onSave: () -> Unit,
) {
    val title = if (state.editorMode == TechniqueEditorMode.ADD) {
        "Agregar técnica"
    } else {
        "Renombrar técnica"
    }
    AlertDialog(
        onDismissRequest = {
            if (!state.isMutating) onDismiss()
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = state.editorName,
                onValueChange = onNameChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nombre de la técnica") },
                singleLine = true,
                isError = state.editorNameError != null,
                supportingText = { FieldMessage(state.editorNameError) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
            )
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !state.isMutating,
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isMutating,
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun DateSelector(
    selectedDate: LocalDate,
    dateError: String?,
    focusRequester: FocusRequester,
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
                    { _, year, month, dayOfMonth ->
                        onDateChanged(LocalDate.of(year, month + 1, dayOfMonth))
                    },
                    selectedDate.year,
                    selectedDate.monthValue - 1,
                    selectedDate.dayOfMonth,
                ).apply {
                    datePicker.maxDate = Calendar.getInstance().timeInMillis
                }.show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .testTag("date-button")
                .semantics {
                    contentDescription = "Fecha seleccionada ${selectedDate.format(formatter)}"
                },
        ) {
            Text(
                text = selectedDate.format(formatter),
                color = if (dateError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        FieldMessage(dateError)
    }
}

@Composable
private fun TechniqueSelector(
    techniques: List<TechniqueUiModel>,
    selectedTechniqueId: String?,
    focusRequester: FocusRequester,
    onTechniqueChanged: (String?) -> Unit,
    onOpenHelp: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = techniques.firstOrNull { it.id.value == selectedTechniqueId }?.name ?: "Sin especificar"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Técnica (opcional)", style = MaterialTheme.typography.bodyMedium)
            ContextualHelpButton(
                topic = ContextualHelpTopic.TECHNIQUE,
                onClick = { onOpenHelp() },
                testTag = "help-button-technique",
            )
        }
        Button(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .semantics { contentDescription = "Técnica opcional: $selectedName" },
        ) {
            Text(
                text = selectedName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("technique-menu"),
        ) {
            DropdownMenuItem(
                text = { Text("Sin especificar") },
                onClick = {
                    onTechniqueChanged(null)
                    expanded = false
                },
            )
            techniques.forEach { technique ->
                DropdownMenuItem(
                    text = { Text(technique.name) },
                    onClick = {
                        onTechniqueChanged(technique.id.value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RecentSessionsHeader(
    isLoading: Boolean,
    loadError: String?,
    onHistoryClicked: () -> Unit,
    onTrashClicked: () -> Unit,
    onBackupClicked: () -> Unit,
    compactHomeMode: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compactHomeMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onHistoryClicked,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Ver historial")
                }
                TextButton(
                    onClick = onTrashClicked,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Papelera")
                }
                TextButton(
                    onClick = onBackupClicked,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Copias de seguridad")
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sesiones recientes",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (compactHomeMode) {
                TextButton(
                    onClick = onHistoryClicked,
                    modifier = Modifier.testTag("home-see-all-history-button"),
                ) {
                    Text("Ver historial")
                }
            }
        }
        when {
            isLoading -> Text("Cargando sesiones...", style = MaterialTheme.typography.bodyMedium)
            loadError != null -> Text(
                text = loadError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyRecentSessions() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Aún no registraste sesiones.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "Tu primera práctica aparecerá aquí.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ContinuityNotice(onConfigure: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Tu historial está disponible en este dispositivo.", style = MaterialTheme.typography.titleMedium)
        Text("Configura una carpeta externa para mantener copias verificadas.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onConfigure) { Text("Configurar protección") }
    }
}

@Composable
private fun RecentSessionRow(
    session: RecentSessionUiModel,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Abrir sesión del ${session.dateText}"
            },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftRecoveryBanner(
    summary: DraftRecoverySummary,
    onContinue: () -> Unit,
    onViewSummary: () -> Unit,
    onDiscard: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft-recovery-banner"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Encontramos una sesión sin terminar.",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            val details = listOfNotNull(
                summary.dateText,
                summary.durationText,
                summary.techniqueText.takeIf { it != "Sin especificar" },
                summary.modeLabel,
            ).joinToString(" · ")
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier.testTag("continue-draft-button"),
                ) {
                    Text("Continuar sesión")
                }
                TextButton(
                    onClick = onViewSummary,
                    modifier = Modifier.testTag("view-draft-summary-button"),
                ) {
                    Text("Ver resumen")
                }
                TextButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("discard-draft-button"),
                ) {
                    Text("Descartar")
                }
            }
        }
    }
}

@Composable
private fun WelcomeOnboardingCard(
    onStartNow: () -> Unit,
    onSkip: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("welcome-onboarding-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Bienvenido a Ancla",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "Registra tus prácticas con calma, sin cuentas ni nube. Todo se queda en este dispositivo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStartNow,
                    modifier = Modifier.testTag("welcome-start-button"),
                ) {
                    Text("Empezar ahora")
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("dismiss-welcome-button"),
                ) {
                    Text("Omitir")
                }
            }
        }
    }
}

@Composable
private fun HomePracticePulseCard(
    pulse: HomePracticePulse,
    hasPendingDraft: Boolean = false,
    onContinueDraft: () -> Unit = {},
    onQuick5MinSession: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home-practice-pulse-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Tu ritmo de práctica",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val weekLabel = if (pulse.sessionsThisWeek == 1) "sesión" else "sesiones"
            Text(
                text = "${pulse.sessionsThisWeek} $weekLabel esta semana · ${pulse.minutesThisWeek} min",
                style = MaterialTheme.typography.titleLarge,
            )
            if (pulse.sessionsLastWeek > 0 || pulse.minutesLastWeek > 0L) {
                val lastWeekLabel = if (pulse.sessionsLastWeek == 1) "sesión" else "sesiones"
                Text(
                    text = "Semana anterior: ${pulse.sessionsLastWeek} $lastWeekLabel · ${pulse.minutesLastWeek} min",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val secondaryParts = buildList {
                pulse.lastPracticeDateText?.let { add("Última práctica: $it") }
                if (pulse.gentleStreakDays > 0) {
                    val dayWord = if (pulse.gentleStreakDays == 1) "día" else "días"
                    add("Ritmo suave: ${pulse.gentleStreakDays} $dayWord")
                }
            }
            if (secondaryParts.isNotEmpty()) {
                Text(
                    text = secondaryParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val days = listOf(
                    DayOfWeek.MONDAY to "L",
                    DayOfWeek.TUESDAY to "M",
                    DayOfWeek.WEDNESDAY to "X",
                    DayOfWeek.THURSDAY to "J",
                    DayOfWeek.FRIDAY to "V",
                    DayOfWeek.SATURDAY to "S",
                    DayOfWeek.SUNDAY to "D",
                )
                days.forEach { (day, label) ->
                    val isPracticed = day in pulse.practicedDaysThisWeek
                    val dayName = day.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))
                    val practiceStatus = if (isPracticed) "con práctica" else "sin práctica"
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isPracticed) colors.primary else colors.surface)
                            .semantics { contentDescription = "$dayName, $practiceStatus" }
                            .testTag("day-indicator-${day.name}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isPracticed) FontWeight.Bold else FontWeight.Normal,
                            color = if (isPracticed) colors.onPrimary else colors.onSurfaceVariant,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }

            if (hasPendingDraft) {
                OutlinedButton(
                    onClick = onContinueDraft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home-continue-draft-button"),
                ) {
                    Text("Continuar borrador pendiente")
                }
            } else {
                Button(
                    onClick = onQuick5MinSession,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home-quick-5min-button"),
                ) {
                    Text("Usar 5 min en el registro")
                }
            }
        }
    }
}

@Composable
private fun FrequentPatternBanner(
    pattern: FrequentPatternSuggestion,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("frequent-pattern-card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Cargar patrón habitual de ${pattern.techniqueName}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                val details = buildList {
                    add("${pattern.durationMinutes} min")
                    if (pattern.observationNames.isNotEmpty()) {
                        add(pattern.observationNames.joinToString(", "))
                    }
                }.joinToString(" · ")
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onApply,
                modifier = Modifier.testTag("apply-frequent-pattern-button"),
            ) {
                Text("Cargar")
            }
        }
    }
}

@Composable
private fun rememberPrefersReducedMotion(): Boolean {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostSaveAssessmentCard(
    prompt: PostSaveAssessmentPrompt,
    isDarkTheme: Boolean,
    onStressChanged: (Int?) -> Unit,
    onEnergyChanged: (Int?) -> Unit,
    onFocusChanged: (Int?) -> Unit,
    onSaveClicked: () -> Unit,
    onOpenDetailClicked: () -> Unit,
    onDismissClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("post-save-assessment-card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "¿Quieres registrar cómo terminaste?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                ContextualHelpButton(
                    topic = ContextualHelpTopic.POST_SAVE_ASSESSMENT,
                    onClick = onOpenHelp,
                    testTag = "help-button-post-save",
                )
            }
            Text(
                text = "Sesión guardada (${prompt.sessionSummaryText}). Opcional (0 también cuenta y se distingue de Sin registrar).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            PostSaveQuickScoreRow(
                label = "Estrés",
                fieldKey = "stress",
                field = SessionAssessmentField.STRESS,
                selectedValue = prompt.stressScore,
                baselineValue = prompt.baselineStress,
                enabled = !prompt.isSaving,
                isDarkTheme = isDarkTheme,
                onSelected = onStressChanged,
            )
            PostSaveQuickScoreRow(
                label = "Energía",
                fieldKey = "energy",
                field = SessionAssessmentField.ENERGY,
                selectedValue = prompt.energyScore,
                baselineValue = prompt.baselineEnergy,
                enabled = !prompt.isSaving,
                isDarkTheme = isDarkTheme,
                onSelected = onEnergyChanged,
            )
            PostSaveQuickScoreRow(
                label = "Foco",
                fieldKey = "focus",
                field = SessionAssessmentField.FOCUS,
                selectedValue = prompt.focusScore,
                baselineValue = prompt.baselineFocus,
                enabled = !prompt.isSaving,
                isDarkTheme = isDarkTheme,
                onSelected = onFocusChanged,
            )
            if (prompt.error != null) {
                Text(
                    text = prompt.error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    onClick = onSaveClicked,
                    enabled = !prompt.isSaving,
                    modifier = Modifier.testTag("post-save-save-assessment-button"),
                ) {
                    Text(if (prompt.isSaving) "Guardando..." else "Guardar evaluación")
                }
                TextButton(
                    onClick = onOpenDetailClicked,
                    enabled = !prompt.isSaving,
                    modifier = Modifier.testTag("post-save-open-detail-button"),
                ) {
                    Text("Completar en detalle")
                }
                TextButton(
                    onClick = onDismissClicked,
                    enabled = !prompt.isSaving,
                    modifier = Modifier.testTag("post-save-dismiss-button"),
                ) {
                    Text("Ahora no")
                }
            }
        }
    }
}

@Composable
private fun PostSaveQuickScoreRow(
    label: String,
    fieldKey: String,
    field: SessionAssessmentField,
    selectedValue: Int?,
    baselineValue: Int? = null,
    enabled: Boolean,
    isDarkTheme: Boolean,
    onSelected: (Int?) -> Unit,
) {
    val palette = MnemonicColorPolicy.semanticPaletteOrNull(
        MnemonicColorPolicy.familyForAssessmentField(field),
        darkTheme = isDarkTheme,
    )
    val valueText = selectedValue?.toString() ?: "Sin registrar"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (baselineValue != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Atajos (vs $baselineValue):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                listOf(-2, -1, 0, 1, 2).forEach { delta ->
                    val target = (baselineValue + delta).coerceIn(0, 10)
                    val deltaLabel = when {
                        delta < 0 -> "$delta ($target)"
                        delta == 0 -> "= Igual ($target)"
                        else -> "+$delta ($target)"
                    }
                    AnclaSelectableChip(
                        label = deltaLabel,
                        isSelected = selectedValue == target,
                        enabled = enabled,
                        onClick = { onSelected(target) },
                        testTag = "post-save-$fieldKey-delta-$delta",
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnclaSelectableChip(
                label = "Sin registrar",
                isSelected = selectedValue == null,
                enabled = enabled,
                onClick = { onSelected(null) },
                testTag = "post-save-$fieldKey-null",
            )
            (0..10).forEach { score ->
                AnclaSelectableChip(
                    label = score.toString(),
                    isSelected = selectedValue == score,
                    enabled = enabled,
                    onClick = { onSelected(score) },
                    testTag = "post-save-$fieldKey-$score",
                )
            }
        }
    }
}

@Composable
private fun DraftSummaryDialog(
    summary: DraftRecoverySummary,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("draft-summary-dialog"),
        title = { Text("Resumen del borrador") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Fecha: ${summary.dateText}", style = MaterialTheme.typography.bodyMedium)
                if (summary.timeText != null) {
                    Text("Hora: ${summary.timeText}", style = MaterialTheme.typography.bodyMedium)
                }
                if (summary.durationText != null) {
                    Text("Duración: ${summary.durationText}", style = MaterialTheme.typography.bodyMedium)
                }
                Text("Técnica: ${summary.techniqueText}", style = MaterialTheme.typography.bodyMedium)
                Text("Modo: ${summary.modeLabel}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Observaciones seleccionadas: ${summary.observationsCount}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Nota: ${if (summary.hasNote) "Con texto guardado" else "Sin nota"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Agradecimiento: ${if (summary.hasGratitude) "Con texto guardado" else "Sin texto"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(onClick = onContinue) {
                Text("Continuar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun DiscardDraftConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("discard-draft-dialog"),
        title = { Text("¿Descartar este borrador?") },
        text = {
            Text(
                "Se borrará el registro sin terminar guardado en este dispositivo. Tus sesiones ya guardadas no cambian.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm-discard-draft-button"),
            ) {
                Text("Descartar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Seguir editando")
            }
        },
    )
}

@Composable
internal fun AnclaSelectableChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    palette: MnemonicPalette? = null,
    accessibilityText: String = label,
    testTag: String? = null,
) {
    val containerColor = when {
        isSelected && palette != null -> palette.container
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        isSelected && palette != null -> palette.content
        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderStroke = when {
        isSelected && palette != null -> BorderStroke(1.25.dp, palette.indicator)
        isSelected -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
        border = borderStroke,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .defaultMinSize(minHeight = 36.dp)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = accessibilityText
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isSelected) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (palette != null) {
                Text(
                    text = palette.symbol,
                    color = if (isSelected) contentColor else palette.indicator,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ObservationOptionChip(
    option: ObservationOptionUiModel,
    isSelected: Boolean,
    isDarkTheme: Boolean,
    onToggle: () -> Unit,
) {
    val palette = MnemonicColorPolicy.semanticPaletteOrNull(option.semanticFamily, darkTheme = isDarkTheme)
    val accessibilityText = if (palette != null) {
        "${option.name}, ${palette.categoryCue}"
    } else {
        option.name
    }
    AnclaSelectableChip(
        label = option.name,
        isSelected = isSelected,
        palette = palette,
        accessibilityText = accessibilityText,
        onClick = onToggle,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObservationTierSection(
    label: String,
    options: List<ObservationOptionUiModel>,
    selectedIds: Set<String>,
    isDarkTheme: Boolean,
    onToggle: (ObservationOptionUiModel) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                key(option.id.value) {
                    ObservationOptionChip(
                        option = option,
                        isSelected = option.id.value in selectedIds,
                        isDarkTheme = isDarkTheme,
                        onToggle = { onToggle(option) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickFrequentObservationsBlock(
    options: List<ObservationOptionUiModel>,
    selectedIds: Set<String>,
    hasLastSessionPreview: Boolean,
    isDarkTheme: Boolean,
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onRepeatLastObservationsClicked: () -> Unit,
    onCompleteExperienceClicked: () -> Unit,
    onViewAllOptionsClicked: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick-frequent-observations"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Usas con frecuencia",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { option ->
                    key(option.id.value) {
                        ObservationOptionChip(
                            option = option,
                            isSelected = option.id.value in selectedIds,
                            isDarkTheme = isDarkTheme,
                            onToggle = { onObservationToggled(option) },
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (hasLastSessionPreview) {
                    TextButton(
                        onClick = onRepeatLastObservationsClicked,
                        modifier = Modifier.testTag("repeat-last-observations-button"),
                    ) {
                        Text("Repetir selecciones de la última sesión")
                    }
                }
                TextButton(
                    onClick = onCompleteExperienceClicked,
                    modifier = Modifier.testTag("complete-experience-button"),
                ) {
                    Text("Completar experiencia")
                }
                TextButton(
                    onClick = onViewAllOptionsClicked,
                    modifier = Modifier.testTag("view-all-options-button"),
                ) {
                    Text("Ver todas las opciones")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AllObservationOptionsSheet(
    state: ManualSessionUiState,
    isDarkTheme: Boolean,
    onFilterQueryChanged: (String) -> Unit,
    onCategoryFilterChanged: (ObservationConceptualCategory?) -> Unit,
    onInlineCustomCategoryChanged: (ObservationConceptualCategory) -> Unit,
    onCreateInlineCustomObservationClicked: () -> Unit,
    onObservationToggled: (ObservationOptionUiModel) -> Unit,
    onCustomObservationCategoryChanged: (ObservationConceptualCategory?) -> Unit,
    onCustomObservationNameChanged: (String) -> Unit,
    onCreateCustomObservationClicked: () -> Unit,
    onOpenHelp: (ContextualHelpTopic) -> Unit,
    onDismiss: () -> Unit,
) {
    val groupedByCategory = remember(
        state.observationOptions,
        state.observationFilterQuery,
        state.selectedObservationIds,
        state.allObservationsCategoryFilter,
    ) {
        val categories = if (state.allObservationsCategoryFilter != null) {
            listOf(state.allObservationsCategoryFilter)
        } else {
            ObservationConceptualCategory.entries
        }
        categories.mapNotNull { category ->
            val filtered = state.observationOptions
                .filter { it.conceptualCategory == category }
                .filterByQuery(state.observationFilterQuery, state.selectedObservationIds)
            if (filtered.isEmpty() && state.customObservationCategory != category) {
                null
            } else {
                category to filtered
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("all-observations-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Todas las opciones",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${state.selectedObservationIds.size} seleccionadas · toca o busca para agregar las tuyas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ContextualHelpButton(
                    topic = ContextualHelpTopic.REFLECTION,
                    onClick = onOpenHelp,
                    testTag = "help-button-all-observations",
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close-all-observations-sheet"),
                ) {
                    Text("Listo")
                }
            }

            ObservationFilterBox(
                query = state.observationFilterQuery,
                onQueryChanged = onFilterQueryChanged,
            )
            InlineCustomObservationBar(
                query = state.observationFilterQuery,
                observationOptions = state.observationOptions,
                selectedCategory = state.inlineCustomObservationCategory,
                onCategorySelected = onInlineCustomCategoryChanged,
                onCreateClicked = onCreateInlineCustomObservationClicked,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnclaSelectableChip(
                    label = "Todas",
                    isSelected = state.allObservationsCategoryFilter == null,
                    onClick = { onCategoryFilterChanged(null) },
                )
                ObservationConceptualCategory.entries.forEach { category ->
                    AnclaSelectableChip(
                        label = category.sectionTitle,
                        isSelected = state.allObservationsCategoryFilter == category,
                        onClick = { onCategoryFilterChanged(category) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = groupedByCategory,
                    key = { (category, _) -> category.name },
                ) { (category, options) ->
                    val spec = AllCategorySpecs[category]
                    val title = spec?.title ?: category.sectionTitle
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            ContextualHelpButton(
                                topic = ContextualHelpTopic.forObservationCategory(category),
                                onClick = onOpenHelp,
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            options.forEach { option ->
                                key(option.id.value) {
                                    ObservationOptionChip(
                                        option = option,
                                        isSelected = option.id.value in state.selectedObservationIds,
                                        isDarkTheme = isDarkTheme,
                                        onToggle = { onObservationToggled(option) },
                                    )
                                }
                            }
                        }
                        if (state.customObservationCategory == category) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = state.customObservationName,
                                    onValueChange = onCustomObservationNameChanged,
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Nueva opción en $title") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { onCreateCustomObservationClicked() }),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = { onCustomObservationCategoryChanged(null) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Cancelar")
                                    }
                                    Button(
                                        onClick = onCreateCustomObservationClicked,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Agregar opción")
                                    }
                                }
                            }
                        } else {
                            TextButton(
                                onClick = { onCustomObservationCategoryChanged(category) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Otro en $title…")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShareAppDialog(
    isPreparing: Boolean,
    onShare: (preferWhatsApp: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("share-app-dialog"),
        title = { Text("Compartir Ancla (solo instalador)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Se enviará únicamente el archivo instalador de la app (.apk) desde este dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Privacidad garantizada: nunca incluye tus sesiones, notas, agradecimientos, evaluaciones ni copias locales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onShare(false) },
                    enabled = !isPreparing,
                    modifier = Modifier.testTag("share-other-app-button"),
                ) {
                    Text("Elegir otra app")
                }
                Button(
                    onClick = { onShare(true) },
                    enabled = !isPreparing,
                    modifier = Modifier.testTag("share-whatsapp-button"),
                ) {
                    Text(if (isPreparing) "Preparando..." else "Enviar por WhatsApp")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isPreparing,
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun RepeatObservationsPreviewDialog(
    preview: LastSessionObservationPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("repeat-observations-dialog"),
        title = { Text("Repetir selecciones del ${preview.sessionDateText}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = preview.optionNames.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Solo se aplicarán estas selecciones. Tus notas, detalles escritos y agradecimientos personales nunca se copian.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm-repeat-observations-button"),
            ) {
                Text("Aplicar selecciones")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomizeRegistrationDialog(
    state: ManualSessionUiState,
    isDarkTheme: Boolean,
    onSuggestionsEnabledChanged: (Boolean) -> Unit,
    onFavoriteTechniqueSelected: (String?) -> Unit,
    onFavoriteDurationSelected: (Int?) -> Unit,
    onToggleFavoriteObservationClicked: (String) -> Unit,
    onResetPersonalizationClicked: () -> Unit,
    onOpenPracticeGuide: (Int) -> Unit = {},
    onBackupClicked: () -> Unit = {},
    onShareAppClicked: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var favoriteSearchQuery by remember { mutableStateOf("") }
    var showAllFavorites by remember { mutableStateOf(false) }
    var dialogHelpTopic by remember { mutableStateOf<ContextualHelpTopic?>(null) }

    val displayedFavorites = remember(
        state.observationOptions,
        state.adaptivePreferences.favoriteObservationIds,
        favoriteSearchQuery,
        showAllFavorites,
    ) {
        val clean = favoriteSearchQuery.trim()
        val matched = if (clean.isBlank()) {
            state.observationOptions
        } else {
            state.observationOptions.filter { it.name.contains(clean, ignoreCase = true) }
        }
        if (clean.isNotBlank() || showAllFavorites) {
            matched
        } else {
            val favs = matched.filter { it.id.value in state.adaptivePreferences.favoriteObservationIds }
            val nonFavs = matched.filter { it.id.value !in state.adaptivePreferences.favoriteObservationIds }
            (favs + nonFavs).take(18)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("customize-registration-dialog"),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Ajustes", modifier = Modifier.weight(1f).semantics { heading() })
                ContextualHelpButton(
                    topic = ContextualHelpTopic.CUSTOMIZE_REGISTRATION,
                    onClick = { dialogHelpTopic = it },
                    testTag = "help-button-customize-registration",
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Preferencias de registro",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sugerencias al registrar",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Se calculan en el dispositivo a partir de tus selecciones anteriores.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.adaptivePreferences.suggestionsEnabled,
                        onCheckedChange = onSuggestionsEnabledChanged,
                        modifier = Modifier.testTag("suggestions-master-toggle"),
                    )
                }
                if (state.availableTechniques.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Técnica favorita", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AnclaSelectableChip(
                                label = "Ninguna",
                                isSelected = state.adaptivePreferences.favoriteTechniqueId == null,
                                onClick = { onFavoriteTechniqueSelected(null) },
                            )
                            state.availableTechniques.forEach { tech ->
                                key(tech.id.value) {
                                    AnclaSelectableChip(
                                        label = tech.name,
                                        isSelected = state.adaptivePreferences.favoriteTechniqueId == tech.id.value,
                                        onClick = { onFavoriteTechniqueSelected(tech.id.value) },
                                    )
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Duración favorita", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnclaSelectableChip(
                            label = "Ninguna",
                            isSelected = state.adaptivePreferences.favoriteDurationMinutes == null,
                            onClick = { onFavoriteDurationSelected(null) },
                        )
                        AdaptiveSuggestionsSnapshot.DEFAULT_DURATIONS.forEach { mins ->
                            AnclaSelectableChip(
                                label = "$mins min",
                                isSelected = state.adaptivePreferences.favoriteDurationMinutes == mins,
                                onClick = { onFavoriteDurationSelected(mins) },
                            )
                        }
                    }
                }
                if (state.observationOptions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Observaciones favoritas", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = favoriteSearchQuery,
                            onValueChange = { favoriteSearchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("customize-favorites-search"),
                            label = { Text("Buscar observación") },
                            singleLine = true,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            displayedFavorites.forEach { opt ->
                                key(opt.id.value) {
                                    val fav = opt.id.value in state.adaptivePreferences.favoriteObservationIds
                                    val palette = MnemonicColorPolicy.semanticPaletteOrNull(
                                        opt.semanticFamily,
                                        darkTheme = isDarkTheme,
                                    )
                                    AnclaSelectableChip(
                                        label = if (fav) "★ ${opt.name}" else opt.name,
                                        isSelected = fav,
                                        palette = palette,
                                        onClick = { onToggleFavoriteObservationClicked(opt.id.value) },
                                    )
                                }
                            }
                        }
                        if (favoriteSearchQuery.isBlank() && state.observationOptions.size > displayedFavorites.size && !showAllFavorites) {
                            TextButton(
                                onClick = { showAllFavorites = true },
                                modifier = Modifier.testTag("customize-show-all-observations-button"),
                            ) {
                                Text("Mostrar todas (${state.observationOptions.size})")
                            }
                        }
                    }
                }
                HorizontalDivider()
                TextButton(
                    onClick = onResetPersonalizationClicked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset-personalization-button"),
                ) {
                    Text("Restablecer personalización local")
                }

                HorizontalDivider()

                SettingsSection(
                    title = "Copias de seguridad",
                    summary = "Guarda una copia de tus sesiones o recupera una copia existente.",
                    modifier = Modifier.testTag("settings-backup-card"),
                ) {
                    OutlinedButton(
                        onClick = onBackupClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings-go-to-backup-button"),
                    ) {
                        Text("Gestionar copias de seguridad")
                    }
                }

                SettingsSection(
                    title = "Privacidad",
                    summary = "Ancla funciona sin conexión, sin cuentas ni telemetría. Android puede incluir tus datos en sus copias de seguridad según tu configuración.",
                    modifier = Modifier.testTag("settings-privacy-card"),
                )

                SettingsSection(
                    title = "Compartir Ancla",
                    summary = "Envía solo el instalador. Tus sesiones y notas quedan fuera del archivo.",
                    modifier = Modifier.testTag("settings-share-card"),
                ) {
                    OutlinedButton(
                        onClick = onShareAppClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings-share-app-button"),
                    ) {
                        Text("Compartir instalador (.apk)")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Listo")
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
private fun SettingsSection(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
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
    DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-BO")).withZone(ZoneId.of("America/La_Paz"))
