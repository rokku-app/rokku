package eu.kanade.tachiyomi.ui.migration.manga.design

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.nameBasedOnEnabledLanguages
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class PreMigrationPresenter(
    private val sourceManager: SourceManager = Injekt.get(),
    private val extensionManager: ExtensionManager = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
) : BaseCoroutinePresenter<PreMigrationController>() {

    private val _state = MutableStateFlow(State(getEnabledSources()))
    val state = _state.asStateFlow()

    private fun updateSources(action: (List<MigrationSource>) -> List<MigrationSource>) {
        _state.update { it.copy(sources = action(it.sources)) }
    }

    /** Enabled sources, the ones selected in the last migration first and in the same order. */
    private fun getEnabledSources(): List<MigrationSource> {
        val languages = preferences.enabledLanguages().get()
        val sourcesSaved = preferences.migrationSources().get().split("/")
        val (selected, others) = sourceManager.getCatalogueSources()
            .filterIsInstance<HttpSource>()
            .filter { it.lang in languages }
            .sortedBy { "(${it.lang}) ${it.name}" }
            .map {
                MigrationSource(
                    source = it,
                    name = it.nameBasedOnEnabledLanguages(languages, extensionManager),
                    isSelected = isEnabled(it.id.toString()),
                )
            }
            .partition { it.isSelected }

        return selected.sortedBy { sourcesSaved.indexOf(it.id.toString()) } + others
    }

    private fun isEnabled(id: String): Boolean {
        val sourcesSaved = preferences.migrationSources().get()
        return if (sourcesSaved.isEmpty()) {
            id !in preferences.hiddenSources().get()
        } else {
            id in sourcesSaved.split("/")
        }
    }

    fun toggleSelection(id: Long) {
        updateSources { sources ->
            sources.map { if (it.id == id) it.copy(isSelected = !it.isSelected) else it }
        }
    }

    fun toggleSelection(config: SelectionConfig) {
        val hiddenSources = preferences.hiddenSources().get()
        val pinnedSources = preferences.pinnedCatalogues().get()
        updateSources { sources ->
            val updated = sources.map {
                val id = it.id.toString()
                it.copy(
                    isSelected = when (config) {
                        SelectionConfig.All -> true
                        SelectionConfig.None -> false
                        SelectionConfig.Pinned -> id in pinnedSources
                        SelectionConfig.Enabled -> id !in hiddenSources
                    },
                )
            }
            when (config) {
                SelectionConfig.All, SelectionConfig.None -> updated

                SelectionConfig.Pinned, SelectionConfig.Enabled ->
                    updated.sortedWith(compareBy({ !it.isSelected }, { it.source.name }))
            }
        }
    }

    fun orderSource(id: Long, step: Int) {
        updateSources { sources ->
            val from = sources.indexOfFirst { it.id == id }
            sources.toMutableList().apply { add(from + step, removeAt(from)) }
        }
    }

    fun saveSources() {
        preferences.migrationSources()
            .set(state.value.sources.filter { it.isSelected }.joinToString("/") { it.id.toString() })
    }

    @Immutable
    data class State(val sources: List<MigrationSource>)

    enum class SelectionConfig {
        All,
        None,
        Pinned,
        Enabled,
    }
}

data class MigrationSource(
    val source: HttpSource,
    val name: String,
    val isSelected: Boolean,
) {
    val id = source.id
}
