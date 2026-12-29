package yokai.presentation.manga.related

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.domain.manga.models.Manga
import uy.kohesive.injekt.injectLazy
import yokai.domain.manga.models.cover
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.pinnedAppBarScrollBehavior
import yokai.presentation.manga.components.MangaComfortableGridItem
import yokai.presentation.settings.SettingsScaffold

@Composable
fun RelatedMangaScreen(
    title: String,
    state: RelatedMangaPresenter.State,
    gridState: LazyGridState,
    onMangaClick: (Manga) -> Unit,
) {
    val uiPreferences: UiPreferences by injectLazy()
    val showOutline by remember { uiPreferences.outlineOnCovers() }.collectAsState()

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = title,
            appBarType = AppBarType.SMALL,
            appBarScrollBehavior = pinnedAppBarScrollBehavior(gridState),
        ) { innerPadding ->
            Column(modifier = Modifier.padding(top = innerPadding.calculateTopPadding())) {
                SectionTitle(text = stringResource(MR.strings.related_mangas_site_suggestions))
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        state = gridState,
                        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                    ) {
                        items(state.mangas) { manga ->
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .clickable { onMangaClick(manga) },
                            ) {
                                val cover = remember(manga) { manga.cover() }
                                MangaComfortableGridItem(
                                    coverData = cover,
                                    title = manga.title,
                                    isSelected = cover.inLibrary,
                                    showOutline = showOutline,
                                    inLibrary = cover.inLibrary,
                                )
                            }
                        }
                    }
                    if (state.isLoading) {
                        LoadingIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(100.dp),
                        )
                    }
                    if (state.noResults) {
                        LegacyText(
                            text = stringResource(MR.strings.no_related_mangas_found),
                            style = LegacyPreferenceStyle.summary,
                            color = LegacyPreferenceStyle.onSurfaceColor,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = colorResource(R.color.strong_divider))
        LegacyText(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = LegacyPreferenceStyle.onSurfaceColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        HorizontalDivider(color = colorResource(R.color.strong_divider))
    }
}
