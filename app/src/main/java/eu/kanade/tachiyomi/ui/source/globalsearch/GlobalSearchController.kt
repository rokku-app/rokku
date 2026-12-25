package eu.kanade.tachiyomi.ui.source.globalsearch

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.google.android.material.snackbar.Snackbar
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.main.SearchActivity
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.ui.source.browse.BrowseSourceController
import eu.kanade.tachiyomi.ui.source.searchhistory.addToSearchHistory
import eu.kanade.tachiyomi.util.addOrRemoveToFavorites
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.extensionIntentForText
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.browse.GlobalSearchScreen

/**
 * This controller shows and manages the different search result in global search.
 * This controller should only handle UI actions, IO actions should be done by [GlobalSearchPresenter]
 */
open class GlobalSearchController(
    protected val initialQuery: String? = null,
    private val extensionFilter: String? = null,
    bundle: Bundle? = null,
) : BaseComposeController(bundle) {

    private val preferences: PreferencesHelper by injectLazy()

    // All of these outlive the view, which is gone while a manga opened from here is on screen.
    protected open val presenter = GlobalSearchPresenter(initialQuery, extensionFilter)
    private val listState = LazyListState()
    private val rowStates = mutableMapOf<Long, LazyListState>()

    /** Snackbar of the last change to the library. */
    private var snack: Snackbar? = null

    protected open val supportsSearchHistory: Boolean = true
    protected open val fromSourceId: Long? = null
    protected open val canOpenSources: Boolean = extensionFilter == null

    override fun onViewCreated(view: View) {
        super.onViewCreated(view)
        presenter.onCreate()
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    @Composable
    override fun ScreenContent() {
        val state by presenter.state.collectAsState()
        LaunchedEffect(Unit) {
            presenter.openManga.collect { router.replaceTopController(mangaDetails(it).withFadeTransaction()) }
        }
        GlobalSearchScreen(
            state = state,
            listState = listState,
            getRowState = { source -> rowStates.getOrPut(source.id) { LazyListState() } },
            navigateUp = LocalBackPress.currentOrThrow,
            onSearch = { query, saveToHistory ->
                if (saveToHistory && supportsSearchHistory) preferences.addToSearchHistory(query)
                rowStates.clear()
                search(query)
            },
            // The filters don't apply to a search in a single extension
            hideFilters = !extensionFilter.isNullOrEmpty(),
            hideSourceFilter = !presenter.sourceFilterEnabled,
            onChangeSearchFilter = presenter::setSourceFilter,
            onToggleResults = presenter::toggleFilterResults,
            getManga = { presenter.getManga(it) },
            onClickSource = if (canOpenSources) ::openSource else null,
            onClickItem = ::onMangaClick,
            onLongClickItem = ::onMangaLongClick,
            supportsSearchHistory = supportsSearchHistory,
            fromSourceId = fromSourceId,
        )
    }

    protected open fun search(query: String) {
        // If the query is a manga URL from an already-installed source, open it directly
        // instead of running a full search across every enabled source.
        if (presenter.trySearchMangaByUrl(query)) return
        // Otherwise, try to hand the URL off to the extension's own deep link
        applicationContext?.extensionIntentForText(query)?.let(::safeStartActivity)
        presenter.search(query)
    }

    private fun openSource(source: CatalogueSource) {
        preferences.lastUsedCatalogueSource().set(source.id)
        router.pushController(BrowseSourceController(source, presenter.query).withFadeTransaction())
    }

    /** Called when manga in global search is clicked, opens manga. */
    protected open fun onMangaClick(manga: Manga) = openManga(manga)

    protected fun openManga(manga: Manga) {
        router.pushController(mangaDetails(manga).withFadeTransaction())
    }

    private fun mangaDetails(manga: Manga) =
        MangaDetailsController(manga, true, shouldLockIfNeeded = activity is SearchActivity)

    /** Called when manga in global search is long clicked, adds it to the library or removes it from there. */
    protected open fun onMangaLongClick(manga: Manga) {
        val view = view ?: return
        val activity = activity ?: return
        viewScope.launchIO {
            withUIContext { snack?.dismiss() }
            snack = manga.addOrRemoveToFavorites(
                preferences,
                view,
                activity,
                presenter.sourceManager,
                this@GlobalSearchController,
                onMangaAdded = { snack = view.snack(MR.strings.added_to_library) },
                onMangaMoved = {},
                onMangaDeleted = { presenter.confirmDeletion(manga) },
                scope = viewScope,
            )
            if (snack?.duration == Snackbar.LENGTH_INDEFINITE) {
                withUIContext {
                    (activity as? MainActivity)?.setUndoSnackBar(snack)
                }
            }
        }
    }

    /**
     * Start activity in a safe way: post to view and use activity context.
     */
    private fun safeStartActivity(intent: Intent) {
        val activity = activity ?: return

        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                activity.applicationContext.startActivity(intent)
            } catch (_: Exception) {}
        }
    }
}
