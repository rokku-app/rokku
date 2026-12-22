package yokai.data.manga

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.MangaCategory
import eu.kanade.tachiyomi.data.database.models.mapper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import yokai.data.Database
import yokai.data.DatabaseHandler
import yokai.data.key
import yokai.data.memoAdapter
import yokai.data.trackersFromKeys
import yokai.data.updateStrategyAdapter
import yokai.domain.manga.MangaRepository
import yokai.domain.manga.models.MangaDetails
import yokai.domain.manga.models.MangaUpdate

class MangaRepositoryImpl(private val handler: DatabaseHandler) : MangaRepository {
    override suspend fun getMangaList(): List<Manga> =
        handler.awaitList { mangasQueries.findAll(Manga::mapper) }

    override suspend fun getMangaByUrlAndSource(url: String, source: Long): Manga? =
        handler.awaitFirstOrNull { mangasQueries.findByUrlAndSource(url, source, Manga::mapper) }

    override suspend fun getMangaById(id: Long): Manga? =
        handler.awaitOneOrNull { mangasQueries.findById(id, Manga::mapper) }

    override suspend fun getFavorites(): List<Manga> =
        handler.awaitList { mangasQueries.findFavorites(Manga::mapper) }

    override suspend fun getReadNotFavorites(): List<Manga> =
        handler.awaitList { mangasQueries.findReadNotFavorites(Manga::mapper) }

    override fun getMangaListAsFlow(): Flow<List<Manga>> =
        handler.subscribeToList { mangasQueries.findAll(Manga::mapper) }

    override fun getMangaByUrlAndSourceAsFlow(url: String, source: Long): Flow<Manga?> =
        handler.subscribeToFirstOrNull { mangasQueries.findByUrlAndSource(url, source, Manga::mapper) }

    override suspend fun getLibraryManga(): List<LibraryManga> =
        handler.awaitList { library_viewQueries.findAll(LibraryManga::mapper) }

    // Uses findAllAsFlow which excludes description to avoid CursorWindow overflow
    // (2MB limit) when the flow re-emits frequently due to background downloads.
    override fun getLibraryMangaAsFlow(): Flow<List<LibraryManga>> =
        handler.subscribeToList { library_viewQueries.findAllAsFlow(LibraryManga::flowMapper) }

    override suspend fun getDuplicateFavorite(title: String, source: Long): Manga? =
        handler.awaitFirstOrNull { mangasQueries.findDuplicateFavorite(title.lowercase(), source, Manga::mapper) }

    override suspend fun getDetails(mangaId: Long): MangaDetails? =
        handler.awaitOneOrNull { manga_detailsQueries.getByMangaId(mangaId, ::mapDetails) }

    override suspend fun update(update: MangaUpdate): Boolean {
        return try {
            partialUpdate(update)
            true
        } catch (e: Exception) {
            Logger.e(e) { "Failed to update manga with id '${update.id}'" }
            false
        }
    }

    override suspend fun updateAll(updates: List<MangaUpdate>): Boolean {
        return try {
            partialUpdate(*updates.toTypedArray())
            true
        } catch (e: Exception) {
            Logger.e(e) { "Failed to bulk update manga" }
            false
        }
    }

    private suspend fun partialUpdate(vararg updates: MangaUpdate) {
        handler.await(inTransaction = true) {
            updates.forEach { update ->
                mangasQueries.update(
                    source = update.source,
                    url = update.url,
                    artist = update.artist,
                    author = update.author,
                    description = update.description,
                    genre = update.genres?.joinToString(),
                    title = update.title,
                    status = update.status?.toLong(),
                    thumbnailUrl = update.thumbnailUrl,
                    favorite = update.favorite,
                    lastUpdate = update.lastUpdate,
                    initialized = update.initialized,
                    viewer = update.viewerFlags?.toLong(),
                    hideTitle = update.hideTitle,
                    chapterFlags = update.chapterFlags?.toLong(),
                    dateAdded = update.dateAdded,
                    updateStrategy = update.updateStrategy?.let(updateStrategyAdapter::encode),
                    coverLastModified = update.coverLastModified,
                    memo = update.memo?.let(memoAdapter::encode),
                    fetchInterval = update.fetchInterval?.toLong(),
                    nextUpdate = update.nextUpdate,
                    mangaId = update.id,
                )
                update.details?.let { saveDetails(update.id, it) }
            }
        }
    }

