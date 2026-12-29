package eu.kanade.tachiyomi.ui.setting.controllers

import android.app.ActivityManager
import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.core.content.getSystemService
import com.bluelinelabs.conductor.RouterTransaction
import com.bluelinelabs.conductor.changehandler.SimpleSwapChangeHandler
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.setting.controllers.search.SettingsSearchController
import eu.kanade.tachiyomi.util.view.fadeTransactionHandler
import eu.kanade.tachiyomi.util.view.openInBrowser
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.coroutines.launch
import yokai.presentation.settings.screen.SettingsMainScreen

class SettingsMainController : BaseComposeController() {

    private val listState = LazyListState()

    @Composable
    override fun ScreenContent() {
        SettingsMainScreen(
            listState = listState,
            onNavigate = { router.pushController(it.withFadeTransaction()) },
            onSearch = ::openSearch,
            onHelp = { openInBrowser(URL_HELP) },
        )
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        viewScope.launch {
            DiscordRPCService.setScreen(activity ?: return@launch, DiscordScreen.MORE)
        }
    }

    private fun openSearch() {
        val isLowRam = activity?.getSystemService<ActivityManager>()?.isLowRamDevice == true
        router.pushController(
            RouterTransaction.with(SettingsSearchController())
                .pushChangeHandler(SimpleSwapChangeHandler(removesFromViewOnPush = isLowRam))
                .popChangeHandler(fadeTransactionHandler()),
        )
    }

    private companion object {
        const val URL_HELP = "https://rokku-app.github.io/docs/guides/troubleshooting/"
    }
}
