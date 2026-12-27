package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory

class ObserveAllTechniquesUseCase(
    private val catalogRepository: CatalogRepository,
) {
    operator fun invoke() = catalogRepository.observeCatalogItems(CatalogCategory.TECHNIQUE)
}
