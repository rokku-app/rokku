package yokai.domain.manga.interactor

import yokai.domain.manga.ScanlatorPriorityRepository

class SetScanlatorPriority(
    private val scanlatorPriorityRepository: ScanlatorPriorityRepository,
) {
    suspend fun await(mangaId: Long, scanlators: List<String>) {
        scanlatorPriorityRepository.setScanlatorPriority(mangaId, scanlators)
    }
}
