package yokai.domain.manga

interface ScanlatorPriorityRepository {
    suspend fun getScanlatorPriorityByMangaId(mangaId: Long): List<String>
    suspend fun setScanlatorPriority(mangaId: Long, scanlators: List<String>)
}
