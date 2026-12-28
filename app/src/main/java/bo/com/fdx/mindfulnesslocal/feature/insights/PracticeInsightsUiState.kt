package bo.com.fdx.mindfulnesslocal.feature.insights

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.domain.usecase.HabitAndValueSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.InsightsRange
import bo.com.fdx.mindfulnesslocal.domain.usecase.PracticeInsightsSnapshot

@Immutable
data class PracticeInsightsUiState(
    val isLoading: Boolean = true,
    val selectedRange: InsightsRange = InsightsRange.DAYS_30,
    val snapshot: PracticeInsightsSnapshot? = null,
    val habitSnapshot: HabitAndValueSnapshot? = null,
    val loadError: String? = null,
)
