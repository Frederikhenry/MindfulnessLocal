package bo.com.fdx.mindfulnesslocal.domain.usecase

import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository

class ObserveTagsUseCase(
    private val tagRepository: TagRepository,
) {
    operator fun invoke() = tagRepository.observeTags()
}
