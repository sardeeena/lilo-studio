package com.example.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.repository.ReorderLogic

/**
 * Touch-based drag-and-drop state holder for Compose [LazyColumn] lists.
 *
 * Uses stable item keys (database entry IDs), smooth boundary auto-scrolling,
 * offset compensation across swaps so dragged rows do not flicker, and multi-selection
 * group movement via [ReorderLogic.moveDuringDrag].
 */
@Stable
class DragDropListState<T, K>(
  val lazyListState: LazyListState,
  private val keySelector: (T) -> K,
  private val selectedKeysProvider: () -> Set<K>,
  private val onCommit: (List<T>) -> Unit,
) {
  var displayItems by mutableStateOf<List<T>>(emptyList())
    private set

  var draggedKey by mutableStateOf<K?>(null)
    private set

  private var draggedLayoutOffset by mutableStateOf<Int?>(null)
  private var orderAtDragStart: List<T>? = null
  private var translationYState by mutableFloatStateOf(0f)

  val isDragging: Boolean
    get() = draggedKey != null

  fun syncUpstreamItems(upstream: List<T>) {
    if (draggedKey == null) {
      displayItems = upstream
    }
  }

  fun offsetForItem(key: K): Float {
    if (draggedKey != key) return 0f
    val info = findVisibleInfo(key)
    val prevOffset = draggedLayoutOffset
    if (info != null && prevOffset != null && info.offset != prevOffset) {
      translationYState += (prevOffset - info.offset).toFloat()
      draggedLayoutOffset = info.offset
    }
    return translationYState
  }

  fun startDrag(key: K) {
    val info = findVisibleInfo(key) ?: return
    orderAtDragStart = displayItems.toList()
    draggedKey = key
    draggedLayoutOffset = info.offset
    translationYState = 0f
  }

  fun dragBy(deltaY: Float) {
    val key = draggedKey ?: return
    translationYState += deltaY
    checkAndSwapIfCrossed(key)
  }

  fun finishDrag() {
    if (draggedKey == null) return
    val finalItems = displayItems
    draggedKey = null
    draggedLayoutOffset = null
    orderAtDragStart = null
    translationYState = 0f
    onCommit(finalItems)
  }

  fun cancelDrag() {
    // A cancelled gesture is not a reorder. Restore the exact local snapshot and
    // deliberately do not call onCommit, so the UI remains aligned with Room.
    orderAtDragStart?.let { displayItems = it }
    orderAtDragStart = null
    draggedKey = null
    draggedLayoutOffset = null
    translationYState = 0f
  }

  fun computeBoundaryAutoScroll(): Float {
    val key = draggedKey ?: return 0f
    val info = findVisibleInfo(key) ?: return 0f
    val layoutInfo = lazyListState.layoutInfo
    val viewportStart = layoutInfo.viewportStartOffset.toFloat()
    val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
    val threshold = (info.size.toFloat() * 0.75f).coerceIn(48f, 140f)

    val firstDraggableKey = displayItems.firstOrNull()?.let(keySelector)
    val lastDraggableKey = displayItems.lastOrNull()?.let(keySelector)
    val firstDraggableInfo = firstDraggableKey?.let(::findVisibleInfo)
    val lastDraggableInfo = lastDraggableKey?.let(::findVisibleInfo)

    val canScrollToEarlierItems =
      firstDraggableInfo == null || firstDraggableInfo.offset.toFloat() < viewportStart
    val canScrollToLaterItems =
      lastDraggableInfo == null ||
        (lastDraggableInfo.offset + lastDraggableInfo.size).toFloat() > viewportEnd

    val visualTop = info.offset.toFloat() + offsetForItem(key)
    val visualBottom = visualTop + info.size.toFloat()

    return when {
      canScrollToEarlierItems && visualTop < viewportStart + threshold -> {
        val ratio = ((viewportStart + threshold - visualTop) / threshold).coerceIn(0f, 1.5f)
        -(12f + 22f * ratio)
      }
      canScrollToLaterItems && visualBottom > viewportEnd - threshold -> {
        val ratio = ((visualBottom - (viewportEnd - threshold)) / threshold).coerceIn(0f, 1.5f)
        12f + 22f * ratio
      }
      else -> 0f
    }
  }

  fun checkSwapForActiveDrag() {
    val key = draggedKey ?: return
    checkAndSwapIfCrossed(key)
  }

  private fun findVisibleInfo(key: K): LazyListItemInfo? =
    lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

  private fun checkAndSwapIfCrossed(key: K) {
    val localIndex = displayItems.indexOfFirst { keySelector(it) == key }
    if (localIndex < 0) return

    val draggedInfo = findVisibleInfo(key) ?: return
    val visibleItems = lazyListState.layoutInfo.visibleItemsInfo

    // Verify LazyColumn layout has caught up with any prior displayItems permutation.
    // Works regardless of how many header items precede itemsIndexed in the LazyColumn.
    val visibleIndexed =
      visibleItems.mapNotNull { info ->
        val itemLocalIndex = displayItems.indexOfFirst { keySelector(it) == info.key }
        if (itemLocalIndex >= 0) info to itemLocalIndex else null
      }
    val inSync =
      visibleIndexed.all { (info, itemLocalIndex) ->
        (info.index - draggedInfo.index) == (itemLocalIndex - localIndex)
      }
    if (!inSync) return

    val visualTop = draggedInfo.offset.toFloat() + offsetForItem(key)
    val visualCenter = visualTop + draggedInfo.size.toFloat() / 2f

    val target =
      visibleIndexed.firstOrNull { (candidateInfo, candidateLocalIndex) ->
        if (candidateInfo.key == key) return@firstOrNull false
        val candidateCenter = candidateInfo.offset.toFloat() + candidateInfo.size.toFloat() / 2f
        if (candidateLocalIndex < localIndex) {
          visualCenter < candidateCenter
        } else {
          visualCenter > candidateCenter
        }
      } ?: return

    val reordered =
      ReorderLogic.moveDuringDrag(
        items = displayItems,
        fromIndex = localIndex,
        toIndex = target.second,
        selectedKeys = selectedKeysProvider(),
        keySelector = keySelector,
      )
    if (reordered != displayItems) {
      displayItems = reordered
    }
  }
}

