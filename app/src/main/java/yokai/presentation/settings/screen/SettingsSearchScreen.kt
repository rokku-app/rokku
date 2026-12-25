package yokai.presentation.settings.screen

import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.currentOrThrow
import com.bluelinelabs.conductor.Controller
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.ui.setting.SettingsComposeController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsAppearanceController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsBrowseController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsDataController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsDownloadController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsGeneralController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsLibraryController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsReaderController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsSecurityController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsTrackingController
import eu.kanade.tachiyomi.ui.setting.controllers.search.SettingsSearchHelper
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.lang.indexesOf
import eu.kanade.tachiyomi.util.system.isLTR
import yokai.i18n.MR
import yokai.presentation.component.LegacySearchAppBar
import yokai.presentation.component.LegacySearchCard
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.rememberLegacySearchAppBarState
import yokai.presentation.settings.ComposableSettings

@Composable
fun SettingsSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    onOpen: (Controller) -> Unit,
) {
    val appBarState = rememberLegacySearchAppBarState(listState, expanded = false)
    val onBackPress = LocalBackPress.currentOrThrow
    val keyboard = LocalSoftwareKeyboardController.current

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        val index = getIndex()
        Scaffold { innerPadding ->
            Box {
                SearchResult(
                    index = index,
                    searchKey = query,
                    listState = listState,
                    contentPadding = PaddingValues(
                        top = with(LocalDensity.current) { appBarState.height.toDp() },
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                    onItemClick = {
                        keyboard?.hide()
                        onOpen(it.createController())
                    },
                )
                LegacySearchAppBar(
                    title = "",
                    state = appBarState,
                    contentColor = legacyToolbarIconColor(),
                ) {
                    LegacySearchCard(
                        query = query,
                        onQueryChange = onQueryChange,
                        isSearching = true,
                        onSearch = {},
                        onClose = onBackPress,
                        onBackPress = null,
                        hint = stringResource(MR.strings.search_settings),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResult(
    index: List<SearchResultItem>,
    searchKey: String,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onItemClick: (SearchResultItem) -> Unit,
) {
    val result = remember(index, searchKey) {
        if (searchKey.isBlank()) emptyList() else index.filter { it.matches(searchKey) }
    }
    val highlightColor = MaterialTheme.colorScheme.secondary.copy(alpha = 75 / 255f)
    LazyColumn(state = listState, contentPadding = contentPadding) {
        items(result) { item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(item) }
                    .padding(16.dp),
            ) {
                LegacyText(
                    text = item.title.highlight(searchKey, highlightColor),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LegacyPreferenceStyle.onSurfaceColor,
                )
                LegacyText(
                    text = item.summary.highlight(searchKey, highlightColor),
                    style = TextStyle(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                LegacyText(
                    text = item.breadcrumbs.highlight(searchKey, highlightColor),
                    style = MaterialTheme.typography.bodySmall,
                    color = LegacyPreferenceStyle.secondaryTextColor,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun String.highlight(searchKey: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(this@highlight)
    indexesOf(searchKey).forEach { addStyle(SpanStyle(background = color), it, it + searchKey.length) }
}

@Composable
private fun getIndex(): List<SearchResultItem> {
    val context = LocalContext.current
    // Advanced still opens as a View screen, its Compose version is the experimental one.
    val legacyItems = remember(context) { SettingsSearchHelper.getAdvancedSettings(context) }
    return legacyItems + settingControllers.flatMap { create ->
        val screen = remember(create) { create().getComposableSettings() }
        getSearchItems(context, screen, create)
    }
}

@Composable
private fun getSearchItems(
    context: Context,
    screen: ComposableSettings,
    createController: () -> Controller,
): List<SearchResultItem> {
    val title = stringResource(screen.getTitleRes())
    // Only search from enabled prefs and one with valid title
    return screen.getPreferences().filter { it.enabled && it.title.isNotBlank() }.flatMap { preference ->
        val group = preference as? Preference.PreferenceGroup
        val items = group?.preferenceItems?.filter { it.enabled && it.title.isNotBlank() }
            ?: listOf(preference as Preference.PreferenceItem<*>)
        items.filter { it !is Preference.PreferenceItem.InfoPreference }.flatMap { item ->
            item.getSearchEntries().map { (entryTitle, summary) ->
                SearchResultItem(
                    title = entryTitle,
                    summary = summary,
                    breadcrumbs = getLocalizedBreadcrumb(title, group?.title, context.resources),
                    createController = {
                        ComposableSettings.highlightKey = item.title
                        ComposableSettings.highlightGroup = group?.title
                        createController()
                    },
                )
            }
        }
    }
}

@Composable
private fun Preference.PreferenceItem<*>.getSearchEntries(): Map<String, String> {
    if (this is Preference.PreferenceItem.CustomPreference && searchEntries.isNotEmpty()) return searchEntries
    return mapOf(title to getSubtitle().orEmpty())
}

@Composable
private fun Preference.PreferenceItem<*>.getSubtitle(): String? = when (this) {
    is Preference.PreferenceItem.ListPreference<*> -> {
        val value by pref.collectAsState()
        internalSubtitleProvider(value, entries)
    }

    is Preference.PreferenceItem.BasicListPreference -> subtitleProvider(value, entries)

    is Preference.PreferenceItem.MultiSelectListPreference -> {
        val values by pref.collectAsState()
        subtitleProvider(values, entries)
    }

    is Preference.PreferenceItem.EditTextPreference -> {
        val value by pref.collectAsState()
        subtitle?.format(value)
    }

    is Preference.PreferenceItem.SliderPreference -> subtitle.takeUnless { it.isNullOrEmpty() } ?: value.toString()

    else -> subtitle
}

internal fun getLocalizedBreadcrumb(path: String, node: String?, resources: Resources): String = when {
    node == null || node == path -> path
    resources.isLTR -> "$path > $node"
    else -> "$node < $path"
}

private val settingControllers = listOf<() -> SettingsComposeController>(
    ::SettingsDataController,
    ::SettingsBrowseController,
    ::SettingsDownloadController,
    ::SettingsGeneralController,
    ::SettingsAppearanceController,
    ::SettingsSecurityController,
    ::SettingsLibraryController,
    ::SettingsReaderController,
    ::SettingsTrackingController,
)

class SearchResultItem(
    val title: String,
    val summary: String,
    val breadcrumbs: String,
    val createController: () -> Controller,
) {
    fun matches(searchKey: String): Boolean = title.contains(searchKey, true) ||
        summary.contains(searchKey, true) ||
        breadcrumbs.replace(">", "").contains(searchKey, true)
}
