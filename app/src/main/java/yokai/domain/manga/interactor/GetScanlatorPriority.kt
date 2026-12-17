package yokai.domain.manga.interactor

import yokai.domain.manga.ScanlatorPriorityRepository

class GetScanlatorPriority(
    private val scanlatorPriorityRepository: ScanlatorPriorityRepository,
) {
    suspend fun await(mangaId: Long): List<String> =
        scanlatorPriorityRepository.getScanlatorPriorityByMangaId(mangaId)
}
