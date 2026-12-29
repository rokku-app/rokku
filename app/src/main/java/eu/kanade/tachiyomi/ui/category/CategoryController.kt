package eu.kanade.tachiyomi.ui.category

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.category.CategoryScreen

/**
 * Controller to manage the categories for the users' library.
 */
class CategoryController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = CategoryScreen(),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }
}
