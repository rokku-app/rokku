package eu.kanade.tachiyomi.ui.migration.manga.process

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.animation.doOnEnd
import androidx.core.view.isVisible
import com.bluelinelabs.conductor.changehandler.FadeChangeHandler
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.main.BottomNavBarInterface
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.ui.migration.SearchController
import eu.kanade.tachiyomi.ui.migration.manga.design.PreMigrationController
import eu.kanade.tachiyomi.util.lang.toNormalized
import eu.kanade.tachiyomi.util.system.getParcelableCompat
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.activityBinding
import eu.kanade.tachiyomi.util.view.isControllerVisible
import eu.kanade.tachiyomi.util.view.setNegativeButton
import eu.kanade.tachiyomi.util.view.setPositiveButton
import eu.kanade.tachiyomi.util.view.setTitle
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import yokai.i18n.MR
import yokai.presentation.migration.MigrationListScreen
import yokai.util.lang.getString
import android.R as AR

class MigrationListController(bundle: Bundle? = null) :
    BaseComposeController(bundle),
    BottomNavBarInterface {

    // Both outlive the view, which is gone while a manga or a manual search opened from here is on screen.
    private val presenter = MigrationListPresenter(
        args.getParcelableCompat(CONFIG_EXTRA, MigrationProcedureConfig::class.java)
            ?: MigrationProcedureConfig(emptyList(), null),
    ).also { it.onCreate() }
    private val listState = LazyListState()

    /** The manga a manual search is open for. */
    private var selectedMangaId: Long? = null

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    @Composable
    override fun ScreenContent() {
        val state by presenter.state.collectAsState()
        LaunchedEffect(Unit) { presenter.events.collect(::onEvent) }
        MigrationListScreen(
            state = state,
            listState = listState,
            getChapterInfo = presenter::getChapterInfo,
            onItemClick = { router.pushController(MangaDetailsController(it, true).withFadeTransaction()) },
            onSearchManually = ::searchManually,
            onSkip = { presenter.removeManga(it.id) },
            onMigrate = { presenter.migrateNow(it.id, replace = true) },
            onCopy = { presenter.migrateNow(it.id, replace = false) },
            openMigrationDialog = presenter::showMigrateDialog,
            onDismissDialog = presenter::dismissDialog,
            onMigrateAll = presenter::migrateMangas,
            onCopyAll = presenter::copyMangas,
        )
    }

    private fun onEvent(event: MigrationListPresenter.Event) {
        val activity = activity ?: return
        when (event) {
            MigrationListPresenter.Event.NoChaptersFound ->
                activity.toast(MR.strings.no_chapters_found_for_migration, Toast.LENGTH_LONG)

            is MigrationListPresenter.Event.NothingLeft -> {
                activity.toast(
                    activity.getString(MR.plurals.manga_migrated, event.migratedCount, event.migratedCount),
                )
                router.popCurrentController()
            }

            is MigrationListPresenter.Event.Finished -> navigateOut(event.manga)
        }
    }

    private fun navigateOut(manga: Manga?) {
        val hasDetails = router.backstack.any { it.controller is MangaDetailsController }
        if (manga == null || !hasDetails) {
            router.popCurrentController()
            return
        }
        val newStack = router.backstack.filter {
            it.controller !is MangaDetailsController &&
                it.controller !is MigrationListController &&
                it.controller !is PreMigrationController
        } + MangaDetailsController(manga).withFadeTransaction()
        router.setBackstack(newStack, FadeChangeHandler())
    }

    private fun searchManually(item: MigratingManga) {
        selectedMangaId = item.id
        // Keep the manga's own source in the list: if the migration match is broken
        // (e.g. wrong entry, dead link), the user can search it again against the
        // original source to refresh it in place, instead of having to migrate away
        // to another source and back.
        val manga = item.manga
        manga.title = manga.title.toNormalized()
        val searchController = SearchController(manga, presenter.getMigrationSources())
        searchController.targetController = this
        router.pushController(searchController.withFadeTransaction())
    }

    fun useMangaForMigration(manga: Manga, source: Source) {
        presenter.useMangaForMigration(selectedMangaId ?: return, manga, source)
    }

    override fun handleBack(): Boolean {
        view?.let(::resetBackProgress)
        showExitDialog { router.popCurrentController() }
        return true
    }

    /** Puts the view back in place after the back gesture that opened the dialog moved it. */
    private fun resetBackProgress(view: View) {
        if (view.x == 0f && view.alpha == 1f) return
        val animatorSet = AnimatorSet()
        animatorSet.play(ObjectAnimator.ofFloat(view, View.ALPHA, view.alpha, 1f))
        val tA = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, view.translationX, 0f)
        tA.addUpdateListener {
            activityBinding?.backShadow?.let { backShadow ->
                backShadow.x = view.x - backShadow.width
            }
        }
        animatorSet.duration = 150
        animatorSet.doOnEnd {
            activityBinding?.backShadow?.alpha = 0.25f
            activityBinding?.backShadow?.isVisible = false
        }
        animatorSet.play(tA)
        animatorSet.start()
    }

    override fun canChangeTabs(block: () -> Unit): Boolean {
        showExitDialog(block)
        return false
    }

    // Not a Compose dialog because changing tabs from the manual search asks this too, with this view gone.
    private fun showExitDialog(onStop: () -> Unit) {
        activity?.materialAlertDialog()
            ?.setTitle(MR.strings.stop_migrating)
            ?.setPositiveButton(MR.strings.stop) { _, _ -> onStop() }
            ?.setNegativeButton(AR.string.cancel, null)
            ?.show()
    }

    override fun handleOnBackProgressed(backEvent: BackEventCompat) {
        super.handleOnBackProgressed(backEvent)
        if (router.backstackSize > 1 && isControllerVisible) {
            router.backstack[router.backstackSize - 2].controller.view?.let { view2 ->
                view2.alpha = 0f
                view2.x = 0f
            }
        }
    }

    companion object {
        const val CONFIG_EXTRA = "config_extra"
        const val TAG = "migration_list"

        fun create(config: MigrationProcedureConfig): MigrationListController {
            return MigrationListController(
                Bundle().apply {
                    putParcelable(CONFIG_EXTRA, config)
                },
            )
        }
    }
}
