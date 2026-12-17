package yokai.data.manga

import yokai.data.DatabaseHandler
import yokai.domain.manga.ScanlatorPriorityRepository

class ScanlatorPriorityRepositoryImpl(private val handler: DatabaseHandler) : ScanlatorPriorityRepository {
    override suspend fun getScanlatorPriorityByMangaId(mangaId: Long): List<String> =
        handler.awaitList { scanlator_priorityQueries.getByMangaId(mangaId) }

    override suspend fun setScanlatorPriority(mangaId: Long, scanlators: List<String>) {
        handler.await(inTransaction = true) {
            scanlator_priorityQueries.deleteByMangaId(mangaId)
            scanlators.distinct().forEachIndexed { index, scanlator ->
                scanlator_priorityQueries.insert(mangaId, scanlator, index.toLong())
            }
        }
    }
}
