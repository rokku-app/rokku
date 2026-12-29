package eu.kanade.tachiyomi.ui.setting.controllers.search

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import yokai.presentation.settings.screen.SettingsSearchScreen

/**
 * This controller shows and manages the different search result in settings search.
 */
class SettingsSearchController : BaseComposeController() {

    private var query by mutableStateOf("")
    private val listState = LazyListState()

    @Composable
    override fun ScreenContent() {
        SettingsSearchScreen(
            query = query,
            onQueryChange = { query = it },
            listState = listState,
            onOpen = { router.pushController(it.withFadeTransaction()) },
        )
    }
}
