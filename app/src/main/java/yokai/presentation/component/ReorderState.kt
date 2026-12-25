package yokai.presentation.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp

/**
 * State of a list whose rows are reordered with a [dragHandle].
 *
 * @param ids keys of the rows that can be moved, in the order they are shown
 * @param onMove called with the key of the dragged row and how many places it moves
 */
@Composable
fun <T : Any> rememberReorderState(
    listState: LazyListState,
    ids: List<T>,
    onMove: (id: T, step: Int) -> Unit,
    onDrop: () -> Unit,
): ReorderState<T> {
    val currentIds by rememberUpdatedState(ids)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val state = remember(listState) {
        ReorderState<T>(
            listState = listState,
            canMove = { id, step -> currentIds.indexOf(id).let { it >= 0 && it + step in currentIds.indices } },
            onMove = { id, step -> currentOnMove(id, step) },
            onDrop = { currentOnDrop() },
        )
    }
    LaunchedEffect(state.draggedId) { if (state.draggedId != null) state.scrollAtEdges() }
    return state
}

class ReorderState<T : Any>(
    private val listState: LazyListState,
    private val canMove: (id: T, step: Int) -> Boolean,
    private val onMove: (id: T, step: Int) -> Unit,
    private val onDrop: () -> Unit,
) {
    var draggedId by mutableStateOf<T?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    fun start(id: T) {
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

fun <T : Any> Modifier.dragHandle(state: ReorderState<T>, id: T, rowHeight: Dp): Modifier = pointerInput(state, id) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        state.start(id)
        drag(down.id) { change ->
            state.dragBy(change.positionChange().y, rowHeight.toPx())
            change.consume()
        }
        state.stop()
    }
}
