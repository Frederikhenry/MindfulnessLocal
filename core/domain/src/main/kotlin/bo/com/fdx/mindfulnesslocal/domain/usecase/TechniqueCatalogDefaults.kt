package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.model.CatalogItemId

data class DefaultTechniqueSpec(
    val id: CatalogItemId,
    val canonicalKey: String,
    val displayName: String,
    val sortOrder: Int,
)

object TechniqueCatalogDefaults {
    val items: List<DefaultTechniqueSpec> = listOf(
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000010"),
            canonicalKey = "system.technique.breath_awareness",
            displayName = "Atención a la respiración",
            sortOrder = 10,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000020"),
            canonicalKey = "system.technique.open_monitoring",
            displayName = "Atención plena abierta",
            sortOrder = 20,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000030"),
            canonicalKey = "system.technique.body_scan",
            displayName = "Escaneo corporal",
            sortOrder = 30,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000040"),
            canonicalKey = "system.technique.loving_kindness",
            displayName = "Bondad amorosa",
            sortOrder = 40,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000050"),
            canonicalKey = "system.technique.mantra",
            displayName = "Meditación con mantra",
            sortOrder = 50,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000060"),
            canonicalKey = "system.technique.visualization",
            displayName = "Visualización",
            sortOrder = 60,
        ),
        DefaultTechniqueSpec(
            id = CatalogItemId("00000000-0000-4000-8000-000000000070"),
            canonicalKey = "system.technique.walking",
            displayName = "Meditación caminando",
            sortOrder = 70,
        ),
    )
}
