package yokai.presentation.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.domain.manga.models.Manga
import uy.kohesive.injekt.injectLazy
import yokai.domain.manga.models.cover
import yokai.domain.ui.UiPreferences
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.manga.components.MangaCover

private const val IN_LIBRARY_COVER_ALPHA = 0.34f

@Composable
fun GlobalSearchCardRow(
    titles: List<Manga>,
    duplicateIds: Set<Long>,
    listState: LazyListState,
    getManga: @Composable (Manga) -> State<Manga>,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
) {
    val uiPreferences: UiPreferences by injectLazy()
    val showOutline by remember { uiPreferences.outlineOnCovers() }.collectAsState()

    LazyRow(
        modifier = Modifier
            .padding(top = 6.dp, bottom = 8.dp)
            .heightIn(min = 198.dp),
        state = listState,
        contentPadding = PaddingValues(horizontal = 7.dp),
    ) {
        items(titles) {
            val manga by getManga(it)
            MangaItem(
                manga = manga,
                isDuplicate = manga.id in duplicateIds,
                showOutline = showOutline,
                onClick = { onClick(manga) },
                onLongClick = { onLongClick(manga) },
            )
        }
    }
}

@Composable
private fun MangaItem(
    manga: Manga,
    isDuplicate: Boolean,
    showOutline: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(start = 4.dp, top = 4.dp, end = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .indication(interactionSource, ripple()),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                modifier = Modifier
                    .padding(start = 6.dp, top = 6.dp, end = 6.dp)
                    .size(width = 112.dp, height = 168.dp),
                shape = shape,
                color = MaterialTheme.colorScheme.background,
                border = if (showOutline) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
            ) {
                MangaCover(
                    data = manga.cover().takeIf { it.url.isNotBlank() },
                    modifier = Modifier.alpha(if (manga.favorite || isDuplicate) IN_LIBRARY_COVER_ALPHA else 1f),
                    shape = shape,
                )
            }
            LegacyText(
                text = manga.title,
                modifier = Modifier.width(110.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
        }
        val badgeModifier = Modifier.padding(start = 3.dp, top = 3.dp)
        if (manga.favorite) {
            InLibraryBadge(showOutline, badgeModifier)
        } else if (isDuplicate) {
            DuplicateBadge(showOutline, badgeModifier)
        }
    }
}
