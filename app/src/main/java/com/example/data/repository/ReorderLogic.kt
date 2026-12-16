package com.example.data.repository

/**
 * Pure, deterministic list-reordering functions for both single-entry drags
 * and multi-selected group drags. Preserves relative order of selected entries
 * and handles first, middle, and last target positions consistently.
 */
object ReorderLogic {

  fun <T> moveSingle(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (items.size < 2) return items
    if (fromIndex !in items.indices) return items
    val clampedTo = toIndex.coerceIn(0, items.lastIndex)
    if (fromIndex == clampedTo) return items
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(clampedTo, moved)
    return mutable
  }

  /**
   * Moves all items whose key is in [selectedKeys] as one contiguous block to [targetIndex]
   * while preserving their original relative order.
   *
   * When moving downward ([anchorFromIndex] < [targetIndex]), unselected items at indices
   * `<= targetIndex` stay before the moved block; when moving upward (or when [anchorFromIndex]
   * is null), unselected items strictly before `targetIndex` stay before the moved block.
   */
  fun <T, K> moveGroup(
    items: List<T>,
    selectedKeys: Set<K>,
    targetIndex: Int,
    anchorFromIndex: Int? = null,
    keySelector: (T) -> K,
  ): List<T> {
    if (items.size < 2 || selectedKeys.isEmpty()) return items
    val selectedBlock = items.filter { keySelector(it) in selectedKeys }
    if (selectedBlock.isEmpty() || selectedBlock.size == items.size) return items

    val clampedTarget = targetIndex.coerceIn(0, items.lastIndex)
    val movingDown = anchorFromIndex != null && clampedTarget > anchorFromIndex

    val unselectedBefore =
      items.withIndex().count { (idx, item) ->
        keySelector(item) !in selectedKeys &&
          if (movingDown) idx <= clampedTarget else idx < clampedTarget
      }

    val unselected = items.filterNot { keySelector(it) in selectedKeys }
    val insertAt = unselectedBefore.coerceIn(0, unselected.size)
    val result = ArrayList<T>(items.size)
    result.addAll(unselected.subList(0, insertAt))
    result.addAll(selectedBlock)
    result.addAll(unselected.subList(insertAt, unselected.size))
    return result
  }

  /**
   * Unified drag-and-drop move: if the dragged item belongs to a multi-selection
   * (`selectedKeys.size > 1`), moves the entire selected group while preserving its
   * relative order; otherwise moves only the single dragged item.
   */
  fun <T, K> moveDuringDrag(
    items: List<T>,
    fromIndex: Int,
    toIndex: Int,
    selectedKeys: Set<K>,
    keySelector: (T) -> K,
  ): List<T> {
    if (fromIndex !in items.indices) return items
    val clampedTo = toIndex.coerceIn(0, items.lastIndex)
    if (fromIndex == clampedTo) return items
    val draggedKey = keySelector(items[fromIndex])
    return if (selectedKeys.size > 1 && draggedKey in selectedKeys) {
      moveGroup(
        items = items,
        selectedKeys = selectedKeys,
        targetIndex = clampedTo,
        anchorFromIndex = fromIndex,
        keySelector = keySelector,
      )
    } else {
      moveSingle(items = items, fromIndex = fromIndex, toIndex = clampedTo)
    }
  }
}
