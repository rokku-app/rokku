package yokai.presentation.browse.components

import android.view.ViewGroup
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import eu.kanade.tachiyomi.ui.source.searchhistory.SaveSearchDialog
import eu.kanade.tachiyomi.ui.source.searchhistory.SearchHistoryEntry
import eu.kanade.tachiyomi.ui.source.searchhistory.SearchHistoryView

/** Recent and saved searches over the results, the View is shared with the browse screens. */
@Composable
fun SearchHistoryOverlay(
    visible: Boolean,
    contentPadding: PaddingValues,
    onQueryClicked: (SearchHistoryEntry) -> Unit,
    onQueryFilled: (String) -> Unit,
    onHistoryEmptied: () -> Unit,
) {
    val context = LocalContext.current
    val activity = requireNotNull(LocalActivity.current)
    val density = LocalDensity.current
    val view = remember(context) { SearchHistoryView(context) }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
        AndroidView(
            factory = {
                (view.parent as? ViewGroup)?.removeView(view)
                view.scrollToTop()
                view
            },
            modifier = Modifier.fillMaxSize(),
            update = {
                it.onQueryClicked = onQueryClicked
                it.onQueryFilled = onQueryFilled
                it.onHistoryEmptied = onHistoryEmptied
                it.onSaveHistoryEntry = { entry -> SaveSearchDialog.show(activity, entry, isExisting = false) }
                it.onEditSavedSearch = { entry -> SaveSearchDialog.show(activity, entry, isExisting = true) }
                with(density) {
                    it.setContentPadding(
                        top = contentPadding.calculateTopPadding().roundToPx(),
                        bottom = contentPadding.calculateBottomPadding().roundToPx(),
                    )
                }
            },
        )
    }
}
