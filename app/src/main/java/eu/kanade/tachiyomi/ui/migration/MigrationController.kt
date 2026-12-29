package eu.kanade.tachiyomi.ui.migration

import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.data.preference.PreferenceValues
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.migration.manga.design.PreMigrationController
import eu.kanade.tachiyomi.util.system.launchUI
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.manga.interactor.GetManga
import yokai.presentation.browse.MigrateMangaScreen
import yokai.presentation.browse.MigrateSourceScreen

class MigrationController :
    BaseComposeController(),
    BaseMigrationInterface {

    private val presenter = MigrationPresenter()

    // All of these outlive the view, which is gone while a migration started from here is on screen.
    private var sources by mutableStateOf<List<SourceItem>?>(null)
    private var selectedSource by mutableStateOf<SelectedSource?>(null)
    private var sorting by mutableStateOf(PreferenceValues.MigrationSourceOrder.fromPreference(presenter.preferences))
    private val sourceListState = LazyListState()

    override fun onViewCreated(view: View) {
        super.onViewCreated(view)
        presenter.attachView(this)
        presenter.onCreate()
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    @Composable
    override fun ScreenContent() {
        val selectedSource = selectedSource
        if (selectedSource != null) {
            MigrateMangaScreen(
                title = selectedSource.name,
                mangas = selectedSource.mangas,
                listState = selectedSource.listState,
                sorting = sorting,
                onChangeSorting = ::changeSorting,
                onClickItem = { startMigration(listOf(it.manga.id!!)) },
            )
        } else {
            MigrateSourceScreen(
                sources = sources,
                listState = sourceListState,
                sorting = sorting,
                onChangeSorting = ::changeSorting,
                onClickItem = presenter::setSelectedSource,
                onClickAll = ::migrateAll,
            )
        }
    }

    override fun canStillGoBack(): Boolean = selectedSource != null

    override fun handleBack(): Boolean {
        return if (selectedSource != null) {
            presenter.deselectSource()
            true
        } else {
            super.handleBack()
        }
    }

    private fun changeSorting(order: PreferenceValues.MigrationSourceOrder) {
        sorting = order
        presenter.preferences.migrationSourceOrder().set(order.value)
        presenter.refreshMigrations()
    }

    private fun migrateAll(source: Source) {
        launchUI {
            val mangas = Injekt.get<GetManga>().awaitFavorites()
            startMigration(mangas.filter { it.source == source.id }.map { it.id!! })
        }
    }

    private fun startMigration(mangaIds: List<Long>) {
        PreMigrationController.navigateToMigration(
            Injekt.get<PreferencesHelper>().skipPreMigration().get(),
            router,
            mangaIds,
        )
    }

    override fun setMigrationManga(title: String, manga: List<MangaItem>?) {
        val listState = selectedSource?.listState ?: LazyListState()
        selectedSource = SelectedSource(title, manga.orEmpty(), listState)
    }

    override fun setMigrationSources(sources: List<SourceItem>) {
        this.sources = sources
        selectedSource = null
    }

    private class SelectedSource(val name: String, val mangas: List<MangaItem>, val listState: LazyListState)
}
