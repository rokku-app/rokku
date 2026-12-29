package eu.kanade.tachiyomi.ui.migration.manga.process

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import kotlinx.coroutines.CoroutineScope

/** @property migrationScope runs the searches of this manga, one that fails doesn't cancel the others */
@Immutable
data class MigratingManga(
    val manga: Manga,
    val source: Source,
    val migrationScope: CoroutineScope,
    val searchResult: SearchResult = SearchResult.Searching,
) {
    val id: Long = manga.id!!

    sealed interface SearchResult {
        data object Searching : SearchResult
        data object NotFound : SearchResult
        data class Success(val manga: Manga, val source: Source) : SearchResult
    }
}
