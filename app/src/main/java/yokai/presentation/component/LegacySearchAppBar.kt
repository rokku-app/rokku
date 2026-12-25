package yokai.presentation.component

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.collectLatest
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import kotlin.math.roundToInt

/**
 * Scroll state of [LegacySearchAppBar]. The bar leaves together with the list, and past it only the search card comes
 * back, [floating] over the content.
 */
@Stable
class LegacySearchAppBarState(
    private val listState: LazyListState,
    internal val statusBarHeight: Int,
    internal val toolbarHeight: Int,
    internal val expanded: Boolean,
) {
    internal var bigTitleHeight by mutableIntStateOf(0)
    internal var offset by mutableFloatStateOf(0f)
    internal var floating by mutableStateOf(!expanded)

    private val titleHeight: Int get() = if (expanded) bigTitleHeight + toolbarHeight else 0

    val height: Int get() = statusBarHeight + titleHeight + toolbarHeight

    /** Offset that leaves only the search card, in the place of the toolbar. */
    private val cardOnlyOffset: Float get() = -titleHeight.toFloat()

    internal val toolbarAlpha: Float
        get() = ((toolbarHeight + toolbarTranslation + offset) / toolbarHeight).coerceIn(0f, 1f)

    internal val toolbarTranslation: Float get() = (-offset).coerceAtMost(bigTitleHeight.toFloat())

    internal val bigTitleAlpha: Float
        get() = if (bigTitleHeight == 0) 1f else (bigTitleHeight + offset * 2) / bigTitleHeight + 0.45f

    /** How far the list has scrolled, infinite once its first item is gone. */
    private val scrolled: Float
        get() {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return 0f
            return if (first.index == 0) -first.offset.toFloat() else Float.POSITIVE_INFINITY
        }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            update(consumed.y)
            return Offset.Zero
        }
    }

    private fun update(delta: Float) {
        offset = if (scrolled < -cardOnlyOffset) {
            -scrolled
        } else {
            (offset + delta).coerceIn(-height.toFloat(), cardOnlyOffset)
        }
        if (!expanded) return
        if (toolbarAlpha > 0.025f) {
            floating = false
        } else if (offset <= -height || !listState.isScrollInProgress) {
            floating = true
        }
    }

    internal suspend fun followList() {
        snapshotFlow { Triple(listState.isScrollInProgress, scrolled, height) }.collectLatest { (scrolling) ->
            if (scrolling) return@collectLatest
            update(0f)
            if (scrolled < -cardOnlyOffset) return@collectLatest
            val hide = -offset > height - (statusBarHeight + toolbarHeight) / 2
            animate(
                initialValue = offset,
                targetValue = if (hide) -height.toFloat() else cardOnlyOffset,
                animationSpec = tween(durationMillis = 500, easing = EaseInOutSine),
            ) { value, _ -> offset = value }
        }
    }
}

@Composable
fun rememberLegacySearchAppBarState(listState: LazyListState, expanded: Boolean): LegacySearchAppBarState {
    val density = LocalDensity.current
    val statusBarHeight = WindowInsets.statusBars.getTop(density)
    val state = remember(listState, density, statusBarHeight, expanded) {
        LegacySearchAppBarState(listState, statusBarHeight, with(density) { 56.dp.roundToPx() }, expanded)
    }
    LaunchedEffect(state) { state.followList() }
    return state
}

/** The View toolbar with a search card, below the title when it is expanded. */
@Composable
fun LegacySearchAppBar(
    title: String,
    state: LegacySearchAppBarState,
    contentColor: Color,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    searchCard: @Composable RowScope.(floating: Boolean) -> Unit,
) {
    val floating = state.floating
    val surface = MaterialTheme.colorScheme.surface
    Column(
        modifier = Modifier
            .offset { IntOffset(0, state.offset.roundToInt()) }
            .background(if (floating) Color.Transparent else surface),
    ) {
        val density = LocalDensity.current
        with(density) { Spacer(Modifier.height(state.statusBarHeight.toDp())) }
        if (state.expanded) {
            Box(
                modifier = Modifier
                    .zIndex(1f)
                    .fillMaxWidth()
                    .height(56.dp)
                    .graphicsLayer {
                        translationY = state.toolbarTranslation
                        alpha = state.toolbarAlpha
                    },
            ) {
                if (!floating) {
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        navigationIcon()
                        LegacyText(
                            text = title,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                                .graphicsLayer {
                                    alpha = ((0.05f - state.bigTitleAlpha) * 2).coerceIn(0f, 1f)
                                },
                            style = LegacyPreferenceStyle.appBarTitle,
                            color = contentColor,
                            maxLines = 1,
                        )
                        actions()
                    }
                }
            }
            LegacyText(
                text = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { state.bigTitleHeight = it.height }
                    .graphicsLayer { alpha = state.bigTitleAlpha.coerceIn(0f, 1f) }
                    .padding(start = 16.dp, top = 52.dp, end = 12.dp, bottom = 12.dp),
                style = LegacyPreferenceStyle.largeAppBarTitle,
                color = contentColor,
                maxLines = 2,
            )
        }
        SearchCardSurface(floating = floating) { searchCard(floating) }
    }
}

@Composable
private fun SearchCardSurface(floating: Boolean, content: @Composable RowScope.() -> Unit) {
    val elevation by animateDpAsState(if (floating) 4.dp else 0.dp, tween(150))
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(24.dp),
        color = if (colors.surfaceVariant == colors.surface) {
            colors.surfaceColorAtElevation(elevation)
        } else {
            colors.surfaceVariant
        },
        shadowElevation = elevation,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
