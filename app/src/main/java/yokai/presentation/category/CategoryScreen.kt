package yokai.presentation.category

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import cafe.adriel.voyager.core.model.rememberScreenModel
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.snack
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.category.CategoryScreenModel.Companion.CREATE_ID
import yokai.presentation.component.IncognitoTextInput
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.pinnedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold
import yokai.util.Screen
import java.util.Locale
import android.R as AR
import dev.icerock.moko.resources.compose.stringResource as mokoStringResource

private val RowHeight = 56.dp

class CategoryScreen : Screen() {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val screenModel = rememberScreenModel { CategoryScreenModel() }
        val state by screenModel.state.collectAsState()
        val listState = rememberLazyListState()
        val reorderState = rememberReorderState(listState, state.visibleItems, screenModel)
        var deletingId by rememberSaveable { mutableStateOf<Int?>(null) }

        LaunchedEffect(Unit) { screenModel.errors.collect { context.toast(it) } }
        UndoSnackbar(state.pendingDeleteId, onUndo = screenModel::undoDelete, onDismiss = screenModel::confirmDelete)

        CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
            SettingsScaffold(
                title = mokoStringResource(MR.strings.edit_categories),
                appBarType = AppBarType.SMALL,
                appBarScrollBehavior = pinnedAppBarScrollBehavior(listState),
            ) { innerPadding ->
                if (state.isLoading) return@SettingsScaffold
                LazyColumn(
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
                    state = listState,
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    item(key = CREATE_ID) {
                        val hint = mokoStringResource(MR.strings.create_new_category)
                        CategoryRow(
                            name = "",
                            hint = hint,
                            isEditing = state.editingId == CREATE_ID,
                            onEdit = { screenModel.edit(CREATE_ID) },
                            onSubmit = { screenModel.submit(CREATE_ID, it) },
                            leading = { RowIcon(R.drawable.ic_add_24dp, MaterialTheme.colorScheme.onBackground) },
                        )
                    }
                    items(state.visibleItems, key = { it.id }) { item ->
                        val isEditing = state.editingId == item.id
                        val isDragged = reorderState.draggedId == item.id
                        CategoryRow(
                            name = item.name.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                            hint = mokoStringResource(MR.strings.category),
                            isEditing = isEditing,
                            onEdit = { screenModel.edit(item.id) },
                            onSubmit = { screenModel.submit(item.id, it) },
                            modifier = if (isDragged) {
                                Modifier
                                    .zIndex(1f)
                                    .graphicsLayer { translationY = reorderState.offset }
                                    .shadow(7.dp)
                            } else {
                                Modifier.animateItem()
                            },
                            isHighlighted = isDragged,
                            label = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_label_outline_24dp),
                                    contentDescription = null,
                                    tint = colorResource(R.color.gray_button),
                                )
                            },
                            leading = {
                                if (isEditing) {
                                    RowIcon(
                                        R.drawable.ic_delete_24dp,
                                        MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.clickable(
                                            interactionSource = null,
                                            indication = null,
                                            onClickLabel = mokoStringResource(MR.strings.delete),
                                            onClick = { deletingId = item.id },
                                        ),
                                    )
                                } else {
                                    RowIcon(
                                        R.drawable.ic_drag_handle_24dp,
                                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f),
                                        modifier = Modifier.dragHandle(reorderState, item.id),
                                    )
                                }
                            },
                        )
                    }
                }
                deletingId?.let { id ->
                    DeleteDialog(
                        onDismissRequest = { deletingId = null },
                        onConfirm = { screenModel.deleteCategory(id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    name: String,
    hint: String,
    isEditing: Boolean,
    onEdit: () -> Unit,
    onSubmit: (String) -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    label: @Composable (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var text by remember(name, isEditing) {
        mutableStateOf(TextFieldValue(name, selection = TextRange(0, name.length)))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(RowHeight)
            .background(
                if (isEditing || isHighlighted) {
                    colors.secondary.copy(alpha = 0.08f).compositeOver(colors.background)
                } else {
                    colors.background
                },
            )
            .clickable(onClick = onEdit),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        if (label != null) {
            Box(modifier = Modifier.size(24.dp)) { label() }
            Box(modifier = Modifier.width(6.dp))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (isEditing) {
                CategoryNameField(text, onValueChange = { text = it }, hint = hint, onDone = { onSubmit(text.text) })
            } else {
                LegacyText(
                    text = name.ifEmpty { hint },
                    style = TextStyle(fontSize = 16.sp),
                    color = if (name.isEmpty()) {
                        colorResource(R.color.material_on_background_disabled)
                    } else {
                        colors.onBackground
                    },
                    maxLines = 1,
                )
            }
        }
        Box(modifier = Modifier.padding(end = 12.dp)) {
            if (isEditing) {
                RowButton(
                    icon = R.drawable.ic_check_24dp,
                    label = stringResource(AR.string.ok),
                    tint = colors.secondary,
                    onClick = { onSubmit(text.text) },
                )
            } else if (name.isNotEmpty()) {
                RowButton(
                    icon = R.drawable.ic_edit_24dp,
                    label = mokoStringResource(MR.strings.edit),
                    tint = colorResource(R.color.gray_button),
                    onClick = onEdit,
                )
            }
        }
    }
}

@Composable
private fun CategoryNameField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    hint: String,
    onDone: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    IncognitoTextInput {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) {
                        LegacyText(
                            text = hint,
                            style = TextStyle(fontSize = 16.sp),
                            color = colorResource(R.color.text_color_hint),
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun RowIcon(icon: Int, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(width = 54.dp, height = RowHeight),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, tint = tint)
    }
}

@Composable
private fun RowButton(icon: Int, label: String, tint: Color, onClick: () -> Unit) {
    Icon(
        painter = painterResource(icon),
        contentDescription = label,
        modifier = Modifier.clickable(interactionSource = null, indication = null, onClick = onClick),
        tint = tint,
    )
}

@Composable
private fun DeleteDialog(onDismissRequest: () -> Unit, onConfirm: () -> Unit) {
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = mokoStringResource(MR.strings.confirm_category_deletion),
        message = mokoStringResource(MR.strings.confirm_category_deletion_message),
        confirmButton = {
            TextButton(
                onClick = {
                    onDismissRequest()
                    onConfirm()
                },
            ) {
                Text(text = mokoStringResource(MR.strings.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(AR.string.cancel))
            }
        },
    ) {}
}

@Composable
private fun UndoSnackbar(pendingDeleteId: Int?, onUndo: () -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(pendingDeleteId) {
        var settled = false
        val snackbar = pendingDeleteId?.let {
            view.snack(MR.strings.category_deleted, Snackbar.LENGTH_INDEFINITE) {
                setAction(MR.strings.undo) {
                    settled = true
                    onUndo()
                }
                addCallback(
                    object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                        override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                            if (!settled) onDismiss()
                        }
                    },
                )
            }
        }
        if (snackbar != null) (context as? MainActivity)?.setUndoSnackBar(snackbar)
        onDispose {
            settled = true
            snackbar?.dismiss()
        }
    }
}

@Composable
private fun rememberReorderState(
    listState: LazyListState,
    items: List<CategoryScreenModel.Item>,
    screenModel: CategoryScreenModel,
): ReorderState {
    val currentItems by rememberUpdatedState(items)
    val state = remember(listState, screenModel) {
        ReorderState(
            listState = listState,
            canMove = { id, step ->
                currentItems.indexOfFirst { it.id == id }.let { it >= 0 && it + step in currentItems.indices }
            },
            onMove = screenModel::move,
            onDrop = screenModel::saveOrder,
        )
    }
    LaunchedEffect(state.draggedId) { if (state.draggedId != null) state.scrollAtEdges() }
    return state
}

private class ReorderState(
    private val listState: LazyListState,
    private val canMove: (id: Int, step: Int) -> Boolean,
    private val onMove: (id: Int, step: Int) -> Unit,
    private val onDrop: () -> Unit,
) {
    var draggedId by mutableStateOf<Int?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    fun start(id: Int) {
        draggedId = id
        offset = 0f
    }

    fun dragBy(delta: Float, rowHeight: Float) {
        val id = draggedId ?: return
        offset += delta
        // Same as the RecyclerView: a row only gives way once the dragged one covers it entirely.
        val step = when {
            offset >= rowHeight -> 1
            offset <= -rowHeight -> -1
            else -> return
        }
        if (!canMove(id, step)) return
        // The list would otherwise follow its first visible row when that is the one moving.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        onMove(id, step)
        offset -= step * rowHeight
    }

    fun stop() {
        draggedId = null
        offset = 0f
        onDrop()
    }

    suspend fun scrollAtEdges() {
        while (true) {
            withFrameNanos {}
            val layout = listState.layoutInfo
            val item = layout.visibleItemsInfo.find { it.key == draggedId } ?: continue
            val top = item.offset + offset
            val outside = when {
                offset < 0 && top < layout.viewportStartOffset -> top - layout.viewportStartOffset
                offset > 0 && top + item.size > layout.viewportEndOffset -> top + item.size - layout.viewportEndOffset
                else -> continue
            }
            dragBy(listState.scrollBy(outside * 0.2f), item.size.toFloat())
        }
    }
}

private fun Modifier.dragHandle(state: ReorderState, id: Int): Modifier = pointerInput(state, id) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        state.start(id)
        drag(down.id) { change ->
            state.dragBy(change.positionChange().y, RowHeight.toPx())
            change.consume()
        }
        state.stop()
    }
}
