package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId

class CreateTechniqueUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        id: CatalogItemId,
        displayName: String,
    ): DataResult<CatalogItem> {
        val cleanName = TechniqueNameNormalizer.clean(displayName)
        val nameError = TechniqueNameNormalizer.validationError(displayName)
        if (nameError != null) {
            return DataResult.Failure(invalidTechniqueName("createTechnique", "Invalid technique name."))
        }

        val existing = when (val result = catalogRepository.listByCategory(CatalogCategory.TECHNIQUE)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        if (existing.hasEquivalentName(cleanName)) {
            return DataResult.Failure(duplicateTechniqueName("createTechnique"))
        }

        val now = timeProvider.now()
        val item = CatalogItem(
            id = id,
            category = CatalogCategory.TECHNIQUE,
            canonicalKey = "user.technique.${id.value}",
            displayName = cleanName,
            description = null,
            isSystem = false,
            isActive = true,
            sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0) + SortOrderStep,
            createdAt = now,
            updatedAt = now,
        )
        return catalogRepository.insert(item)
    }

    private companion object {
        const val SortOrderStep = 10
    }
}

internal fun List<CatalogItem>.hasEquivalentName(
    cleanName: String,
    excludingId: CatalogItemId? = null,
): Boolean {
    val normalized = TechniqueNameNormalizer.normalizedKey(cleanName)
    return any { item ->
        item.id != excludingId &&
            TechniqueNameNormalizer.normalizedKey(TechniqueNameNormalizer.clean(item.displayName)) == normalized
    }
}
