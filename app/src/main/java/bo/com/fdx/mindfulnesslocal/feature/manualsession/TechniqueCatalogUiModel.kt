package bo.com.fdx.mindfulnesslocal.feature.manualsession

import bo.com.fdx.mindfulnesslocal.model.CatalogItemId

data class TechniqueCatalogUiModel(
    val id: CatalogItemId,
    val name: String,
    val kindText: String,
    val statusText: String,
    val isActive: Boolean,
)

enum class TechniqueEditorMode {
    ADD,
    RENAME,
}

data class TechniqueCatalogUiState(
    val items: List<TechniqueCatalogUiModel> = emptyList(),
    val isLoading: Boolean = true,
    val isSeeding: Boolean = false,
    val isMutating: Boolean = false,
    val loadError: String? = null,
    val seedError: String? = null,
    val isManagementOpen: Boolean = false,
    val editorMode: TechniqueEditorMode? = null,
    val editorTechniqueId: String? = null,
    val editorName: String = "",
    val editorNameError: String? = null,
    val userMessage: String? = null,
)
