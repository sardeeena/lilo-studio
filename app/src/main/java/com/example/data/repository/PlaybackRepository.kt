package com.example.data.repository

import com.example.data.local.db.PlaybackStateDao
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistEntryEntity
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaybackRepository(private val playbackStateDao: PlaybackStateDao) {

  private val queueMutex = Mutex()

  val playbackState: Flow<PlaybackStateEntity> =
    playbackStateDao.observePlaybackState().map { it ?: PlaybackStateEntity() }

  val queue: Flow<List<QueueEntryWithMedia>> = playbackStateDao.observeQueue()

  suspend fun savePlaybackState(state: PlaybackStateEntity) =
    queueMutex.withLock {
      playbackStateDao.upsertPlaybackState(state)
    }

  suspend fun savePlaybackPosition(queueEntryId: Long, positionMs: Long) =
    queueMutex.withLock {
      val current = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
      playbackStateDao.upsertPlaybackState(
        current.copy(currentEntryId = queueEntryId, currentPosition = positionMs.coerceAtLeast(0L))
      )
    }

  suspend fun setCurrentQueueEntry(queueEntryId: Long?, positionMs: Long = 0L) =
    queueMutex.withLock {
      val current = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
      playbackStateDao.upsertPlaybackState(
        current.copy(currentEntryId = queueEntryId, currentPosition = positionMs.coerceAtLeast(0L))
      )
    }

  suspend fun setShuffleEnabled(enabled: Boolean) =
    queueMutex.withLock {
      val current = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
      playbackStateDao.upsertPlaybackState(current.copy(shuffleEnabled = enabled))
    }

  suspend fun setRepeatMode(mode: RepeatMode) =
    queueMutex.withLock {
      val current = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
      playbackStateDao.upsertPlaybackState(current.copy(repeatMode = mode))
    }

  suspend fun appendMedia(
    mediaIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      playbackStateDao.appendQueueItems(
        items = mediaIds.map { it to null },
        timestamp = now,
      )
    }

  suspend fun appendPlaylistEntries(
    entries: List<PlaylistEntryEntity>,
    activePlaylistId: Long? = null,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      val wasEmpty = playbackStateDao.getQueueSync().isEmpty()
      val ids =
        playbackStateDao.appendQueueItems(
          items = entries.map { it.mediaId to it.id },
          timestamp = now,
        )
      if (wasEmpty && activePlaylistId != null) {
        val state = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
        playbackStateDao.upsertPlaybackState(state.copy(activePlaylistId = activePlaylistId))
      }
      ids
    }

  suspend fun replaceWithPlaylistEntries(
    playlistId: Long,
    entries: List<PlaylistEntryEntity>,
    startIndex: Int = 0,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      playbackStateDao.replaceQueueWithItems(
        items = entries.map { it.mediaId to it.id },
        activePlaylistId = playlistId,
        startIndex = startIndex,
        timestamp = now,
      )
    }

  suspend fun playNextMedia(
    mediaIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      playbackStateDao.insertPlayNextItems(
        items = mediaIds.map { it to null },
        timestamp = now,
      )
    }

  suspend fun playNextPlaylistEntries(
    entries: List<PlaylistEntryEntity>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      playbackStateDao.insertPlayNextItems(
        items = entries.map { it.mediaId to it.id },
        timestamp = now,
      )
    }

  suspend fun removeQueueEntries(queueEntryIds: Collection<Long>) =
    queueMutex.withLock {
      playbackStateDao.removeQueueEntriesAndReindex(queueEntryIds.toList())
    }

  suspend fun duplicateQueueEntries(
    queueEntryIds: Set<Long>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    queueMutex.withLock {
      playbackStateDao.duplicateQueueEntriesAndReindex(queueEntryIds, now)
    }

  suspend fun reorderQueue(orderedQueueIds: List<Long>) =
    queueMutex.withLock {
      playbackStateDao.reorderQueueEntries(orderedQueueIds)
    }

  suspend fun moveQueueEntry(fromIndex: Int, toIndex: Int) =
    queueMutex.withLock {
      val current = playbackStateDao.getQueueSync()
      val reordered = ReorderLogic.moveSingle(current, fromIndex, toIndex).map { it.id }
      playbackStateDao.reorderQueueEntries(reordered)
    }

  suspend fun moveSelectedQueueEntries(
    selectedQueueIds: Set<Long>,
    targetIndex: Int,
    anchorFromIndex: Int? = null,
  ) =
    queueMutex.withLock {
      val current = playbackStateDao.getQueueSync()
      val reordered =
        ReorderLogic.moveGroup(
          items = current,
          selectedKeys = selectedQueueIds,
          targetIndex = targetIndex,
          anchorFromIndex = anchorFromIndex,
          keySelector = { it.id },
        ).map { it.id }
      playbackStateDao.reorderQueueEntries(reordered)
    }

  suspend fun clearQueue() =
    queueMutex.withLock {
      playbackStateDao.clearQueueAndResetState()
    }
}
