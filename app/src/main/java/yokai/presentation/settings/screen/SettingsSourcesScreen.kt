package yokai.presentation.settings.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.LocaleHelper
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.LEGACY_SEARCH_TEXT_ALPHA
import yokai.presentation.component.LegacyRadioMenu
import yokai.presentation.component.LegacySearchAppBar
import yokai.presentation.component.LegacySearchTextField
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.legacySearchTextStyle
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.widget.BasePreferenceWidget
import yokai.presentation.component.preference.widget.PreferenceSwitch
import yokai.presentation.component.rememberLegacySearchAppBarState
import yokai.presentation.core.drawVerticalScrollbar
import yokai.presentation.settings.SettingsScaffold
import yokai.util.Screen
import yokai.util.clickableNoIndication

class SettingsSourcesScreen : Screen() {

    @Composable
    override fun Content() {
        val preferences: PreferencesHelper by injectLazy()
        val sourceManager: SourceManager by injectLazy()

        val enabledLanguagesPref = remember { preferences.enabledLanguages() }
        val hiddenSourcesPref = remember { preferences.hiddenSources() }
        val sortingPref = remember { preferences.sourceSorting() }
        val enabledLanguages by enabledLanguagesPref.collectAsState()
        val hiddenSources by hiddenSourcesPref.collectAsState()
        val sorting by sortingPref.collectAsState()
        val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()

        // Languages keep their place while being toggled, the enabled ones only go first on the next visit.
        val sourcesByLanguage = remember {
            val initiallyEnabled = enabledLanguagesPref.get()
            sourceManager.getOnlineSources()
                .groupBy { it.lang }
                .toSortedMap()
                .toList()
                .sortedByDescending { (language, _) -> language in initiallyEnabled }
        }

        var query by rememberSaveable { mutableStateOf("") }
        var isSearching by rememberSaveable { mutableStateOf(false) }
        fun closeSearch() {
            query = ""
            isSearching = false
        }
        BackHandler(enabled = isSearching, onBack = ::closeSearch)

        val listState = rememberLazyListState()
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(listState) {
            listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) keyboard?.hide() }
        }

        val list = @Composable { modifier: Modifier, contentPadding: PaddingValues ->
            LazyColumn(
                modifier = modifier.drawVerticalScrollbar(listState),
                contentPadding = contentPadding,
                state = listState,
            ) {
                sourcesByLanguage.forEach { (language, sources) ->
                    val languageEnabled = language in enabledLanguages
                    item(key = "language_$language", contentType = "language") {
                        LanguageItem(
                            language = language,
                            enabled = languageEnabled,
                            onToggle = { enabledLanguagesPref.toggle(language, it) },
                        )
                    }
                    if (!languageEnabled) return@forEach

                    if (query.isEmpty()) {
                        item(key = "all_$language", contentType = "all") {
                            val ids = sources.map { it.id.toString() }
                            CheckboxItem(
                                title = "\t\t" + stringResource(MR.strings.all_sources),
                                checked = ids.none { it in hiddenSources },
                                onToggle = { checked ->
                                    val hidden = hiddenSourcesPref.get()
                                    hiddenSourcesPref.set(if (checked) hidden - ids.toSet() else hidden + ids)
                                },
                            )
                        }
                    }
                    items(
                        items = sources
                            .filter { it.name.contains(query, ignoreCase = true) }
                            .sortedWith(SourcesSort.from(sorting).comparator(hiddenSources)),
                        key = { it.id },
                        contentType = { "source" },
                    ) { source ->
                        val id = source.id.toString()
                        CheckboxItem(
                            title = source.name,
                            checked = id !in hiddenSources,
                            icon = { SourceIcon(source) },
                            onToggle = { checked -> hiddenSourcesPref.toggle(id, !checked) },
                        )
                    }
                }
            }
        }
        val sortAction = @Composable {
            SortAction(sorting = SourcesSort.from(sorting), onSelect = { sortingPref.set(it.value) })
        }
        val onBackPress = LocalBackPress.currentOrThrow

        CompositionLocalProvider(
            LocalLegacyPreferenceStyle provides true,
            LocalBackPress provides if (isSearching) ::closeSearch else onBackPress,
        ) {
            if (useLargeAppBar) {
                val appBarState = rememberLegacySearchAppBarState(listState)
                Scaffold { innerPadding ->
                    Box {
                        list(
                            Modifier.nestedScroll(appBarState.nestedScrollConnection),
                            PaddingValues(
                                top = with(LocalDensity.current) { appBarState.height.toDp() },
                                bottom = innerPadding.calculateBottomPadding(),
                            ),
                        )
                        LegacySearchAppBar(
                            title = stringResource(MR.strings.filter),
                            state = appBarState,
                            contentColor = legacyToolbarIconColor(),
                            navigationIcon = { BackButton(onClick = onBackPress) },
                            actions = { sortAction() },
                        ) { floating ->
                            SearchCard(
                                query = query,
                                onQueryChange = { query = it },
                                isSearching = isSearching,
                                onSearch = { isSearching = true },
                                onClose = ::closeSearch,
                                onBackPress = onBackPress.takeIf { floating },
                                actions = { if (floating) sortAction() },
                            )
                        }
                    }
                }
            } else {
                SettingsScaffold(
                    title = stringResource(MR.strings.filter),
                    appBarType = AppBarType.SMALL,
                    appBarActions = {
                        if (!isSearching) {
                            ToolTipButton(
                                toolTipLabel = stringResource(MR.strings.search),
                                icon = Icons.Outlined.Search,
                                enabledTint = legacyToolbarIconColor(),
                                buttonClicked = { isSearching = true },
                            )
                        } else if (query.isNotEmpty()) {
                            ClearButton(onClick = { query = "" })
                        }
                        sortAction()
                    },
                    titleContent = if (isSearching) {
                        {
                            LegacySearchTextField(
                                query = query,
                                onQueryChange = { query = it },
                                hint = LocalContext.current.getString(R.string.abc_search_hint),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp),
                            )
                        }
                    } else {
                        null
                    },
                ) { innerPadding ->
                    list(Modifier.padding(top = innerPadding.calculateTopPadding()), PaddingValues(bottom = innerPadding.calculateBottomPadding()))
                }
            }
        }
    }
}

