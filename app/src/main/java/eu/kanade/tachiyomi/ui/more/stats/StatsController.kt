package eu.kanade.tachiyomi.ui.more.stats

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsController
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import yokai.presentation.stats.StatsScreen

class StatsController : BaseComposeController() {

    // Both outlive the view, which is gone while the detailed statistics are on screen.
    private val presenter = StatsPresenter().also { it.onCreate() }
    private val listState = LazyListState()

    @Composable
    override fun ScreenContent() {
        val stats by presenter.state.collectAsState()
        StatsScreen(
            stats = stats,
            listState = listState,
            onDetailsClick = { router.pushController(StatsDetailsController().withFadeTransaction()) },
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }
}
