package eu.kanade.tachiyomi.ui.more

import android.graphics.Color
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowInsetsControllerCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.openInBrowser
import yokai.presentation.more.OverflowMenu
import yokai.presentation.theme.YokaiTheme
import android.R as AR
import androidx.compose.ui.graphics.Color as ComposeColor

class OverflowDialog(activity: MainActivity) : ComponentDialog(activity, R.style.OverflowDialogTheme) {

    init {
        // The theme of the dialog has its own secondary text color.
        val subtitleColor = ComposeColor(context.getResourceColor(AR.attr.textColorSecondary))
        val toolbarHeight = activity.toolbarHeight

        setContentView(
            ComposeView(activity).apply {
                setContent {
                    YokaiTheme {
                        OverflowMenu(
                            toolbarHeight = toolbarHeight,
                            subtitleColor = subtitleColor,
                            onDismissRequest = ::cancel,
                            onClickSettings = {
                                activity.showSettings()
                                dismiss()
                            },
                            onClickStats = {
                                activity.showStats()
                                dismiss()
                            },
                            onClickAbout = {
                                activity.showAbout()
                                dismiss()
                            },
                            onClickHelp = {
                                activity.openInBrowser(URL_HELP)
                                dismiss()
                            },
                        )
                    }
                }
            },
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        window?.let { window ->
            window.navigationBarColor = Color.TRANSPARENT
            window.decorView.fitsSystemWindows = true
            val wic = WindowInsetsControllerCompat(window, window.decorView)
            wic.isAppearanceLightStatusBars = false
            wic.isAppearanceLightNavigationBars = false
        }
    }

    private companion object {
        private const val URL_HELP = "https://rokku-app.github.io/docs/guides/troubleshooting/"
    }
}
