package yokai.presentation

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults.topAppBarColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import yokai.i18n.MR
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.JayAppBarScrollBehavior
import yokai.presentation.core.JayExpandedTopAppBar
import yokai.presentation.core.JayTopAppBar
import yokai.presentation.core.enterAlwaysAppBarScrollBehavior

@Composable
fun YokaiScaffold(
    onNavigationIconClicked: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    scrollBehavior: JayAppBarScrollBehavior? = null,
    fab: @Composable () -> Unit = {},
    navigationIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    navigationIconLabel: String = stringResource(MR.strings.back),
    actions: @Composable RowScope.() -> Unit = {},
    appBarType: AppBarType = AppBarType.LARGE,
    snackbarHost: @Composable () -> Unit = {},
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
    titleContent: @Composable (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehaviorOrDefault = scrollBehavior ?: enterAlwaysAppBarScrollBehavior()
    val view = LocalView.current
    val useDarkIcons = MaterialTheme.colorScheme.surface.luminance() > .5
    val legacyStyle = LocalLegacyPreferenceStyle.current
    val (color, defaultScrolledColor) = getTopAppBarColor(title)
    val scrolledColor = if (legacyStyle) MaterialTheme.colorScheme.surfaceVariant else defaultScrolledColor

    SideEffect {
        val activity = view.context as Activity
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                activity.window.statusBarColor = Color.Transparent.toArgb()
            }
            WindowInsetsControllerCompat(activity.window, view).isAppearanceLightStatusBars = useDarkIcons
        }
    }

    val legacyTitle = @Composable {
        if (titleContent != null) {
            titleContent()
        } else {
            LegacyText(
                text = title,
                style = LocalTextStyle.current,
                color = LocalContentColor.current,
                maxLines = if (appBarType == AppBarType.LARGE) 2 else 1,
            )
        }
    }
    val legacyNavigationIcon = @Composable {
        ToolTipButton(
            toolTipLabel = navigationIconLabel,
            modifier = Modifier.padding(end = 4.dp),
            icon = navigationIcon,
            enabledTint = Color(view.context.getResourceColor(R.attr.actionBarTintColor)),
            buttonClicked = onNavigationIconClicked,
        )
    }
    val legacyActions: @Composable RowScope.() -> Unit = {
        Row(modifier = Modifier.offset(x = 4.dp), content = actions)
    }

    Scaffold(
        modifier = modifier
            .nestedScroll(scrollBehaviorOrDefault.nestedScrollConnection)
            .then(
                // MainActivity already pads its content horizontally.
                if (legacyStyle) {
                    Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                } else {
                    Modifier
                },
            ),
        floatingActionButton = fab,
        topBar = {
            when {
                legacyStyle && appBarType == AppBarType.SMALL -> JayTopAppBar(
                    title = legacyTitle,
                    titleTextStyle = LegacyPreferenceStyle.appBarTitle,
                    colors = topAppBarColors(
                        containerColor = color,
                        scrolledContainerColor = scrolledColor,
                    ),
                    navigationIcon = legacyNavigationIcon,
                    contentPadding = legacyAppBarPadding(),
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = legacyActions,
                )

                legacyStyle && appBarType == AppBarType.LARGE -> JayExpandedTopAppBar(
                    title = legacyTitle,
                    titleTextStyle = LegacyPreferenceStyle.largeAppBarTitle,
                    smallTitleTextStyle = LegacyPreferenceStyle.appBarTitle,
                    colors = topAppBarColors(
                        containerColor = color,
                        scrolledContainerColor = scrolledColor,
                    ),
                    navigationIcon = legacyNavigationIcon,
                    contentPadding = legacyAppBarPadding(),
                    expandedTitlePadding = PaddingValues(start = 16.dp, top = 52.dp, end = 12.dp, bottom = 12.dp),
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = legacyActions,
                )

                appBarType == AppBarType.SMALL -> JayTopAppBar(
                    title = {
                        Text(text = title)
                    },
                    // modifier = Modifier.statusBarsPadding(),
                    colors = topAppBarColors(
                        containerColor = color,
                        scrolledContainerColor = scrolledColor,
                    ),
                    navigationIcon = {
                        ToolTipButton(
                            toolTipLabel = navigationIconLabel,
                            icon = navigationIcon,
                            buttonClicked = onNavigationIconClicked,
                        )
                    },
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = actions,
                    textFieldState = textFieldState,
                    searchResult = searchResult,
                )

                appBarType == AppBarType.LARGE -> JayExpandedTopAppBar(
                    title = {
                        Text(text = title)
                    },
                    // modifier = Modifier.statusBarsPadding(),
                    colors = topAppBarColors(
                        containerColor = color,
                        scrolledContainerColor = scrolledColor,
                    ),
                    navigationIcon = {
                        ToolTipButton(
                            toolTipLabel = navigationIconLabel,
                            icon = navigationIcon,
                            buttonClicked = onNavigationIconClicked,
                        )
                    },
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = actions,
                    textFieldState = textFieldState,
                    searchResult = searchResult,
                )

                else -> {}
            }
        },
        snackbarHost = snackbarHost,
        content = content,
    )
}

/** Fills the 56dp of the View toolbar around the 48dp buttons, which each half rounding up would miss by a pixel. */
@Composable
private fun legacyAppBarPadding(): PaddingValues = with(LocalDensity.current) {
    val total = 56.dp.roundToPx() - 48.dp.roundToPx()
    val top = total / 2
    PaddingValues(top = top.toDp(), bottom = (total - top).toDp())
}

@Composable
fun getTopAppBarColor(title: String): Pair<Color, Color> {
    return when (title.isEmpty()) {
        true -> Color.Transparent to Color.Transparent
        false -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.primaryContainer
    }
}

enum class AppBarType {
    // FIXME: Delete "NONE" later
    NONE,
    SMALL,
    LARGE,
}
