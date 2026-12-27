package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem

data class EnsureDefaultTechniquesResult(
    val insertedCount: Int,
    val alreadyPresentCount: Int,
    val skippedNameCollisionCount: Int,
)

class EnsureDefaultTechniquesUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(): DataResult<EnsureDefaultTechniquesResult> {
        val existing = when (val result = catalogRepository.listByCategory(CatalogCategory.TECHNIQUE)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        val byCanonicalKey = existing.associateBy { it.canonicalKey }
        val normalizedNames = existing
            .map { TechniqueNameNormalizer.normalizedKey(TechniqueNameNormalizer.clean(it.displayName)) }
            .toMutableSet()
        var inserted = 0
        var alreadyPresent = 0
        var skippedNameCollision = 0

        for (spec in TechniqueCatalogDefaults.items) {
            if (byCanonicalKey.containsKey(spec.canonicalKey)) {
                alreadyPresent += 1
                continue
            }
            val normalizedName = TechniqueNameNormalizer.normalizedKey(spec.displayName)
            if (normalizedName in normalizedNames) {
                skippedNameCollision += 1
                continue
            }

            val now = timeProvider.now()
            val item = CatalogItem(
                id = spec.id,
                category = CatalogCategory.TECHNIQUE,
                canonicalKey = spec.canonicalKey,
                displayName = spec.displayName,
                description = null,
                isSystem = true,
                isActive = true,
                sortOrder = spec.sortOrder,
                createdAt = now,
                updatedAt = now,
            )
            when (val insert = catalogRepository.insert(item)) {
                is DataResult.Failure -> return insert
                is DataResult.Success -> {
                    inserted += 1
                    normalizedNames += normalizedName
                }
            }
        }

        return DataResult.Success(
            EnsureDefaultTechniquesResult(
                insertedCount = inserted,
                alreadyPresentCount = alreadyPresent,
                skippedNameCollisionCount = skippedNameCollision,
            ),
        )
    }
}

internal fun invalidTechniqueName(operation: String, message: String): DataError.InvalidData =
    DataError.InvalidData(
        operation = operation,
        entity = "CatalogItem",
        cause = IllegalArgumentException(message),
    )

internal fun duplicateTechniqueName(operation: String): DataError.ConstraintViolation =
    DataError.ConstraintViolation(
        operation = operation,
        entity = "CatalogItem",
    )
