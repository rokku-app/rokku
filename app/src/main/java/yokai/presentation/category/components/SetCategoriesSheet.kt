package yokai.presentation.category.components

import android.content.res.TypedArray
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.CheckboxState
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.util.system.getResourceColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.core.drawVerticalScrollbar
import kotlin.math.roundToInt
import android.R as AR

private val TitleBarHeight = 64.dp
private val SheetShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)

/**
 * @param title what is being added or moved
 * @param onCategoryCreated returns the updated list of categories
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetCategoriesSheet(
    title: String,
    initialSelection: List<CheckboxState<Category>>,
    addingToLibrary: Boolean,
    onDismissRequest: () -> Unit,
    onCategoryCreated: () -> List<Category>,
    onConfirm: (include: List<Category>, exclude: List<Category>) -> Unit,
) {
    var selection by remember { mutableStateOf(initialSelection) }
    var showCreateDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val barHeight = actionBarHeight()

    LaunchedEffect(Unit) {
        listState.scrollIntoView(initialSelection.indexOfFirst { it.isIncluded || it.isExcluded })
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        // The dialog already dims what is behind it.
        scrimColor = if (showCreateDialog) Color.Transparent else BottomSheetDefaults.ScrimColor,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        // The legacy colors come from the context, and the one of the sheet ignores the theme of the app.
        CompositionLocalProvider(LocalContext provides context) {
            val density = LocalDensity.current
            val windowHeight = LocalWindowInfo.current.containerSize.height
            val statusBarHeight = WindowInsets.statusBars.getTop(density)
            val navigationBarHeight = WindowInsets.navigationBars.getBottom(density)
            val maxListHeight = with(density) { (windowHeight - statusBarHeight - navigationBarHeight).toDp() } -
                TitleBarHeight - barHeight - 45.dp
            var sheetHeight by remember { mutableIntStateOf(0) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { sheetHeight = it.height }
                    .background(color = MaterialTheme.colorScheme.background, shape = SheetShape),
            ) {
                TitleBar(
                    title = stringResource(if (addingToLibrary) MR.strings.add_x_to else MR.strings.move_x_to, title),
                    onClickCreate = { showCreateDialog = true },
                )
                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = maxListHeight)
                        .drawVerticalScrollbar(listState),
                    state = listState,
                ) {
                    itemsIndexed(selection) { index, checkbox ->
                        CategoryCheckbox(
                            text = checkbox.value.name,
                            state = checkbox,
                            onClick = {
                                selection = selection.toMutableList().also { it[index] = checkbox.next() }
                            },
                            modifier = Modifier
                                .height(with(density) { 48.sp.toDp() })
                                .padding(start = 12.dp),
                            useIndeterminateForExclude = true,
                            textPadding = 12.dp,
                        )
                    }
                }
                ButtonBar(
                    confirmText = getConfirmText(initialSelection, selection, addingToLibrary),
                    height = barHeight,
                    onCancel = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() } },
                    onConfirm = {
                        onConfirm(
                            selection.filter { it.isIncluded }.map { it.value },
                            selection.filter { !it.isIncluded && !it.isExcluded }.map { it.value },
                        )
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() }
                    },
                    modifier = Modifier.offset {
                        IntOffset(x = 0, y = sheetState.getOverflow(windowHeight, sheetHeight))
                    },
                )
            }
        }
    }

    if (showCreateDialog) {
        ManageCategoryDialog(
            category = null,
            onDismissRequest = { showCreateDialog = false },
            onSaved = {
                val states = selection.associateBy { it.value.id }
                selection = onCategoryCreated().map { states[it.id] ?: CheckboxState.State.Checked(it) }
            },
        )
    }
}

/** How much the bottom of the sheet has to move up to stay in the window while the sheet is dragged. */
@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.getOverflow(windowHeight: Int, sheetHeight: Int): Int {
    val offset = runCatching { requireOffset() }.getOrNull() ?: return 0
    return (windowHeight - sheetHeight - offset).roundToInt().coerceAtMost(0)
}

