package bo.com.fdx.mindfulnesslocal.testing.fake

import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.model.Tag
import bo.com.fdx.mindfulnesslocal.model.TagId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeTagRepository(
    initialTags: List<Tag> = emptyList(),
) : TagRepository {
    val calls = mutableListOf<String>()
    private val operationErrors = mutableMapOf<String, DataError>()
    private val tags = initialTags.associateBy { it.id }.toMutableMap()
    private val tagsFlow = MutableStateFlow(tags.values.sortedBy { it.normalizedName })

    fun failWith(operation: String, error: DataError) {
        operationErrors[operation] = error
    }

    fun clearErrors() {
        operationErrors.clear()
    }

    override fun observeTags(): Flow<List<Tag>> {
        calls += "observeTags"
        return tagsFlow
    }

    override suspend fun getById(id: TagId): DataResult<Tag> {
        calls += "getById:${id.value}"
        return failureOr("getById") ?: tags[id]?.let { DataResult.Success(it) }
            ?: notFound("getById", "Tag", id.value)
    }

    override suspend fun findByNormalizedName(normalizedName: String): DataResult<Tag> {
        calls += "findByNormalizedName:$normalizedName"
        return failureOr("findByNormalizedName")
            ?: tags.values.firstOrNull { it.normalizedName == normalizedName }?.let { DataResult.Success(it) }
            ?: notFound("findByNormalizedName", "Tag", normalizedName)
    }

    override suspend fun insert(tag: Tag): DataResult<Tag> {
        calls += "insert:${tag.id.value}"
        failureOr("insert")?.let { return it }
        if (tags.values.any { it.normalizedName == tag.normalizedName }) {
            return DataResult.Failure(DataError.ConstraintViolation("insert", "Tag", tag.id.value))
        }
        tags[tag.id] = tag
        emit()
        return DataResult.Success(tag)
    }

    override suspend fun update(tag: Tag): DataResult<Tag> {
        calls += "update:${tag.id.value}"
        failureOr("update")?.let { return it }
        if (!tags.containsKey(tag.id)) return notFound("update", "Tag", tag.id.value)
        tags[tag.id] = tag
        emit()
        return DataResult.Success(tag)
    }

    private fun emit() {
        tagsFlow.value = tags.values.sortedBy { it.normalizedName }
    }

    private fun failureOr(operation: String): DataResult.Failure? =
        operationErrors[operation]?.let { DataResult.Failure(it) }
}
