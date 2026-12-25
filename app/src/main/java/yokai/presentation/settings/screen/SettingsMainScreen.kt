package yokai.presentation.settings.screen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.currentOrThrow
import com.bluelinelabs.conductor.Controller
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.connections.discord.DiscordSdk
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.more.AboutController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsAdvancedController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsAppearanceController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsBrowseController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsConnectionsController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsDataController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsDownloadController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsGeneralController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsLibraryController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsReaderController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsSecurityController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsTrackingController
import eu.kanade.tachiyomi.ui.setting.controllers.legacy.SettingsAdvancedLegacyController
import eu.kanade.tachiyomi.ui.setting.controllers.legacy.SettingsTrackingLegacyController
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.system.toast
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.component.LegacyBackButton
import yokai.presentation.component.LegacySearchAppBar
import yokai.presentation.component.LegacySearchCard
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.rememberLegacySearchAppBarState
import yokai.presentation.core.drawVerticalScrollbar

@Composable
fun SettingsMainScreen(
    listState: LazyListState,
    onNavigate: (Controller) -> Unit,
    onSearch: () -> Unit,
    onHelp: () -> Unit,
) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()
    val appBarState = rememberLegacySearchAppBarState(listState, expanded = useLargeAppBar)
    val onBackPress = LocalBackPress.currentOrThrow

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        Scaffold { innerPadding ->
            Box {
                LazyColumn(
                    modifier = Modifier
                        .nestedScroll(appBarState.nestedScrollConnection)
                        .drawVerticalScrollbar(listState),
                    state = listState,
                    contentPadding = PaddingValues(
                        top = with(LocalDensity.current) { appBarState.height.toDp() },
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                ) {
                    items(items) { item ->
                        MainItem(
                            item = item,
                            onNavigate = onNavigate,
                        )
                    }
                }
                LegacySearchAppBar(
                    title = stringResource(MR.strings.settings),
                    state = appBarState,
                    contentColor = legacyToolbarIconColor(),
                    navigationIcon = { LegacyBackButton(onClick = onBackPress) },
                    actions = { HelpButton(onClick = onHelp) },
                ) { floating ->
                    LegacySearchCard(
                        query = "",
                        onQueryChange = {},
                        isSearching = false,
                        onSearch = onSearch,
                        onClose = {},
                        onBackPress = onBackPress.takeIf { floating },
                        hint = stringResource(MR.strings.search_settings),
                        actions = { if (floating) HelpButton(onClick = onHelp) },
                    )
                }
            }
        }
    }
}

private data class Item(
    val titleRes: StringResource,
    @DrawableRes val icon: Int,
    val controller: () -> Controller,
    val alternative: Alternative? = null,
)

/** Another version of the screen, opened with a long press. */
private data class Alternative(val noticeRes: StringResource, val controller: () -> Controller)

private val items = listOfNotNull(
    Item(MR.strings.general, R.drawable.ic_tune_24dp, ::SettingsGeneralController),
    Item(MR.strings.appearance, R.drawable.ic_appearance_outline_24dp, ::SettingsAppearanceController),
    Item(MR.strings.library, R.drawable.ic_library_outline_24dp, ::SettingsLibraryController),
    Item(MR.strings.reader, R.drawable.ic_read_outline_24dp, ::SettingsReaderController),
    Item(MR.strings.downloads, R.drawable.ic_file_download_24dp, ::SettingsDownloadController),
    Item(MR.strings.browse, R.drawable.ic_browse_outline_24dp, ::SettingsBrowseController),
    Item(
        titleRes = MR.strings.tracking,
        icon = R.drawable.ic_sync_24dp,
        controller = ::SettingsTrackingController,
        alternative = Alternative(MR.strings.tracking_legacy_notice, ::SettingsTrackingLegacyController),
    ),
    Item(MR.strings.connections, R.drawable.ic_link_24dp, ::SettingsConnectionsController)
        .takeIf { DiscordSdk.AVAILABLE },
    Item(MR.strings.data_and_storage, R.drawable.ic_storage_24dp, ::SettingsDataController),
    Item(MR.strings.security, R.drawable.ic_security_24dp, ::SettingsSecurityController),
    Item(
        titleRes = MR.strings.advanced,
        icon = R.drawable.ic_code_24dp,
        controller = ::SettingsAdvancedLegacyController,
        alternative = Alternative(MR.strings.advanced_experimental_notice, ::SettingsAdvancedController),
    ),
    Item(MR.strings.about, R.drawable.ic_info_outline_24dp, { AboutController() }),
)

@Composable
private fun HelpButton(onClick: () -> Unit) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.help),
        painter = painterResource(R.drawable.ic_help_24dp),
        enabledTint = legacyToolbarIconColor(),
        buttonClicked = onClick,
    )
}

@Composable
private fun MainItem(item: Item, onNavigate: (Controller) -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClick = { onNavigate(item.controller()) },
                onLongClick = item.alternative?.let {
                    {
                        onNavigate(it.controller())
                        context.toast(it.noticeRes)
                    }
                },
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.widthIn(min = 56.dp)) {
            Icon(
                painter = painterResource(item.icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
        LegacyText(
            text = stringResource(item.titleRes),
            modifier = Modifier.padding(vertical = 12.dp),
            style = LegacyPreferenceStyle.title.copy(lineHeight = TextUnit.Unspecified),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}