@Composable
private fun SortAction(sorting: SourcesSort, onSelect: (SourcesSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.sort),
            icon = Icons.AutoMirrored.Outlined.Sort,
            enabledTint = legacyToolbarIconColor(),
            buttonClicked = { expanded = true },
        )
        LegacyRadioMenu(
            expanded = expanded,
            entries = SourcesSort.entries.map { it to stringResource(it.titleRes) },
            selected = sorting,
            onSelect = onSelect,
            onDismissRequest = { expanded = false },
        )
    }
}

@Composable
private fun RowScope.SearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    onSearch: () -> Unit,
    onClose: () -> Unit,
    onBackPress: (() -> Unit)?,
    actions: @Composable () -> Unit,
) {
    if (isSearching) {
        BackButton(onClick = onClose, alpha = LEGACY_SEARCH_TEXT_ALPHA, modifier = Modifier.padding(start = 4.dp))
        LegacySearchTextField(
            query = query,
            onQueryChange = onQueryChange,
            hint = stringResource(MR.strings.search),
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp),
        )
        if (query.isNotEmpty()) {
            ClearButton(onClick = { onQueryChange("") }, modifier = Modifier.padding(end = 4.dp))
        }
    } else {
        if (onBackPress != null) {
            BackButton(onClick = onBackPress, modifier = Modifier.padding(start = 4.dp))
        } else {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.padding(start = 16.dp, end = 12.dp),
                tint = legacyToolbarIconColor(),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickableNoIndication(remember { MutableInteractionSource() }, onClick = onSearch)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = stringResource(MR.strings.search), style = legacySearchTextStyle(), maxLines = 1)
        }
        actions()
    }
}

@Composable
private fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, alpha: Float = 1f) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.back),
        modifier = modifier,
        icon = Icons.AutoMirrored.Outlined.ArrowBack,
        enabledTint = legacyToolbarIconColor().copy(alpha = alpha),
        buttonClicked = onClick,
    )
}

@Composable
private fun ClearButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.clear),
        modifier = modifier,
        icon = Icons.Outlined.Close,
        enabledTint = legacyToolbarIconColor(),
        buttonClicked = onClick,
    )
}

@Composable
private fun LanguageItem(language: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    BasePreferenceWidget(
        modifier = Modifier.toggleSemantics(Role.Switch, enabled),
        subcomponent = {
            LegacyText(
                text = LocaleHelper.getSourceDisplayName(language, context),
                // Scripts taller than Latin need their natural line height.
                style = LegacyPreferenceStyle.title.copy(lineHeight = TextUnit.Unspecified),
                color = MaterialTheme.colorScheme.secondary,
            )
        },
        icon = {},
        onClick = { onToggle(!enabled) },
        widget = { PreferenceSwitch(checked = enabled) },
    )
}

@Composable
private fun CheckboxItem(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    icon: @Composable () -> Unit = {},
) {
    BasePreferenceWidget(
        modifier = Modifier.toggleSemantics(Role.Checkbox, checked),
        title = title,
        icon = icon,
        onClick = { onToggle(!checked) },
        widget = {
            Box(
                modifier = Modifier
                    .padding(start = 16.dp)
                    .size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = null,
                    // The View checkbox draws an 18dp box, Compose draws 20dp.
                    modifier = Modifier.scale(0.9f),
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.secondary,
                        uncheckedColor = LegacyPreferenceStyle.secondaryTextColor,
                    ),
                )
            }
        },
    )
}

@Composable
private fun SourceIcon(source: HttpSource) {
    val bitmap = remember(source.id) { source.icon()?.toBitmap()?.asImageBitmap() } ?: return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = Modifier
            .padding(top = 4.dp, end = 8.dp, bottom = 4.dp)
            .size(48.dp),
    )
}

private fun Modifier.toggleSemantics(role: Role, checked: Boolean): Modifier = semantics {
    this.role = role
    toggleableState = ToggleableState(checked)
}

private fun Preference<Set<String>>.toggle(value: String, add: Boolean) {
    set(if (add) get() + value else get() - value)
}

private enum class SourcesSort(val value: Int, val titleRes: StringResource) {
    Alpha(0, MR.strings.alphabetically),
    Enabled(1, MR.strings.enabled),
    ;

    fun comparator(hiddenSources: Set<String>): Comparator<HttpSource> = when (this) {
        Alpha -> compareBy { it.name }
        Enabled -> compareBy({ it.id.toString() in hiddenSources }, { it.name })
    }

    companion object {
        fun from(value: Int): SourcesSort = entries.find { it.value == value } ?: Alpha
    }
}
