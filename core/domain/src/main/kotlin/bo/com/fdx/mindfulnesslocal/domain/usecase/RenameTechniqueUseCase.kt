package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId

class RenameTechniqueUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        id: CatalogItemId,
        displayName: String,
    ): DataResult<CatalogItem> {
        val current = when (val result = catalogRepository.getById(id)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        if (current.category != CatalogCategory.TECHNIQUE) {
            return DataResult.Failure(invalidTechniqueName("renameTechnique", "Item is not a technique."))
        }

        val cleanName = TechniqueNameNormalizer.clean(displayName)
        val nameError = TechniqueNameNormalizer.validationError(displayName)
        if (nameError != null) {
            return DataResult.Failure(invalidTechniqueName("renameTechnique", "Invalid technique name."))
        }

        val existing = when (val result = catalogRepository.listByCategory(CatalogCategory.TECHNIQUE)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        if (existing.hasEquivalentName(cleanName, excludingId = id)) {
            return DataResult.Failure(duplicateTechniqueName("renameTechnique"))
        }
        if (cleanName == current.displayName) {
            return DataResult.Success(current)
        }

        return catalogRepository.update(
            current.copy(
                displayName = cleanName,
                updatedAt = timeProvider.now(),
            ),
        )
    }
}
