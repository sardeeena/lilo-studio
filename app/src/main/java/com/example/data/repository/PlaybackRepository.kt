package com.example.data.repository

import com.example.data.local.db.PlaybackStateDao
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.QueueEntryWithVideo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PlaybackRepository(private val playbackStateDao: PlaybackStateDao) {

  val playbackState: Flow<PlaybackStateEntity> =
    playbackStateDao.observePlaybackState().map { it ?: PlaybackStateEntity() }

  val queue: Flow<List<QueueEntryWithVideo>> = playbackStateDao.observeQueue()

  suspend fun savePlaybackState(state: PlaybackStateEntity) {
    playbackStateDao.upsertPlaybackState(state)
  }

  suspend fun clearQueue() {
    playbackStateDao.clearQueue()
    val current = playbackStateDao.getPlaybackState() ?: PlaybackStateEntity()
    playbackStateDao.upsertPlaybackState(
      current.copy(currentEntryId = null, currentPosition = 0L)
    )
  }
}