    override suspend fun insert(manga: Manga) =
        handler.awaitOneOrNullExecutable(inTransaction = true) {
            mangasQueries.insert(
                source = manga.source,
                url = manga.url,
                artist = manga.artist,
                author = manga.author,
                description = manga.description,
                genre = manga.genre,
                title = manga.title,
                status = manga.status.toLong(),
                thumbnailUrl = manga.thumbnail_url,
                favorite = manga.favorite,
                lastUpdate = manga.last_update,
                initialized = manga.initialized,
                viewer = manga.viewer_flags.toLong(),
                hideTitle = manga.hide_title,
                chapterFlags = manga.chapter_flags.toLong(),
                dateAdded = manga.date_added,
                updateStrategy = manga.update_strategy.let(updateStrategyAdapter::encode),
                coverLastModified = manga.cover_last_modified,
                memo = memoAdapter.encode(manga.memo),
                fetchInterval = manga.fetch_interval.toLong(),
                nextUpdate = manga.next_update,
            )
            manga.details?.takeIf { it != MangaDetails.EMPTY }?.let {
                saveDetails(mangasQueries.selectLastInsertedRowId().executeAsOne(), it)
            }
            // The details' own insert doesn't change this: their primary key is the manga's id
            mangasQueries.selectLastInsertedRowId()
        }

    private fun Database.saveDetails(mangaId: Long, details: MangaDetails) {
        val saved = manga_detailsQueries.getByMangaId(mangaId, ::mapDetails).executeAsOneOrNull()
        if (details == (saved ?: MangaDetails.EMPTY)) return
        manga_detailsQueries.upsert(
            mangaId = mangaId,
            altTitles = Json.encodeToString(details.altTitles),
            language = details.language,
            originalLanguage = details.originalLanguage,
            contentRating = details.contentRating?.ordinal?.toLong(),
            score = details.rating?.score?.toLong(),
            votes = details.rating?.votes?.toLong(),
            readingMode = details.readingMode?.ordinal?.toLong(),
            externalLinks = Json.encodeToString(details.externalLinks),
            extraInfo = Json.encodeToString(details.extraInfo),
            trackers = Json.encodeToString(details.trackers.mapKeys { it.key.key }),
            views = details.stats.views,
            likes = details.stats.likes,
            followers = details.stats.followers,
        )
    }

    @Suppress("UNUSED_PARAMETER")
    private fun mapDetails(
        mangaId: Long,
        altTitles: String,
        language: String?,
        originalLanguage: String?,
        contentRating: Long?,
        score: Long?,
        votes: Long?,
        readingMode: Long?,
        externalLinks: String,
        extraInfo: String,
        trackers: String,
        views: Long?,
        likes: Long?,
        followers: Long?,
    ) = MangaDetails(
        altTitles = Json.decodeFromString(altTitles),
        language = language,
        originalLanguage = originalLanguage,
        contentRating = contentRating?.let { SManga.ContentRating.entries.getOrNull(it.toInt()) },
        rating = score?.let { SManga.Rating(it.toInt(), votes?.toInt()) },
        readingMode = readingMode?.let { SManga.ReadingMode.entries.getOrNull(it.toInt()) },
        externalLinks = Json.decodeFromString(externalLinks),
        extraInfo = Json.decodeFromString(extraInfo),
        trackers = trackersFromKeys(Json.decodeFromString(trackers)),
        stats = SManga.Stats(views, likes, followers),
    )

    override suspend fun setCategories(mangaId: Long, categoryIds: List<Long>) =
        handler.await(inTransaction = true) {
            mangas_categoriesQueries.delete(mangaId)
            categoryIds.forEach { id ->
                mangas_categoriesQueries.insert(mangaId, id)
            }
        }

    override suspend fun setMultipleMangaCategories(mangaIds: List<Long>, mangaCategories: List<MangaCategory>) =
        handler.await(inTransaction = true) {
            mangas_categoriesQueries.deleteBulk(mangaIds)
            mangaCategories.forEach {
                mangas_categoriesQueries.insert(it.manga_id, it.category_id.toLong())
            }
        }
}
