package yokai.presentation.settings.screen.advanced

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.database.models.SourceIdMangaCount
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.util.system.launchIO
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.update
import uy.kohesive.injekt.injectLazy
import yokai.data.DatabaseHandler
import yokai.i18n.MR

class ClearDatabaseScreenModel : StateScreenModel<ClearDatabaseScreenModel.State>(State()) {

    private val handler: DatabaseHandler by injectLazy()
    private val sourceManager: SourceManager by injectLazy()

    init {
        screenModelScope.launchIO { loadSources() }
    }

    fun toggleSelection(sourceId: Long) = mutableState.update {
        it.copy(selection = if (sourceId in it.selection) it.selection - sourceId else it.selection + sourceId)
    }

    fun selectAll() = select { true }

    fun invertSelection() = mutableState.update { state ->
        state.copy(selection = state.sourceIds { it.source.id !in state.selection })
    }

    fun selectUninstalled() = select { it.isStub }

    private fun select(predicate: (SourceItem) -> Boolean) = mutableState.update {
        it.copy(selection = it.sourceIds(predicate))
    }

    fun sortBy(sort: Sort) = mutableState.update {
        it.copy(sort = sort, items = it.items?.sortedWith(sort.comparator)?.toImmutableList(), selection = emptySet())
    }

    fun removeMangaBySourceId(keepReadManga: Boolean) {
        val sourceIds = state.value.selection.toList()
        mutableState.update { it.copy(selection = emptySet()) }
        screenModelScope.launchIO {
            handler.await(true) {
                if (keepReadManga) {
                    mangasQueries.deleteNotInLibraryAndNotReadBySourceIds(sourceIds)
                } else {
                    mangasQueries.deleteNotInLibraryBySourceIds(sourceIds)
                }
                historyQueries.deleteAllUnread()
            }
            loadSources()
        }
    }

    private suspend fun loadSources() {
        val items = handler.awaitList { mangasQueries.getSourceIdsOfNotInLibrary(::SourceIdMangaCount) }
            .map { SourceItem(sourceManager.getOrStub(it.source), it.count) }
        mutableState.update { it.copy(items = items.sortedWith(it.sort.comparator).toImmutableList()) }
    }

    @Immutable
    data class SourceItem(val source: Source, val mangaCount: Long) {
        val isStub: Boolean get() = source is SourceManager.StubSource
    }

    enum class Sort(val titleRes: StringResource, val comparator: Comparator<SourceItem>) {
        ALPHA(MR.strings.alphabetically, compareBy { it.source.name }),
        MOST_ENTRIES(
            MR.strings.most_entries,
            compareByDescending<SourceItem> { it.mangaCount }.thenBy { it.source.name },
        ),
    }

    @Immutable
    data class State(
        val items: ImmutableList<SourceItem>? = null,
        val selection: Set<Long> = emptySet(),
        val sort: Sort = Sort.ALPHA,
    ) {
        val hasStubSources: Boolean get() = items?.any { it.isStub } == true

        internal fun sourceIds(predicate: (SourceItem) -> Boolean): Set<Long> =
            items.orEmpty().filter(predicate).mapTo(mutableSetOf()) { it.source.id }
    }
}
