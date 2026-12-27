package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import java.time.LocalDate

@Immutable
data class TechniqueUiModel(
    val id: CatalogItemId,
    val name: String,
)

@Immutable
data class RecentSessionUiModel(
    val id: MeditationSessionId,
    val date: LocalDate,
    val dateText: String,
    val timeText: String? = null,
    val durationText: String,
    val techniqueText: String,
    val notePreview: String?,
)
