package com.example.data.repository

import com.example.data.local.db.PlaylistDao
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistEntryWithMedia
import com.example.data.local.db.PlaylistSummary
import kotlinx.coroutines.flow.Flow

class PlaylistRepository(private val playlistDao: PlaylistDao) {

  val playlistSummaries: Flow<List<PlaylistSummary>> = playlistDao.observePlaylistSummaries()

  fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = playlistDao.observePlaylist(playlistId)

  fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntryWithMedia>> =
    playlistDao.observePlaylistEntries(playlistId)

  suspend fun createPlaylist(name: String, now: Long = System.currentTimeMillis()): Long {
    val trimmed = name.trim().ifEmpty { "Untitled Playlist" }
    return playlistDao.insertPlaylist(
      PlaylistEntity(
        name = trimmed,
        createdAt = now,
        updatedAt = now,
      )
    )
  }

  suspend fun renamePlaylist(playlistId: Long, newName: String, now: Long = System.currentTimeMillis()) {
    val trimmed = newName.trim()
    if (trimmed.isNotEmpty()) {
      playlistDao.renamePlaylist(playlistId = playlistId, name = trimmed, updatedAt = now)
    }
  }

  suspend fun appendMedia(
    playlistId: Long,
    mediaIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> = playlistDao.appendMediaToPlaylist(playlistId, mediaIds, now)

  suspend fun deletePlaylist(playlistId: Long) {
    playlistDao.deletePlaylist(playlistId)
  }

  suspend fun reorderEntries(
    playlistId: Long,
    orderedEntryIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ) {
    playlistDao.reorderPlaylistEntries(
      playlistId = playlistId,
      orderedEntryIds = orderedEntryIds,
      updatedAt = now,
    )
  }
}
