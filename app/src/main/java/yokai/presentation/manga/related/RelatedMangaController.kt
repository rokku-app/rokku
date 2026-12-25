package yokai.presentation.manga.related

import android.os.Bundle
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.os.bundleOf
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.util.view.withFadeTransaction

class RelatedMangaController(bundle: Bundle) : BaseComposeController(bundle) {

    constructor(mangaId: Long, mangaTitle: String, mangaIds: List<Long>, needsFetch: Boolean = false) : this(
        bundleOf(
            MANGA_ID to mangaId,
            MANGA_TITLE to mangaTitle,
            MANGA_IDS to mangaIds.toLongArray(),
            NEEDS_FETCH to needsFetch,
        ),
    )

    // Both outlive the view, which is gone while a manga opened from here is on screen.
    private val presenter = RelatedMangaPresenter(
        mangaId = args.getLong(MANGA_ID),
        initialMangaIds = args.getLongArray(MANGA_IDS)?.toList().orEmpty(),
        needsFetch = args.getBoolean(NEEDS_FETCH),
    ).also { it.onCreate() }
    private val gridState = LazyGridState()

    @Composable
    override fun ScreenContent() {
        val state by presenter.state.collectAsState()
        RelatedMangaScreen(
            title = args.getString(MANGA_TITLE).orEmpty(),
            state = state,
            gridState = gridState,
            onMangaClick = { router.pushController(MangaDetailsController(it, true).withFadeTransaction()) },
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    companion object {
        private const val MANGA_ID = "manga_id"
        private const val MANGA_TITLE = "manga_title"
        private const val MANGA_IDS = "manga_ids"
        private const val NEEDS_FETCH = "needs_fetch"
    }
}
