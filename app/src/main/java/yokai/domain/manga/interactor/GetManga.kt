package yokai.domain.manga.interactor

import eu.kanade.tachiyomi.domain.manga.models.Manga
import yokai.domain.manga.MangaRepository

class GetManga(
    private val mangaRepository: MangaRepository,
) {
    suspend fun awaitAll() = mangaRepository.getMangaList()
    fun subscribeAll() = mangaRepository.getMangaListAsFlow()
    fun subscribeByUrlAndSource(url: String, source: Long) = mangaRepository.getMangaByUrlAndSourceAsFlow(url, source)

    suspend fun awaitByUrlAndSource(url: String, source: Long) = mangaRepository.getMangaByUrlAndSource(url, source)
    suspend fun awaitById(id: Long) = mangaRepository.getMangaById(id)
    suspend fun awaitFavorites() = mangaRepository.getFavorites()
    suspend fun awaitReadNotFavorites() = mangaRepository.getReadNotFavorites()
    suspend fun awaitDuplicateFavorite(
        title: String,
        source: Long,
    ) = mangaRepository.getDuplicateFavorite(title, source)

    suspend fun awaitDetails(id: Long) = mangaRepository.getDetails(id)

    /**
     * Fills in [Manga.details]. Needed before handing [manga] to its source: one that returns the same object with a
     * few changes would otherwise clear the stored details.
     */
    suspend fun loadDetails(manga: Manga) {
        if (manga.details == null) manga.details = manga.id?.let { awaitDetails(it) }
    }
}
