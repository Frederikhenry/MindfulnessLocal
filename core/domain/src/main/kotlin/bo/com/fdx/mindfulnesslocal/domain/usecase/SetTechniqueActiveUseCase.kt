package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId

class SetTechniqueActiveUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        id: CatalogItemId,
        isActive: Boolean,
    ): DataResult<CatalogItem> {
        val current = when (val result = catalogRepository.getById(id)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        if (current.category != CatalogCategory.TECHNIQUE) {
            return DataResult.Failure(invalidTechniqueName("setTechniqueActive", "Item is not a technique."))
        }
        if (current.isActive == isActive) {
            return DataResult.Success(current)
        }

        val updatedAt = timeProvider.now()
        return when (val result = catalogRepository.setActive(id, isActive, updatedAt)) {
            is DataResult.Failure -> result
            is DataResult.Success -> DataResult.Success(
                current.copy(isActive = isActive, updatedAt = updatedAt),
            )
        }
    }
}
