package eu.kanade.tachiyomi.ui.migration.manga.design

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.bluelinelabs.conductor.Router
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.migration.manga.process.MigrationListController
import eu.kanade.tachiyomi.ui.migration.manga.process.MigrationProcedureConfig
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import yokai.presentation.migration.MigrationConfigScreen

class PreMigrationController(bundle: Bundle? = null) : BaseComposeController(bundle) {

    private val mangaIds: LongArray = args.getLongArray(MANGA_IDS_EXTRA) ?: LongArray(0)

    // Kept here because the view doesn't survive a rotation.
    private val presenter by lazy { PreMigrationPresenter() }

    @Composable
    override fun ScreenContent() {
        val state by presenter.state.collectAsState()
        MigrationConfigScreen(
            sources = state.sources,
            onToggleSource = presenter::toggleSelection,
            onSelect = presenter::toggleSelection,
            onOrderSource = presenter::orderSource,
            onStartMigration = ::startMigration,
        )
    }

    private fun startMigration(extraSearchParams: String?) {
        presenter.saveSources()
        router.replaceTopController(
            MigrationListController.create(MigrationProcedureConfig(mangaIds.toList(), extraSearchParams))
                .withFadeTransaction()
                .tag(MigrationListController.TAG),
        )
    }

    companion object {
        private const val MANGA_IDS_EXTRA = "manga_ids"

        fun navigateToMigration(skipPre: Boolean, router: Router, mangaIds: List<Long>) {
            router.pushController(
                if (skipPre) {
                    MigrationListController.create(
                        MigrationProcedureConfig(mangaIds, null),
                    )
                } else {
                    create(mangaIds)
                }.withFadeTransaction().tag(if (skipPre) MigrationListController.TAG else null),
            )
        }

        fun create(mangaIds: List<Long>): PreMigrationController {
            return PreMigrationController(
                Bundle().apply {
                    putLongArray(MANGA_IDS_EXTRA, mangaIds.toLongArray())
                },
            )
        }
    }
}
