package eu.kanade.tachiyomi.ui.migration.manga.process

import androidx.compose.runtime.Immutable
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.EnhancedTrackService
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.smartsearch.SmartSearchEngine
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import eu.kanade.tachiyomi.ui.migration.manga.process.MigratingManga.SearchResult
import eu.kanade.tachiyomi.util.chapter.syncChaptersWithSource
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.data.manga.models.copyFrom
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.UpdateManga

class MigrationListPresenter(
    private val config: MigrationProcedureConfig,
) : BaseCoroutinePresenter<MigrationListController>() {

    private val getManga: GetManga by injectLazy()
    private val updateManga: UpdateManga by injectLazy()
    private val getChapter: GetChapter by injectLazy()
    private val preferences: PreferencesHelper by injectLazy()
    private val sourceManager: SourceManager by injectLazy()
    private val coverCache: CoverCache by injectLazy()
    private val customMangaManager: CustomMangaManager by injectLazy()

    private val enhancedServices by lazy {
        Injekt.get<TrackManager>().services.filterIsInstance<EnhancedTrackService>()
    }

    private val smartSearchEngine = SmartSearchEngine(presenterScope.coroutineContext, config.extraSearchParams)

    private val _state = MutableStateFlow(State(totalCount = config.mangaIds.size))
    val state = _state.asStateFlow()

    private val eventChannel = Channel<Event>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** Mangas migrated one by one from their menu. */
    private var manualMigrations = 0

    private val items
        get() = state.value.items

    override fun onCreate() {
        super.onCreate()
        // Sources can block their thread, which on Dispatchers.Default starves the rest of the app
        presenterScope.launchIO {
            val mangas = config.mangaIds.mapNotNull { id ->
                val manga = getManga.awaitById(id) ?: return@mapNotNull null
                MigratingManga(
                    manga = manga,
                    source = sourceManager.getOrStub(manga.source),
                    migrationScope = CoroutineScope(
                        SupervisorJob(presenterScope.coroutineContext.job) + Dispatchers.IO,
                    ),
                )
            }
            _state.update { it.copy(items = mangas, totalCount = mangas.size) }
            runMigrations(mangas)
        }
    }

    /** Sources picked to search in, in order of preference. */
    fun getMigrationSources(): List<CatalogueSource> {
        return preferences.migrationSources().get().split("/").mapNotNull {
            val id = it.toLongOrNull() ?: return@mapNotNull null
            sourceManager.get(id) as? CatalogueSource
        }
    }

    private suspend fun runMigrations(mangas: List<MigratingManga>) {
        val useSourceWithMost = preferences.useSourceWithMost().get()
        val sources = getMigrationSources()

        for (item in mangas) {
            if (!item.migrationScope.isActive) continue

            val validSources = if (sources.size == 1) sources else sources.filter { it.id != item.source.id }
            val result = try {
                item.migrationScope.async {
                    if (useSourceWithMost) {
                        searchSourceWithMost(item.manga, validSources)
                    } else {
                        searchFirstSource(item.manga, validSources)
                    }
                }.await()
            } catch (e: CancellationException) {
                // Skipped while it was being searched
                if (!presenterScope.isActive) throw e
                continue
            }

            if (result != null && result.thumbnail_url == null) {
                try {
                    getManga.loadDetails(result)
                    val newManga = sourceManager.getOrStub(result.source).getMangaUpdate(
                        manga = result,
                        chapters = emptyList(),
                        fetchDetails = true,
                        fetchChapters = false,
                    ).manga()
                    result.copyFrom(newManga)

                    updateManga.await(result.toMangaUpdate())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }

            setSearchResult(item.id, result.toSearchResult())
        }
    }

    private suspend fun searchSourceWithMost(manga: Manga, sources: List<CatalogueSource>): Manga? {
        val sourceSemaphore = Semaphore(3)
        return withIOContext {
            sources.map { source ->
                async source@{
                    sourceSemaphore.withPermit {
                        try {
                            val searchResult = smartSearchEngine.smartSearch(source, manga.title)
                                ?: return@source null
                            if (searchResult.url == manga.url && source.id == manga.source) return@source null

                            val localManga = smartSearchEngine.networkToLocalManga(searchResult, source.id)
                            val chapters = source.getMangaUpdate(
                                manga = localManga,
                                chapters = emptyList(),
                                fetchDetails = false,
                                fetchChapters = true,
                            ).chapters()
                            syncChaptersWithSource(chapters, localManga, source)
                            localManga to chapters.size
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }.mapNotNull { it.await() }.maxByOrNull { it.second }?.first
        }
    }

    private suspend fun searchFirstSource(manga: Manga, sources: List<CatalogueSource>): Manga? {
        return sources.firstNotNullOfOrNull { source ->
            try {
                val searchResult = smartSearchEngine.smartSearch(source, manga.title) ?: return@firstNotNullOfOrNull null
                val localManga = smartSearchEngine.networkToLocalManga(searchResult, source.id)
                val chapters: List<SChapter> = try {
                    source.getMangaUpdate(
                        manga = localManga,
                        chapters = emptyList(),
                        fetchDetails = false,
                        fetchChapters = true,
                    ).chapters()
                } catch (e: Exception) {
                    Logger.e(e) { "Something went wrong while trying to retrieve chapter list" }
                    emptyList()
                }
                withIOContext { syncChaptersWithSource(chapters, localManga, source) }
                localManga
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    private suspend fun Manga?.toSearchResult(): SearchResult {
        val manga = this?.id?.let { getManga.awaitById(it) } ?: return SearchResult.NotFound
        val source = sourceManager.get(manga.source) ?: return SearchResult.NotFound
        return SearchResult.Success(manga, source)
    }

    private fun setSearchResult(id: Long, result: SearchResult) {
        _state.update { state ->
            state.copy(items = state.items.map { if (it.id == id) it.copy(searchResult = result) else it })
        }
    }

    suspend fun getChapterInfo(manga: Manga): ChapterInfo {
        val chapters = getChapter.awaitAll(manga, false)
        return ChapterInfo(
            chapterCount = chapters.size,
            latestChapter = chapters.maxOfOrNull { it.chapter_number }?.takeIf { it > 0f },
        )
    }

    /** Replaces the match of the manga with [mangaId] by [manga], picked in a manual search. */
    fun useMangaForMigration(mangaId: Long, manga: Manga, source: Source) {
        val item = items.find { it.id == mangaId } ?: return
        val previousResult = item.searchResult
        setSearchResult(mangaId, SearchResult.Searching)
        presenterScope.launch {
            val result = item.migrationScope.async {
                val localManga = smartSearchEngine.networkToLocalManga(manga, source.id)
                try {
                    getManga.loadDetails(localManga)
                    val update = source.getMangaUpdate(
                        manga = localManga,
                        chapters = emptyList(),
                        fetchDetails = true,
                        fetchChapters = true,
                    )
                    try {
                        localManga.copyFrom(update.manga())
                        updateManga.await(localManga.toMangaUpdate())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Details sync is non-fatal; chapters may still migrate.
                    }
                    withIOContext { syncChaptersWithSource(update.chapters(), localManga, source) }
                    localManga
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }.await()

            if (result != null) {
                setSearchResult(mangaId, result.toSearchResult())
            } else {
                setSearchResult(mangaId, previousResult)
                eventChannel.send(Event.NoChaptersFound)
            }
        }
    }

    fun migrateMangas() = migrateMangas(replace = true)

    fun copyMangas() = migrateMangas(replace = false)

    // Outside the scope of this presenter so that leaving the app can't stop it halfway.
    private fun migrateMangas(replace: Boolean) {
        val batch = items
        // Counts the mangas migrated, not the ones gone through: those without a match are skipped.
        var migratedCount = 0
        _state.update { it.copy(dialog = Dialog.Progress(0, 0)) }
        launchUI {
            withIOContext {
                batch.forEach { item ->
                    if (migrate(item, replace)) migratedCount++
                    _state.update { it.copy(dialog = Dialog.Progress(migratedCount, batch.size)) }
                }
            }
            // Lets the final count be seen, a single manga would go from "0 / 0" straight to closed.
            delay(300)
            dismissDialog()
            val target = (batch.singleOrNull()?.searchResult as? SearchResult.Success)?.manga
            eventChannel.send(Event.Finished(target?.id?.let { getManga.awaitById(it) }))
        }
    }

    fun migrateNow(mangaId: Long, replace: Boolean) {
        val item = items.find { it.id == mangaId } ?: return
        manualMigrations++
        launchUI { if (withIOContext { migrate(item, replace) }) removeManga(mangaId) }
    }

    /** @return whether there was a match to migrate to */
    private suspend fun migrate(item: MigratingManga, replace: Boolean): Boolean {
        val target = (item.searchResult as? SearchResult.Success)?.manga?.id?.let { getManga.awaitById(it) }
            ?: return false
        val source = sourceManager.get(target.source) ?: return false
        migrateManga(
            flags = preferences.migrateFlags().get(),
            enhancedServices = enhancedServices,
            coverCache = coverCache,
            customMangaManager = customMangaManager,
            prevSource = sourceManager.get(item.manga.source),
            source = source,
            prevManga = item.manga,
            manga = target,
            replace = replace,
        )
        return true
    }

    fun removeManga(mangaId: Long) {
        val item = items.find { it.id == mangaId } ?: return
        item.migrationScope.cancel()
        _state.update { state ->
            val remaining = state.items.filter { it.id != mangaId }
            state.copy(items = remaining, totalCount = remaining.size)
        }
        // The config is what is left to migrate when the process is recreated
        config.mangaIds = config.mangaIds.filter { it != mangaId }
        if (items.isEmpty()) eventChannel.trySend(Event.NothingLeft(manualMigrations))
    }

    fun showMigrateDialog(copy: Boolean) {
        _state.update { state ->
            state.copy(
                dialog = Dialog.Migrate(
                    copy = copy,
                    totalCount = state.items.size,
                    skippedCount = state.items.count { it.searchResult == SearchResult.NotFound },
                ),
            )
        }
    }

    fun dismissDialog() {
        _state.update { it.copy(dialog = null) }
    }

    @Immutable
    data class ChapterInfo(val chapterCount: Int, val latestChapter: Float?)

    sealed interface Dialog {
        data class Migrate(val copy: Boolean, val totalCount: Int, val skippedCount: Int) : Dialog
        data class Progress(val current: Int, val total: Int) : Dialog
    }

    sealed interface Event {
        data object NoChaptersFound : Event

        /** Every manga was skipped or migrated one by one. */
        data class NothingLeft(val migratedCount: Int) : Event

        /** @property manga the new entry when there was a single one to migrate */
        data class Finished(val manga: Manga?) : Event
    }

    @Immutable
    data class State(
        val totalCount: Int,
        val items: List<MigratingManga> = emptyList(),
        val dialog: Dialog? = null,
    ) {
        val finishedCount = items.count { it.searchResult != SearchResult.Searching }
        val migrationComplete = finishedCount == items.size && items.any { it.searchResult is SearchResult.Success }
    }
}
