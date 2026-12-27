package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.runtime.Immutable
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObservationConceptualCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.ObservationCategory

@Immutable
data class ObservationOptionUiModel(
    val id: CatalogItemId,
    val name: String,
    val conceptualCategory: ObservationConceptualCategory,
    val observationCategory: ObservationCategory,
    val canonicalKey: String,
    val semanticFamily: MnemonicSemanticFamily = MnemonicColorPolicy.familyForObservationKey(canonicalKey),
)