@Composable
fun <T, K> rememberDragDropListState(
  lazyListState: LazyListState,
  items: List<T>,
  keySelector: (T) -> K,
  selectedKeys: Set<K>,
  onCommit: (List<T>) -> Unit,
): DragDropListState<T, K> {
  val latestSelected = androidx.compose.runtime.rememberUpdatedState(selectedKeys)
  val latestOnCommit = androidx.compose.runtime.rememberUpdatedState(onCommit)

  val state = remember(lazyListState) {
    DragDropListState<T, K>(
      lazyListState = lazyListState,
      keySelector = keySelector,
      selectedKeysProvider = { latestSelected.value },
      onCommit = { latestOnCommit.value(it) },
    ).apply { syncUpstreamItems(items) }
  }

  LaunchedEffect(items) {
    state.syncUpstreamItems(items)
  }

  LaunchedEffect(state.draggedKey) {
    while (state.draggedKey != null) {
      val scrollAmount = state.computeBoundaryAutoScroll()
      if (scrollAmount != 0f) {
        lazyListState.scrollBy(scrollAmount)
        state.checkSwapForActiveDrag()
      }
      withFrameNanos { }
    }
  }

  return state
}

fun <T, K> Modifier.dragHandleGesture(
  dragState: DragDropListState<T, K>,
  itemKey: K,
): Modifier =
  pointerInput(dragState, itemKey) {
    detectDragGestures(
      onDragStart = { dragState.startDrag(itemKey) },
      onDragEnd = { dragState.finishDrag() },
      onDragCancel = { dragState.cancelDrag() },
      onDrag = { change, dragAmount ->
        change.consume()
        dragState.dragBy(dragAmount.y)
      },
    )
  }
