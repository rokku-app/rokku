package eu.kanade.tachiyomi.ui.extension.details

import android.os.Bundle
import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.extension.details.ExtensionDetailsScreen

class ExtensionDetailsController(bundle: Bundle? = null) : BaseComposeController(bundle) {

    constructor(pkgName: String) : this(
        Bundle().apply {
            putString(PKGNAME_KEY, pkgName)
        },
    )

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = ExtensionDetailsScreen(args.getString(PKGNAME_KEY)!!),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }

    private companion object {
        const val PKGNAME_KEY = "pkg_name"
    }
}