private suspend fun LazyListState.scrollIntoView(index: Int) {
    if (index < 0) return
    val layout = snapshotFlow { layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
    val item = layout.visibleItemsInfo.find { it.index == index }
    if (item != null && item.offset + item.size <= layout.viewportEndOffset) return
    scrollToItem(index, layout.visibleItemsInfo.first().size - layout.viewportSize.height)
}

@Composable
private fun TitleBar(title: String, onClickCreate: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(TitleBarHeight)
            .background(color = MaterialTheme.colorScheme.surface, shape = SheetShape),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegacyText(
                text = title,
                modifier = Modifier
                    .padding(start = 20.dp)
                    .weight(1f),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                color = Color(LocalContext.current.getResourceColor(R.attr.actionBarTintColor)),
                maxLines = 1,
            )
            TextButton(
                onClick = onClickCreate,
                modifier = Modifier.padding(end = 16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_plus_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(MR.strings.new_category))
            }
        }
        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 1.dp,
            color = colorResource(R.color.divider),
        )
    }
}

@Composable
private fun ButtonBar(
    confirmText: String,
    height: Dp,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(color = MaterialTheme.colorScheme.surface, shape = SheetShape),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colorResource(R.color.divider))
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .fillMaxWidth()
                .height(height)
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.widthIn(min = 88.dp)) {
                Text(text = stringResource(MR.strings.cancel))
            }
            Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                Text(text = confirmText, maxLines = 1)
            }
        }
    }
}

@Composable
private fun actionBarHeight(): Dp {
    val context = LocalContext.current
    val height = remember(context) {
        val attributes: TypedArray = context.obtainStyledAttributes(intArrayOf(AR.attr.actionBarSize))
        attributes.getDimensionPixelSize(0, 0).also { attributes.recycle() }
    }
    return with(LocalDensity.current) { height.toDp() }
}

@Composable
private fun getConfirmText(
    initialSelection: List<CheckboxState<Category>>,
    selection: List<CheckboxState<Category>>,
    addingToLibrary: Boolean,
): String {
    val (action, categories) = getCategoriesAction(initialSelection, selection, addingToLibrary)
    return stringResource(
        action,
        when (categories.size) {
            0 -> stringResource(MR.strings.default_category).lowercase()
            1 -> categories.first().name
            else -> pluralStringResource(MR.plurals.category_plural, categories.size, categories.size)
        },
    )
}

/** What confirming does, and the categories to name in the button. */
internal fun getCategoriesAction(
    initialSelection: List<CheckboxState<Category>>,
    selection: List<CheckboxState<Category>>,
    addingToLibrary: Boolean,
): Pair<StringResource, Collection<Category>> {
    val initialIncluded = initialSelection.filter { it.isIncluded }.map { it.value }
    val initialExcluded = initialSelection.filter { it.isExcluded }.map { it.value }
    val initialSelected = initialExcluded + initialIncluded
    val included = selection.filter { it.isIncluded }.map { it.value }
    val excluded = selection.filter { it.isExcluded }.map { it.value }
    val selected = selection.filter { it.isIncluded || it.isExcluded }.map { it.value }

    val addingMore = included.isNotEmpty() &&
        initialSelected.isNotEmpty() &&
        selected.containsAll(initialSelected) &&
        included.size > initialIncluded.size
    val nothingChanged = selection == initialSelection
    val removedExcluded = initialSelected.containsAll(excluded) && initialExcluded.size > excluded.size
    val removedIncluded = initialIncluded.containsAll(included) && initialIncluded.size > included.size
    val removing = selected.isNotEmpty() &&
        (removedExcluded || removedIncluded) &&
        // Additional checks in case an excluded item is now included
        initialIncluded.size >= included.size &&
        initialExcluded.size >= excluded.size

    val categories = when {
        addingToLibrary -> included
        addingMore -> included.subtract(initialIncluded.toSet())
        removing -> initialSelected.subtract(selected.toSet())
        nothingChanged -> selected
        else -> included
    }
    val action = when {
        addingToLibrary || (addingMore && !nothingChanged) -> MR.strings.add_to_
        removing -> MR.strings.remove_from_
        nothingChanged -> MR.strings.keep_in_
        else -> MR.strings.move_to_
    }
    return action to categories
}
