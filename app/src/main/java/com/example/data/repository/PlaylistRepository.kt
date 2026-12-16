package com.example.data.repository

import com.example.data.local.db.PlaylistDao
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistEntryEntity
import com.example.data.local.db.PlaylistEntryWithMedia
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.local.db.RepeatMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaylistRepository(private val playlistDao: PlaylistDao) {

  private val mutationMutex = Mutex()

  val playlistSummaries: Flow<List<PlaylistSummary>> = playlistDao.observePlaylistSummaries()

  val playlistThumbnails: Flow<Map<Long, List<PlaylistThumbnailRow>>> =
    playlistDao.observePlaylistThumbnails().map { rows ->
      rows.groupBy { it.playlistId }
        .mapValues { (_, items) ->
          val distinctThumbs = items.filter { !it.thumbnailPath.isNullOrBlank() }.distinctBy { it.thumbnailPath }
          if (distinctThumbs.size >= 4) {
            distinctThumbs.take(4)
          } else {
            (distinctThumbs + items.filter { it.thumbnailPath.isNullOrBlank() }).take(4)
          }
        }
    }

  fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = playlistDao.observePlaylist(playlistId)

  fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntryWithMedia>> =
    playlistDao.observePlaylistEntries(playlistId)

  suspend fun getPlaylistById(playlistId: Long): PlaylistEntity? =
    playlistDao.getPlaylistById(playlistId)

  suspend fun getPlaylistEntriesSync(playlistId: Long): List<PlaylistEntryEntity> =
    playlistDao.getPlaylistEntriesSync(playlistId)

  suspend fun createPlaylist(
    rawName: String,
    mediaIds: List<Long> = emptyList(),
    now: Long = System.currentTimeMillis(),
  ): PlaylistMutationResult =
    mutationMutex.withLock {
      val existing = playlistDao.getAllPlaylistsSync().map { it.id to it.name }
      val error = PlaylistNamePolicy.validate(rawName = rawName, existingPlaylists = existing)
      if (error != null) {
        return@withLock PlaylistMutationResult.ValidationError(error)
      }
      val cleanName = PlaylistNamePolicy.normalize(rawName)
      val id = playlistDao.createPlaylistWithMedia(name = cleanName, mediaIds = mediaIds, timestamp = now)
      PlaylistMutationResult.Success(id)
    }

  suspend fun renamePlaylist(
    playlistId: Long,
    newName: String,
    now: Long = System.currentTimeMillis(),
  ): PlaylistMutationResult =
    mutationMutex.withLock {
      val existing = playlistDao.getAllPlaylistsSync().map { it.id to it.name }
      val error =
        PlaylistNamePolicy.validate(
          rawName = newName,
          existingPlaylists = existing,
          ignorePlaylistId = playlistId,
        )
      if (error != null) {
        return@withLock PlaylistMutationResult.ValidationError(error)
      }
      val cleanName = PlaylistNamePolicy.normalize(newName)
      playlistDao.renamePlaylist(playlistId = playlistId, name = cleanName, updatedAt = now)
      PlaylistMutationResult.Success(playlistId)
    }

  suspend fun duplicatePlaylist(
    sourcePlaylistId: Long,
    now: Long = System.currentTimeMillis(),
  ): Long? =
    mutationMutex.withLock {
      val source = playlistDao.getPlaylistById(sourcePlaylistId) ?: return@withLock null
      val existingNames = playlistDao.getAllPlaylistsSync().map { it.name }
      val copyName = PlaylistNamePolicy.generateCopyName(source.name, existingNames)
      playlistDao.duplicatePlaylist(
        sourcePlaylistId = sourcePlaylistId,
        newName = copyName,
        timestamp = now,
      )
    }

  suspend fun appendMedia(
    playlistId: Long,
    mediaIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ): List<Long> =
    mutationMutex.withLock {
      playlistDao.appendMediaToPlaylist(playlistId, mediaIds, now)
    }

  suspend fun removeEntry(
    playlistId: Long,
    entryId: Long,
    now: Long = System.currentTimeMillis(),
  ) {
    removeEntries(playlistId = playlistId, entryIds = listOf(entryId), now = now)
  }

  suspend fun removeEntries(
    playlistId: Long,
    entryIds: Collection<Long>,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      playlistDao.removeEntriesAndReindex(
        playlistId = playlistId,
        entryIds = entryIds.toList(),
        updatedAt = now,
      )
    }

  suspend fun clearPlaylist(
    playlistId: Long,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      playlistDao.clearPlaylistAndTouch(playlistId = playlistId, updatedAt = now)
    }

  suspend fun deletePlaylist(playlistId: Long) =
    mutationMutex.withLock {
      playlistDao.deletePlaylist(playlistId)
    }

  suspend fun updatePlaylistPlaybackPrefs(
    playlistId: Long,
    repeatMode: RepeatMode,
    shufflePreference: Boolean,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      playlistDao.updatePlaylistPlaybackPrefs(
        playlistId = playlistId,
        repeatMode = repeatMode,
        shufflePreference = shufflePreference,
        updatedAt = now,
      )
    }

  suspend fun reorderEntries(
    playlistId: Long,
    orderedEntryIds: List<Long>,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      playlistDao.reorderPlaylistEntries(
        playlistId = playlistId,
        orderedEntryIds = orderedEntryIds,
        updatedAt = now,
      )
    }

  suspend fun moveEntry(
    playlistId: Long,
    fromIndex: Int,
    toIndex: Int,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      val current = playlistDao.getPlaylistEntriesSync(playlistId)
      val reordered = ReorderLogic.moveSingle(current, fromIndex, toIndex).map { it.id }
      playlistDao.reorderPlaylistEntries(playlistId, reordered, now)
    }

  suspend fun moveSelectedEntries(
    playlistId: Long,
    selectedEntryIds: Set<Long>,
    targetIndex: Int,
    anchorFromIndex: Int? = null,
    now: Long = System.currentTimeMillis(),
  ) =
    mutationMutex.withLock {
      val current = playlistDao.getPlaylistEntriesSync(playlistId)
      val reordered =
        ReorderLogic.moveGroup(
          items = current,
          selectedKeys = selectedEntryIds,
          targetIndex = targetIndex,
          anchorFromIndex = anchorFromIndex,
          keySelector = { it.id },
        ).map { it.id }
      playlistDao.reorderPlaylistEntries(playlistId, reordered, now)
    }
}
