package com.example.playback

import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import kotlin.random.Random

/**
 * Deterministic, side-effect-free queue ordering abstraction for M3/M4.
 *
 * Computes effective traversal order across mixed audio/video [QueueEntryWithMedia] items
 * without ever mutating saved playlist order or canonical database queue positions.
 */
object QueueOrderPlanner {

  fun buildEffectiveOrder(
    canonicalQueue: List<QueueEntryWithMedia>,
    currentEntryId: Long?,
    shuffleEnabled: Boolean,
    shuffleSeed: Long,
  ): List<QueueEntryWithMedia> {
    if (canonicalQueue.size <= 1 || !shuffleEnabled) return canonicalQueue

    val currentItem = currentEntryId?.let { id -> canonicalQueue.firstOrNull { it.entry.id == id } }
    val pool =
      if (currentItem != null) {
        canonicalQueue.filterNot { it.entry.id == currentItem.entry.id }
      } else {
        canonicalQueue
      }

    val shuffledTail = pool.shuffled(Random(shuffleSeed))
    return if (currentItem != null) listOf(currentItem) + shuffledTail else shuffledTail
  }

  fun nextEntry(
    canonicalQueue: List<QueueEntryWithMedia>,
    currentEntryId: Long?,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    shuffleSeed: Long,
    isAutoAdvance: Boolean = false,
  ): QueueEntryWithMedia? {
    if (canonicalQueue.isEmpty()) return null
    val effectiveOrder =
      buildEffectiveOrder(
        canonicalQueue = canonicalQueue,
        currentEntryId = currentEntryId,
        shuffleEnabled = shuffleEnabled,
        shuffleSeed = shuffleSeed,
      )
    val currentIndex =
      currentEntryId?.let { id -> effectiveOrder.indexOfFirst { it.entry.id == id } } ?: -1

    if (isAutoAdvance && repeatMode == RepeatMode.ONE) {
      return if (currentIndex >= 0) effectiveOrder[currentIndex] else effectiveOrder.first()
    }

    if (currentIndex < 0) return effectiveOrder.first()

    val nextIndex = currentIndex + 1
    return when {
      nextIndex < effectiveOrder.size -> effectiveOrder[nextIndex]
      repeatMode == RepeatMode.ALL -> effectiveOrder.first()
      else -> null
    }
  }

  fun previousEntry(
    canonicalQueue: List<QueueEntryWithMedia>,
    currentEntryId: Long?,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    shuffleSeed: Long,
  ): QueueEntryWithMedia? {
    if (canonicalQueue.isEmpty()) return null
    val effectiveOrder =
      buildEffectiveOrder(
        canonicalQueue = canonicalQueue,
        currentEntryId = currentEntryId,
        shuffleEnabled = shuffleEnabled,
        shuffleSeed = shuffleSeed,
      )
    val currentIndex =
      currentEntryId?.let { id -> effectiveOrder.indexOfFirst { it.entry.id == id } } ?: -1

    if (currentIndex < 0) return effectiveOrder.first()

    val prevIndex = currentIndex - 1
    return when {
      prevIndex >= 0 -> effectiveOrder[prevIndex]
      repeatMode == RepeatMode.ALL -> effectiveOrder.last()
      else -> null
    }
  }
}
