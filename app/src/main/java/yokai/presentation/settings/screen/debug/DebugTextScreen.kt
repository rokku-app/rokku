package yokai.presentation.settings.screen.debug

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.view.copyToClipboard
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold

internal data class DebugText(val text: String, val isHeader: Boolean = false)

@Composable
internal fun DebugTextScreen(title: String, items: List<DebugText>, textToCopy: String) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()
    val listState = rememberLazyListState()
    val view = LocalView.current

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = title,
            appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
            appBarActions = {
                ToolTipButton(
                    toolTipLabel = stringResource(MR.strings.copy_value),
                    painter = painterResource(R.drawable.ic_content_copy_24dp),
                    buttonClicked = { view.copyToClipboard(textToCopy, BackupSchemaScreen.TITLE, true) },
                )
            },
            appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(listState) else null,
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding(),
                ),
            ) {
                items(items) { item ->
                    LegacyText(
                        text = item.text,
                        modifier = Modifier.padding(8.dp),
                        style = if (item.isHeader) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            TextStyle(fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                        },
                        color = if (item.isHeader) {
                            LegacyPreferenceStyle.onSurfaceColor
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                    )
                }
            }
        }
    }
}
