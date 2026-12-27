package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class EnsureDefaultObservationCatalogResult(
    val insertedCount: Int,
    val alreadyPresentCount: Int,
    val skippedNameCollisionCount: Int,
)

class EnsureDefaultObservationCatalogUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(): DataResult<EnsureDefaultObservationCatalogResult> {
        val existingByCategory = mutableMapOf<CatalogCategory, List<CatalogItem>>()
        for (category in ObservationCatalogDefaults.items.map { it.storageCategory }.distinct()) {
            existingByCategory[category] = when (val result = catalogRepository.listByCategory(category)) {
                is DataResult.Failure -> return result
                is DataResult.Success -> result.value
            }
        }

        var inserted = 0
        var alreadyPresent = 0
        var skippedNameCollision = 0
        val normalizedNames = existingByCategory
            .mapValues { (_, items) -> items.map { it.displayName.normalizedObservationName() }.toMutableSet() }
            .toMutableMap()

        for (spec in ObservationCatalogDefaults.items) {
            val existing = existingByCategory.getValue(spec.storageCategory)
            if (existing.any { it.canonicalKey == spec.canonicalKey }) {
                alreadyPresent += 1
                continue
            }
            val normalizedName = spec.displayName.normalizedObservationName()
            val namesInCategory = normalizedNames.getValue(spec.storageCategory)
            if (normalizedName in namesInCategory) {
                skippedNameCollision += 1
                continue
            }
            val now = timeProvider.now()
            val item = CatalogItem(
                id = CatalogItemId.new(),
                category = spec.storageCategory,
                canonicalKey = spec.canonicalKey,
                displayName = spec.displayName,
                description = null,
                isSystem = true,
                isActive = true,
                sortOrder = spec.sortOrder,
                createdAt = now,
                updatedAt = now,
            )
            when (val result = catalogRepository.insert(item)) {
                is DataResult.Failure -> return result
                is DataResult.Success -> {
                    inserted += 1
                    namesInCategory += normalizedName
                    existingByCategory[spec.storageCategory] = existingByCategory.getValue(spec.storageCategory) + result.value
                }
            }
        }

        return DataResult.Success(
            EnsureDefaultObservationCatalogResult(
                insertedCount = inserted,
                alreadyPresentCount = alreadyPresent,
                skippedNameCollisionCount = skippedNameCollision,
            ),
        )
    }
}

class ObserveObservationCatalogUseCase(
    private val catalogRepository: CatalogRepository,
) {
    operator fun invoke(): Flow<List<ObservationCatalogOption>> =
        combine(
            catalogRepository.observeCatalogItems(CatalogCategory.BODY_SENSATION),
            catalogRepository.observeCatalogItems(CatalogCategory.EMOTION),
            catalogRepository.observeCatalogItems(CatalogCategory.DISTRACTION),
            catalogRepository.observeCatalogItems(CatalogCategory.CONTEXT),
        ) { body, emotion, difficulty, context ->
            body + emotion + difficulty + context
        }.map { items ->
            items
                .asSequence()
                .filter { it.isActive }
                .mapNotNull { item ->
                    ObservationCatalogDefaults.conceptualCategoryFor(item.canonicalKey)?.let { category ->
                        ObservationCatalogOption(item = item, conceptualCategory = category)
                    }
                }
                .sortedWith(
                    compareBy<ObservationCatalogOption> { it.conceptualCategory.sortBase }
                        .thenBy { it.item.sortOrder }
                        .thenBy { it.item.displayName },
                )
                .toList()
        }
}

class CreateCustomObservationOptionUseCase(
    private val catalogRepository: CatalogRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        id: CatalogItemId,
        conceptualCategory: ObservationConceptualCategory,
        rawName: String,
    ): DataResult<CatalogItem> {
        val cleanName = rawName.cleanObservationName()
        if (cleanName.isBlank() || cleanName.length > MaxCustomObservationNameLength || rawName.any { it == '\n' || it == '\r' }) {
            return DataResult.Failure(invalidObservationCatalogData("createCustomObservationOption", "Invalid observation option name."))
        }

        val existing = when (val result = catalogRepository.listByCategory(conceptualCategory.storageCategory)) {
            is DataResult.Failure -> return result
            is DataResult.Success -> result.value
        }
        val normalizedName = cleanName.normalizedObservationName()
        if (existing.any { it.displayName.normalizedObservationName() == normalizedName }) {
            return DataResult.Failure(
                DataError.ConstraintViolation(
                    operation = "createCustomObservationOption",
                    entity = "CatalogItem",
                    technicalId = conceptualCategory.canonicalSegment,
                ),
            )
        }

        val now = timeProvider.now()
        val item = CatalogItem(
            id = id,
            category = conceptualCategory.storageCategory,
            canonicalKey = "user.observation.${conceptualCategory.canonicalSegment}.${id.value}",
            displayName = cleanName,
            description = null,
            isSystem = false,
            isActive = true,
            sortOrder = conceptualCategory.sortBase + 900,
            createdAt = now,
            updatedAt = now,
        )
        return catalogRepository.insert(item)
    }
}

internal const val MaxCustomObservationNameLength = 80

internal fun String.cleanObservationName(): String =
    trim().replace(Regex("\\s+"), " ")

internal fun String.normalizedObservationName(): String =
    cleanObservationName().lowercase(Locale.ROOT)

internal fun invalidObservationCatalogData(operation: String, message: String): DataError.InvalidData =
    DataError.InvalidData(
        operation = operation,
        entity = "CatalogItem",
        cause = IllegalArgumentException(message),
    )
