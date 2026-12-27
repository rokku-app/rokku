package eu.kanade.tachiyomi.ui.source.globalsearch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.data.database.models.removeCover
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.ResolvableSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.source.online.UriType
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import eu.kanade.tachiyomi.util.system.launchIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.InsertManga
import yokai.domain.manga.interactor.UpdateManga
import java.util.Date
import java.util.Locale
import eu.kanade.tachiyomi.source.online.ResolvableSource as LegacyResolvableSource

/**
 * Presenter of [GlobalSearchController]
 * Function calls should be done from here. UI calls should be done from the controller.
 *
 * @param sourceManager manages the different sources.
 * @param preferences manages the preference calls.
 */
open class GlobalSearchPresenter(
    private val initialQuery: String? = "",
    private val initialExtensionFilter: String? = null,
    private val sourcesToUse: List<CatalogueSource>? = null,
    val sourceManager: SourceManager = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
    private val coverCache: CoverCache = Injekt.get(),
) : BaseCoroutinePresenter<GlobalSearchController>() {
    private val getManga: GetManga by injectLazy()
    private val insertManga: InsertManga by injectLazy()
    private val updateManga: UpdateManga by injectLazy()

    /** Enabled sources. */
    lateinit var sources: List<CatalogueSource>
        private set

    /** false for migration searches & extension intent searches */
    val sourceFilterEnabled: Boolean = sourcesToUse == null && initialExtensionFilter.isNullOrEmpty()

    private var fetchSourcesJob: Job? = null

    private var loadTime = hashMapOf<Long, Long>()

    var query = ""

    private val extensionManager: ExtensionManager by injectLazy()

    private var extensionFilter: String? = null

    private val _state = MutableStateFlow(
        State(
            sourceFilter = if (preferences.onlySearchPinned().get()) SourceFilter.PinnedOnly else SourceFilter.All,
            onlyShowHasResults = initialExtensionFilter.isNullOrEmpty() && preferences.onlySearchWithResults().get(),
            isLoadingExtension = initialExtensionFilter != null,
        ),
    )
    val state = _state.asStateFlow()

    private val openMangaChannel = Channel<Manga>(Channel.BUFFERED)

    /** Mangas to open in place of the search. */
    val openManga = openMangaChannel.receiveAsFlow()

    // Guards the results (and the `loadTime` map they are sorted by) below --
    // up to 5 sources can finish concurrently on searchDispatcher's threads, and
    // without this, two near-simultaneous completions can race: both read the same `items`
    // snapshot, and the second write silently discards the first source's result.
    private val itemsMutex = Mutex()

    private val semaphore = Semaphore(5)

    // Sources can block their thread. This has its own threads, so stuck ones don't use up the
    // ones of Dispatchers.Default or Dispatchers.IO, which the rest of the app needs
    private val searchDispatcher = Dispatchers.IO.limitedParallelism(5)

    override fun onCreate() {
        super.onCreate()

        val isFirstView = !::sources.isInitialized
        extensionFilter = initialExtensionFilter
        sources = getSourcesToQuery()

        // Perform a search with the initial query, unless it is a manga URL that trySearchMangaByUrl
        // can resolve directly (see its kdoc).
        val query = initialQuery.orEmpty()
        if (isFirstView && !trySearchMangaByUrl(query)) search(query)
    }

    fun setSourceFilter(filter: SourceFilter) {
        preferences.onlySearchPinned().set(filter == SourceFilter.PinnedOnly)
        _state.update { it.copy(sourceFilter = filter) }
        if (!sourceFilterEnabled) return
        sources = getSourcesToQuery()
        search(query, force = true)
    }

    fun toggleFilterResults() {
        val enabled = !state.value.onlyShowHasResults
        preferences.onlySearchWithResults().set(enabled)
        _state.update { it.copy(onlyShowHasResults = enabled) }
    }

    /** Follows the changes to [initialManga] in the database. */
    @Composable
    fun getManga(initialManga: Manga): androidx.compose.runtime.State<Manga> {
        // Mangas are equal when they have the same url and source, whatever else changed
        val manga = remember(initialManga) { mutableStateOf(initialManga, neverEqualPolicy()) }
        LaunchedEffect(initialManga) {
            getManga.subscribeByUrlAndSource(initialManga.url, initialManga.source)
                .filterNotNull()
                .collectLatest { manga.value = it }
        }
        return manga
    }

    /**
     * Returns a list of enabled sources ordered by language and name.
     *
     * @return list containing enabled sources.
     */
    protected open fun getEnabledSources(): List<CatalogueSource> {
        val languages = preferences.enabledLanguages().get()
        val hiddenCatalogues = preferences.hiddenSources().get()
        val pinnedCatalogues = preferences.pinnedCatalogues().get()

        val list = sourceManager.getCatalogueSources()
            .filter { it.lang in languages || it.id == LocalSource.ID }
            .filterNot { it.id.toString() in hiddenCatalogues }
            .sortedBy { "(${it.lang}) ${it.name}" }

        return if (sourceFilterEnabled && preferences.onlySearchPinned().get()) {
            list.filter { it.id.toString() in pinnedCatalogues }
        } else {
            list.sortedBy { it.id.toString() !in pinnedCatalogues }
        }
    }

    private fun getSourcesToQuery(): List<CatalogueSource> {
        if (sourcesToUse != null) return sourcesToUse
        val filter = extensionFilter
        val enabledSources = getEnabledSources()
        if (filter.isNullOrEmpty()) {
            return enabledSources
        }

        val languages = preferences.enabledLanguages().get()
        val filterSources = extensionManager.installedExtensionsFlow.value
            .filter { it.pkgName == filter }
            .flatMap { it.sources }
            .filterIsInstance<CatalogueSource>()

        val result = filterSources.filter { it in enabledSources }

        if (result.isEmpty()) {
            return enabledSources
        }

        return result
    }

    fun confirmDeletion(manga: Manga) {
        manga.removeCover(coverCache)
        val downloadManager: DownloadManager = Injekt.get()
        sourceManager.get(manga.source)?.let { source ->
            downloadManager.deleteManga(manga, source)
        }
    }

    /**
     * Initiates a search for manga per catalogue.
     *
     * @param query query on which to search.
     * @param force if true, re-runs the search even if [query] hasn't changed - used when the
     * set of [sources] to query changes instead, e.g. toggling the pinned/all sources filter.
     */
    fun search(
        query: String,
        force: Boolean = false,
    ) {
        // Return if there's nothing to do
        if (this.query == query && !force) return

        // Update query
        this.query = query

        fetchSourcesJob?.cancel()
        _state.update { state ->
            state.copy(searchQuery = query, items = sources.associateWith { SearchItemResult.Loading })
        }
        val pinnedSourceIds = preferences.pinnedCatalogues().get()

        fetchSourcesJob = presenterScope.launch(searchDispatcher) {
            sources.forEach { source ->
                launch {
                    semaphore.withPermit {
                        val mangas = try {
                            source.getSearchManga(1, query, source.getFilterList())
                        } catch (e: OutOfMemoryError) {
                            throw e
                        } catch (error: Throwable) {
                            MangasPage(emptyList(), false)
                        }
                            .mangas.take(10)
                            .mapNotNull { networkToLocalManga(it, source.id) }
                        // Cancelling the search ends the request above with an error, treated as no results
                        ensureActive()
                        fetchImages(mangas, source)
                        val checkDuplicates = preferences.showDuplicateInLibraryItems().get()
                        val result = SearchItemResult.Success(
                            result = mangas,
                            duplicateIds = mangas.filter {
                                checkDuplicates && !it.favorite &&
                                    getManga.awaitDuplicateFavorite(it.title, it.source) != null
                            }.mapNotNullTo(mutableSetOf()) { it.id },
                        )
                        itemsMutex.withLock {
                            ensureActive()
                            if (mangas.isNotEmpty() && !loadTime.containsKey(source.id)) {
                                loadTime[source.id] = Date().time
                            }
                            updateItem(source, result, pinnedSourceIds)
                        }
                    }
                }
            }
        }
    }

    private fun Map<CatalogueSource, SearchItemResult>.sorted(pinnedSourceIds: Set<String>) =
        toList().sortedWith(
            compareBy(
                // Bubble up sources that actually have results
                { (_, result) -> (result as? SearchItemResult.Success)?.isEmpty != false },
                // Same as initial sort, i.e. pinned first then alphabetically
                { (source) -> source.id.toString() !in pinnedSourceIds },
                { (source) -> loadTime[source.id] ?: 0L },
                { (source) -> "${source.name.lowercase(Locale.getDefault())} (${source.lang})" },
            ),
        ).toMap()

    private fun updateItem(source: CatalogueSource, result: SearchItemResult.Success, pinnedSourceIds: Set<String>) {
        if (initialExtensionFilter != null && state.value.items.size == 1 && result.result.size == 1) {
            openMangaChannel.trySend(result.result.first())
            return
        }
        _state.update {
            if (source !in it.items) return@update it
            val items = (it.items + (source to result)).sorted(pinnedSourceIds)
            it.copy(
                items = items,
                isLoadingExtension = it.isLoadingExtension && items.values.first() is SearchItemResult.Loading,
            )
        }
    }

    /**
     * Finds an installed [CatalogueSource] whose base URL is a prefix of [query], meaning the
     * pasted text is likely a manga URL for a source the user already has installed.
     *
     * Sources with the same base URL (e.g. one HttpSource extension registered per language, like
     * MangaDex) are disambiguated by preferring an English source, then any other of the user's
     * enabled sources -- otherwise chapters can come back empty for a language the manga doesn't
     * have translations in, even though the user has multiple languages enabled.
     *
     * @return the matching source, or null if none match.
     */
    private fun getUrlMatchingSource(query: String): CatalogueSource? {
        if (!query.startsWith("http://", true) && !query.startsWith("https://", true)) return null
        val matches = sourceManager.getCatalogueSources()
            .filterIsInstance<HttpSource>()
            .filter { query.startsWith(it.baseUrl, ignoreCase = true) }
        val enabledMatches = matches.filter { it in sources }
        return enabledMatches.firstOrNull { it.lang == "en" }
            ?: enabledMatches.firstOrNull()
            ?: matches.firstOrNull()
    }

    /**
     * Finds an installed [ResolvableSource] that recognizes [query] as a manga URL, letting the
     * source itself resolve it instead of assuming the URL path maps to `manga.url`.
     *
     * @return the matching source, or null if none recognize [query] as a manga URL.
     */
    private fun getResolvableMangaSource(query: String): CatalogueSource? {
        return sourceManager.getCatalogueSources().firstOrNull {
            when (it) {
                is ResolvableSource -> it.isResolvable(query)
                is LegacyResolvableSource -> it.getUriType(query) == UriType.Manga
                else -> false
            }
        }
    }

    private suspend fun resolveManga(source: CatalogueSource, query: String): SManga? = when (source) {
        is ResolvableSource -> (source.resolve(query) as? ResolvableSource.Resource.Manga)?.manga
        is LegacyResolvableSource -> source.getManga(query)
        else -> null
    }

    private var urlSearchJob: Job? = null
    private var urlSearchQuery: String? = null

    /**
     * If [query] is a manga URL matching an installed source, fetches that manga directly and
     * sends it to [openManga], skipping the per-source search entirely.
     *
     * Sources implementing [ResolvableSource] (extensions-lib 1.5+) resolve the URL themselves.
     * Otherwise, [query] is run through the matching source's own [CatalogueSource.getSearchManga]
     * as a normal search query -- many sources (MangaDex, Madara-based templates, etc.) detect
     * URL-shaped queries there and resolve straight to the matching manga. `manga.url` can't be
     * reliably derived by stripping the source's base URL off the pasted URL, since many sources
     * only store an id or slug there, so the app never constructs it itself.
     *
     * @return true if [query] matched an installed source and is being resolved.
     */
    fun trySearchMangaByUrl(query: String): Boolean {
        // This exact query is being (or was already) resolved, a second resolution could navigate again
        if (query.isNotEmpty() && query == urlSearchQuery) return true

        val resolvableSource = getResolvableMangaSource(query)
        val urlMatchingSource = if (resolvableSource == null) getUrlMatchingSource(query) else null
        if (resolvableSource == null && urlMatchingSource == null) return false

        this.query = query
        urlSearchQuery = query
        _state.update { it.copy(searchQuery = query, isResolvingUrl = true) }
        urlSearchJob = presenterScope.launchIO {
            try {
                val (source, sManga) = if (resolvableSource != null) {
                    val resolvedManga = resolveManga(resolvableSource, query) ?: run {
                        onUrlSearchFailed(query)
                        return@launchIO
                    }
                    resolvableSource to resolvedManga
                } else {
                    val source = urlMatchingSource!!
                    val results = source.getSearchManga(1, query, source.getFilterList()).mangas
                    val resolvedManga = results.singleOrNull() ?: run {
                        onUrlSearchFailed(query)
                        return@launchIO
                    }
                    source to resolvedManga
                }
                val manga = networkToLocalManga(sManga, source.id) ?: return@launchIO
                // Leave manga.initialized as-is (don't fetch details/chapters here) -- same as
                // the normal single-result-search shortcut below, so MangaDetailsController's own
                // presenter does the full fetch (including chapters) when it opens.
                openMangaChannel.send(manga)
            } catch (e: OutOfMemoryError) {
                throw e
            } catch (e: Throwable) {
                onUrlSearchFailed(query)
            }
        }
        return true
    }

    private fun onUrlSearchFailed(query: String) {
        _state.update { it.copy(isResolvingUrl = false) }
        // trySearchMangaByUrl already set the query, so search() would take it as nothing to do
        search(query, force = true)
    }

    /** Fetches the details of the mangas that came without a cover. */
    private fun fetchImages(mangas: List<Manga>, source: Source) {
        mangas
            .filter { it.thumbnail_url == null && !it.initialized }
            .forEach {
                presenterScope.launchIO {
                    try {
                        getMangaDetails(it, source)
                    } catch (e: OutOfMemoryError) {
                        throw e
                    } catch (e: Throwable) {
                        Logger.w(e) { "Failed to get the cover of ${it.title}" }
                    }
                }
            }
    }

    /**
     * Initializes the given manga.
     *
     * @param manga the manga to initialize.
     */
    private suspend fun getMangaDetails(manga: Manga, source: Source) {
        getManga.loadDetails(manga)
        val networkManga = source.getMangaUpdate(
            manga.copy(),
            chapters = emptyList(),
            fetchDetails = true,
            fetchChapters = false,
        ).manga()
        manga.copyFrom(networkManga)
        manga.initialized = true
        updateManga.await(manga.toMangaUpdate())
    }

    /**
     * Returns a manga from the database for the given manga from network. It creates a new entry
     * if the manga is not yet in the database.
     *
     * @param sManga the manga from the source.
     * @return a manga from the database.
     */
    protected open suspend fun networkToLocalManga(sManga: SManga, sourceId: Long): Manga? {
        var localManga = getManga.awaitByUrlAndSource(sManga.url, sourceId)
        if (localManga == null) {
            val newManga =
                try {
                    Manga.create(sManga.url, sManga.title, sourceId)
                } catch (_: UninitializedPropertyAccessException) {
                    return null
                }
            newManga.copyFrom(sManga)
            newManga.id = insertManga.await(newManga)
            localManga = newManga
        } else if (!localManga.favorite) {
            // if the manga isn't a favorite, set its display title from source
            // if it later becomes a favorite, updated title will go to db
            localManga.title =
                try {
                    sManga.title
                } catch (_: UninitializedPropertyAccessException) {
                    return localManga
                }
        }
        return localManga
    }

    @Immutable
    data class State(
        val searchQuery: String = "",
        val sourceFilter: SourceFilter = SourceFilter.All,
        val onlyShowHasResults: Boolean = false,
        val items: Map<CatalogueSource, SearchItemResult> = emptyMap(),
        val isResolvingUrl: Boolean = false,
        val isLoadingExtension: Boolean = false,
    ) {
        val filteredItems = items.filter { (_, result) -> result.isVisible(onlyShowHasResults) }
        val isLoading = items.any { (_, result) -> result is SearchItemResult.Loading }
    }
}

enum class SourceFilter {
    All,
    PinnedOnly,
}

sealed interface SearchItemResult {
    data object Loading : SearchItemResult

    data class Success(
        val result: List<Manga>,
        val duplicateIds: Set<Long> = emptySet(),
    ) : SearchItemResult {
        val isEmpty: Boolean
            get() = result.isEmpty()
    }

    fun isVisible(onlyShowHasResults: Boolean): Boolean =
        !onlyShowHasResults || (this is Success && !isEmpty)
}
