package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaItemDao {

  @Query("SELECT * FROM media_items ORDER BY date_added DESC")
  fun observeAllMedia(): Flow<List<MediaItemEntity>>

  @Query("SELECT * FROM media_items WHERE media_type = :mediaType ORDER BY date_added DESC")
  fun observeMediaByType(mediaType: MediaType): Flow<List<MediaItemEntity>>

  @Query("SELECT * FROM media_items WHERE media_type = 'AUDIO' ORDER BY date_added DESC")
  fun observeAudioOnly(): Flow<List<MediaItemEntity>>

  @Query("SELECT * FROM media_items WHERE media_type = 'VIDEO' ORDER BY date_added DESC")
  fun observeVideoOnly(): Flow<List<MediaItemEntity>>

  @Query("SELECT * FROM media_items ORDER BY date_added DESC LIMIT :limit")
  fun observeRecentlyAdded(limit: Int = 10): Flow<List<MediaItemEntity>>

  @Query(
    """
    SELECT * FROM media_items
    WHERE display_name LIKE '%' || :query || '%'
       OR COALESCE(track_title, '') LIKE '%' || :query || '%'
       OR COALESCE(artist, '') LIKE '%' || :query || '%'
       OR COALESCE(album, '') LIKE '%' || :query || '%'
    ORDER BY date_added DESC
    """
  )
  fun searchMedia(query: String): Flow<List<MediaItemEntity>>

  @Query(
    """
    SELECT * FROM media_items
    WHERE media_type = :mediaType
      AND (
        display_name LIKE '%' || :query || '%'
        OR COALESCE(track_title, '') LIKE '%' || :query || '%'
        OR COALESCE(artist, '') LIKE '%' || :query || '%'
        OR COALESCE(album, '') LIKE '%' || :query || '%'
      )
    ORDER BY date_added DESC
    """
  )
  fun searchMediaByType(query: String, mediaType: MediaType): Flow<List<MediaItemEntity>>

  @Query("SELECT * FROM media_items WHERE id = :mediaId")
  suspend fun getById(mediaId: Long): MediaItemEntity?

  @Query("SELECT * FROM media_items WHERE id = :mediaId")
  fun observeById(mediaId: Long): Flow<MediaItemEntity?>

  @Query("SELECT * FROM media_items WHERE content_uri = :contentUri")
  suspend fun getByContentUri(contentUri: String): MediaItemEntity?

  @Query("SELECT * FROM media_items WHERE source_tree_uri = :treeUri")
  suspend fun getBySourceTreeUri(treeUri: String): List<MediaItemEntity>

  @Query("SELECT * FROM media_items WHERE source_tree_uri IS NULL")
  suspend fun getStandaloneMedia(): List<MediaItemEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(item: MediaItemEntity): Long

  @Update
  suspend fun update(item: MediaItemEntity)

  @Transaction
  suspend fun upsertPreservingIdentity(item: MediaItemEntity): Long {
    val existing = getByContentUri(item.contentUri)
    return if (existing == null) {
      insertIgnore(item)
    } else {
      update(
        item.copy(
          id = existing.id,
          dateAdded = existing.dateAdded,
          thumbnailPath = item.thumbnailPath ?: existing.thumbnailPath,
          folderOrder = existing.folderOrder,
        )
      )
      existing.id
    }
  }

  @Query("UPDATE media_items SET availability_status = :status WHERE id = :mediaId")
  suspend fun updateAvailability(mediaId: Long, status: MediaAvailability)

  @Query("UPDATE media_items SET availability_status = :status WHERE source_tree_uri = :treeUri")
  suspend fun updateAvailabilityForFolder(treeUri: String, status: MediaAvailability)

  @Query("UPDATE media_items SET thumbnail_path = :thumbnailPath WHERE id = :mediaId")
  suspend fun updateThumbnailPath(mediaId: Long, thumbnailPath: String?)

  @Query("UPDATE media_items SET folder_order = :position WHERE id = :mediaId AND source_tree_uri = :treeUri")
  suspend fun updateFolderOrder(mediaId: Long, treeUri: String, position: Int)

  @Transaction
  suspend fun reorderFolderMedia(treeUri: String, orderedMediaIds: List<Long>) {
    orderedMediaIds.forEachIndexed { index, mediaId ->
      updateFolderOrder(mediaId = mediaId, treeUri = treeUri, position = index)
    }
  }

  @Query("DELETE FROM media_items WHERE id = :mediaId")
  suspend fun deleteById(mediaId: Long)

  @Query("DELETE FROM media_items WHERE source_tree_uri = :treeUri")
  suspend fun deleteBySourceTreeUri(treeUri: String)

  @Query("DELETE FROM media_items")
  suspend fun clearAllMedia()
}

@Dao
interface MediaFolderDao {

  @Query("SELECT * FROM media_folders ORDER BY added_at DESC")
  fun observeAllFolders(): Flow<List<MediaFolderEntity>>

  @Query("SELECT * FROM media_folders ORDER BY added_at DESC")
  suspend fun getAllFoldersSync(): List<MediaFolderEntity>

  @Query("SELECT * FROM media_folders WHERE id = :folderId")
  suspend fun getById(folderId: Long): MediaFolderEntity?

  @Query("SELECT * FROM media_folders WHERE tree_uri = :treeUri")
  suspend fun getByTreeUri(treeUri: String): MediaFolderEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(folder: MediaFolderEntity): Long

  @Update
  suspend fun update(folder: MediaFolderEntity)

  @Transaction
  suspend fun upsertFolder(folder: MediaFolderEntity): Long {
    val existing = getByTreeUri(folder.treeUri)
    return if (existing == null) {
      insertIgnore(folder)
    } else {
      update(folder.copy(id = existing.id, addedAt = existing.addedAt))
      existing.id
    }
  }

  @Query("UPDATE media_folders SET status = :status, last_scanned_at = :scannedAt WHERE id = :folderId")
  suspend fun updateStatus(folderId: Long, status: MediaAvailability, scannedAt: Long)

  @Query("DELETE FROM media_folders WHERE id = :folderId")
  suspend fun deleteById(folderId: Long)

  @Query("DELETE FROM media_folders")
  suspend fun clearAllFolders()
}

@Dao
interface PlaylistDao {

  @Query(
    """
    SELECT p.*,
           (SELECT COUNT(*) FROM playlist_entries pe WHERE pe.playlist_id = p.id) AS entry_count,
           COALESCE((
             SELECT SUM(m.duration)
             FROM playlist_entries pe
             INNER JOIN media_items m ON m.id = pe.media_id
             WHERE pe.playlist_id = p.id
           ), 0) AS total_duration,
           (SELECT COUNT(*)
            FROM playlist_entries pe
            INNER JOIN media_items m ON m.id = pe.media_id
            WHERE pe.playlist_id = p.id AND m.media_type = 'AUDIO') AS audio_count,
           (SELECT COUNT(*)
            FROM playlist_entries pe
            INNER JOIN media_items m ON m.id = pe.media_id
            WHERE pe.playlist_id = p.id AND m.media_type = 'VIDEO') AS video_count
    FROM playlists p
    ORDER BY p.updated_at DESC, p.id DESC
    """
  )
  fun observePlaylistSummaries(): Flow<List<PlaylistSummary>>

  @Query(
    """
    SELECT pe.playlist_id AS playlist_id,
           m.thumbnail_path AS thumbnail_path,
           m.media_type AS media_type
    FROM playlist_entries pe
    INNER JOIN media_items m ON pe.media_id = m.id
    ORDER BY pe.playlist_id ASC, pe.position ASC
    """
  )
  fun observePlaylistThumbnails(): Flow<List<PlaylistThumbnailRow>>

  @Query("SELECT * FROM playlists ORDER BY updated_at DESC")
  suspend fun getAllPlaylistsSync(): List<PlaylistEntity>

  @Query("SELECT * FROM playlists WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
  suspend fun findByNameIgnoreCase(name: String): PlaylistEntity?

  @Query("SELECT * FROM playlists WHERE id = :playlistId")
  fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?>

  @Query("SELECT * FROM playlists WHERE id = :playlistId")
  suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

  @Transaction
  @Query("SELECT * FROM playlist_entries WHERE playlist_id = :playlistId ORDER BY position ASC")
  fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntryWithMedia>>

  @Query("SELECT * FROM playlist_entries WHERE playlist_id = :playlistId ORDER BY position ASC")
  suspend fun getPlaylistEntriesSync(playlistId: Long): List<PlaylistEntryEntity>

  @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_entries WHERE playlist_id = :playlistId")
  suspend fun getMaxPosition(playlistId: Long): Int

  @Insert
  suspend fun insertPlaylist(playlist: PlaylistEntity): Long

  @Update
  suspend fun updatePlaylist(playlist: PlaylistEntity)

  @Query("UPDATE playlists SET name = :name, updated_at = :updatedAt WHERE id = :playlistId")
  suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long)

  @Query(
    """
    UPDATE playlists
    SET repeat_mode = :repeatMode,
        shuffle_preference = :shufflePreference,
        updated_at = :updatedAt
    WHERE id = :playlistId
    """
  )
  suspend fun updatePlaylistPlaybackPrefs(
    playlistId: Long,
    repeatMode: RepeatMode,
    shufflePreference: Boolean,
    updatedAt: Long,
  )

  @Query("UPDATE playlists SET updated_at = :updatedAt WHERE id = :playlistId")
  suspend fun touchPlaylist(playlistId: Long, updatedAt: Long)

  @Query("DELETE FROM playlists WHERE id = :playlistId")
  suspend fun deletePlaylist(playlistId: Long)

  @Insert
  suspend fun insertEntry(entry: PlaylistEntryEntity): Long

  @Insert
  suspend fun insertEntries(entries: List<PlaylistEntryEntity>): List<Long>

  @Query("UPDATE playlist_entries SET position = :position WHERE id = :entryId")
  suspend fun updateEntryPosition(entryId: Long, position: Int)

  @Query("DELETE FROM playlist_entries WHERE id = :entryId")
  suspend fun deleteEntryById(entryId: Long)

  @Query("DELETE FROM playlist_entries WHERE playlist_id = :playlistId AND id IN (:entryIds)")
  suspend fun deleteEntriesByIds(playlistId: Long, entryIds: List<Long>)

  @Query("DELETE FROM playlist_entries WHERE playlist_id = :playlistId")
  suspend fun clearPlaylistEntries(playlistId: Long)

  @Transaction
  suspend fun clearPlaylistAndTouch(playlistId: Long, updatedAt: Long) {
    clearPlaylistEntries(playlistId)
    touchPlaylist(playlistId, updatedAt)
  }

  @Transaction
  suspend fun createPlaylistWithMedia(
    name: String,
    mediaIds: List<Long>,
    timestamp: Long,
  ): Long {
    val playlistId =
      insertPlaylist(
        PlaylistEntity(
          name = name,
          createdAt = timestamp,
          updatedAt = timestamp,
        )
      )
    if (mediaIds.isNotEmpty()) {
      appendMediaToPlaylist(playlistId = playlistId, mediaIds = mediaIds, timestamp = timestamp)
    }
    return playlistId
  }

  @Transaction
  suspend fun appendMediaToPlaylist(
    playlistId: Long,
    mediaIds: List<Long>,
    timestamp: Long,
  ): List<Long> {
    if (mediaIds.isEmpty()) return emptyList()
    var nextPosition = getMaxPosition(playlistId) + 1
    val entries =
      mediaIds.map { mediaId ->
        PlaylistEntryEntity(
          playlistId = playlistId,
          mediaId = mediaId,
          position = nextPosition++,
          addedAt = timestamp,
        )
      }
    val insertedIds = insertEntries(entries)
    touchPlaylist(playlistId, timestamp)
    return insertedIds
  }

  @Transaction
  suspend fun reorderPlaylistEntries(
    playlistId: Long,
    orderedEntryIds: List<Long>,
    updatedAt: Long,
  ) {
    val currentEntries = getPlaylistEntriesSync(playlistId)
    if (currentEntries.isEmpty()) return
    val currentById = currentEntries.associateBy { it.id }
    val orderedSet = orderedEntryIds.distinct().filter { it in currentById }
    val missingTail = currentEntries.filter { it.id !in orderedSet }.map { it.id }
    val finalOrder = orderedSet + missingTail
    finalOrder.forEachIndexed { index, entryId ->
      val currentPos = currentById[entryId]?.position
      if (currentPos != index) {
        updateEntryPosition(entryId = entryId, position = index)
      }
    }
    touchPlaylist(playlistId, updatedAt)
  }

  @Transaction
  suspend fun removeEntryAndReindex(playlistId: Long, entryId: Long, updatedAt: Long) {
    removeEntriesAndReindex(playlistId = playlistId, entryIds = listOf(entryId), updatedAt = updatedAt)
  }

  @Transaction
  suspend fun removeEntriesAndReindex(
    playlistId: Long,
    entryIds: List<Long>,
    updatedAt: Long,
  ) {
    if (entryIds.isEmpty()) return
    entryIds.distinct().chunked(500).forEach { chunk ->
      deleteEntriesByIds(playlistId = playlistId, entryIds = chunk)
    }
    val remaining = getPlaylistEntriesSync(playlistId)
    remaining.forEachIndexed { index, entry ->
      if (entry.position != index) {
        updateEntryPosition(entryId = entry.id, position = index)
      }
    }
    touchPlaylist(playlistId, updatedAt)
  }

  @Transaction
  suspend fun duplicatePlaylist(
    sourcePlaylistId: Long,
    newName: String,
    timestamp: Long,
  ): Long? {
    val source = getPlaylistById(sourcePlaylistId) ?: return null
    val sourceEntries = getPlaylistEntriesSync(sourcePlaylistId)
    val newPlaylistId =
      insertPlaylist(
        PlaylistEntity(
          name = newName,
          createdAt = timestamp,
          updatedAt = timestamp,
          repeatMode = source.repeatMode,
          shufflePreference = source.shufflePreference,
        )
      )
    if (sourceEntries.isNotEmpty()) {
      val copied =
        sourceEntries.mapIndexed { index, entry ->
          PlaylistEntryEntity(
            playlistId = newPlaylistId,
            mediaId = entry.mediaId,
            position = index,
            addedAt = timestamp,
          )
        }
      insertEntries(copied)
    }
    return newPlaylistId
  }
}

@Dao
interface PlaybackStateDao {

  @Query("SELECT * FROM playback_state WHERE id = ${PlaybackStateEntity.SINGLETON_ID}")
  fun observePlaybackState(): Flow<PlaybackStateEntity?>

  @Query("SELECT * FROM playback_state WHERE id = ${PlaybackStateEntity.SINGLETON_ID}")
  suspend fun getPlaybackState(): PlaybackStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPlaybackState(state: PlaybackStateEntity)

  @Transaction
  @Query("SELECT * FROM queue_entries ORDER BY position ASC")
  fun observeQueue(): Flow<List<QueueEntryWithMedia>>

  @Query("SELECT * FROM queue_entries ORDER BY position ASC")
  suspend fun getQueueSync(): List<QueueEntryEntity>

  @Query("SELECT COALESCE(MAX(position), -1) FROM queue_entries")
  suspend fun getMaxQueuePosition(): Int

  @Insert
  suspend fun insertQueueEntries(entries: List<QueueEntryEntity>): List<Long>

  @Query("UPDATE queue_entries SET position = :position WHERE id = :queueEntryId")
  suspend fun updateQueueEntryPosition(queueEntryId: Long, position: Int)

  @Query("DELETE FROM queue_entries WHERE id = :queueEntryId")
  suspend fun deleteQueueEntry(queueEntryId: Long)

  @Query("DELETE FROM queue_entries WHERE id IN (:queueEntryIds)")
  suspend fun deleteQueueEntriesByIds(queueEntryIds: List<Long>)

  @Query("DELETE FROM queue_entries")
  suspend fun clearQueue()

  @Transaction
  suspend fun replaceQueue(entries: List<QueueEntryEntity>) {
    clearQueue()
    if (entries.isNotEmpty()) {
      insertQueueEntries(entries)
    }
  }

  @Transaction
  suspend fun appendQueueItems(
    items: List<Pair<Long, Long?>>,
    timestamp: Long,
  ): List<Long> {
    if (items.isEmpty()) return emptyList()
    var nextPosition = getMaxQueuePosition() + 1
    val entities =
      items.map { (mediaId, sourcePlaylistEntryId) ->
        QueueEntryEntity(
          mediaId = mediaId,
          sourcePlaylistEntryId = sourcePlaylistEntryId,
          position = nextPosition++,
          addedAt = timestamp,
        )
      }
    val insertedIds = insertQueueEntries(entities)
    val state = getPlaybackState() ?: PlaybackStateEntity()
    if (state.currentEntryId == null && insertedIds.isNotEmpty()) {
      upsertPlaybackState(state.copy(currentEntryId = insertedIds.first(), currentPosition = 0L))
    }
    return insertedIds
  }

  @Transaction
  suspend fun insertPlayNextItems(
    items: List<Pair<Long, Long?>>,
    timestamp: Long,
  ): List<Long> {
    if (items.isEmpty()) return emptyList()
    val currentQueue = getQueueSync()
    val currentState = getPlaybackState() ?: PlaybackStateEntity()
    val activeId = currentState.currentEntryId
    val activeIdx = activeId?.let { id -> currentQueue.indexOfFirst { it.id == id } } ?: -1
    val insertIndex = if (activeIdx >= 0) activeIdx + 1 else 0

    // Shift existing entries starting at insertIndex to make room cleanly while preserving IDs
    for (i in currentQueue.lastIndex downTo insertIndex) {
      val entry = currentQueue[i]
      val targetPos = i + items.size
      if (entry.position != targetPos) {
        updateQueueEntryPosition(entry.id, targetPos)
      }
    }

    val newEntities =
      items.mapIndexed { offset, (mediaId, sourcePlaylistEntryId) ->
        QueueEntryEntity(
          mediaId = mediaId,
          sourcePlaylistEntryId = sourcePlaylistEntryId,
          position = insertIndex + offset,
          addedAt = timestamp,
        )
      }
    val insertedIds = insertQueueEntries(newEntities)
    if (activeIdx < 0 && insertedIds.isNotEmpty()) {
      upsertPlaybackState(
        currentState.copy(currentEntryId = insertedIds.first(), currentPosition = 0L)
      )
    }
    return insertedIds
  }

  @Transaction
  suspend fun reorderQueueEntries(orderedQueueIds: List<Long>) {
    val currentQueue = getQueueSync()
    if (currentQueue.isEmpty()) return
    val currentById = currentQueue.associateBy { it.id }
    val orderedSet = orderedQueueIds.distinct().filter { it in currentById }
    val missingTail = currentQueue.filter { it.id !in orderedSet }.map { it.id }
    val finalOrder = orderedSet + missingTail
    finalOrder.forEachIndexed { index, queueId ->
      val currentPos = currentById[queueId]?.position
      if (currentPos != index) {
        updateQueueEntryPosition(queueEntryId = queueId, position = index)
      }
    }
  }

  @Transaction
  suspend fun removeQueueEntriesAndReindex(queueEntryIds: List<Long>) {
    if (queueEntryIds.isEmpty()) return
    val state = getPlaybackState() ?: PlaybackStateEntity()
    val oldQueue = getQueueSync()
    val deleteSet = queueEntryIds.toSet()

    val nextCurrentEntryId =
      if (state.currentEntryId != null && state.currentEntryId in deleteSet) {
        val oldIdx = oldQueue.indexOfFirst { it.id == state.currentEntryId }
        val forward =
          if (oldIdx >= 0) {
            oldQueue.drop(oldIdx + 1).firstOrNull { it.id !in deleteSet }
          } else {
            null
          }
        forward?.id ?: oldQueue.firstOrNull { it.id !in deleteSet }?.id
      } else {
        state.currentEntryId
      }

    queueEntryIds.distinct().chunked(500).forEach { chunk ->
      deleteQueueEntriesByIds(chunk)
    }
    val remaining = getQueueSync()
    remaining.forEachIndexed { index, entry ->
      if (entry.position != index) {
        updateQueueEntryPosition(queueEntryId = entry.id, position = index)
      }
    }
    if (nextCurrentEntryId != state.currentEntryId) {
      upsertPlaybackState(
        state.copy(
          currentEntryId = nextCurrentEntryId,
          currentPosition = 0L,
        )
      )
    }
  }

  @Transaction
  suspend fun duplicateQueueEntriesAndReindex(
    queueEntryIds: Set<Long>,
    timestamp: Long,
  ): List<Long> {
    if (queueEntryIds.isEmpty()) return emptyList()
    val currentQueue = getQueueSync()
    if (currentQueue.isEmpty()) return emptyList()

    var extraOffset = 0
    val updatedExistingPositions = mutableListOf<Pair<Long, Int>>()
    val newCopies = mutableListOf<QueueEntryEntity>()

    currentQueue.forEachIndexed { originalIdx, existing ->
      val newExistingPos = originalIdx + extraOffset
      if (existing.position != newExistingPos) {
        updatedExistingPositions += existing.id to newExistingPos
      }
      if (existing.id in queueEntryIds) {
        extraOffset++
        newCopies +=
          QueueEntryEntity(
            mediaId = existing.mediaId,
            sourcePlaylistEntryId = existing.sourcePlaylistEntryId,
            position = originalIdx + extraOffset,
            addedAt = timestamp,
          )
      }
    }

    if (newCopies.isEmpty()) return emptyList()
    for ((id, newPos) in updatedExistingPositions.asReversed()) {
      updateQueueEntryPosition(queueEntryId = id, position = newPos)
    }
    return insertQueueEntries(newCopies)
  }

  @Transaction
  suspend fun replaceQueueWithItems(
    items: List<Pair<Long, Long?>>,
    activePlaylistId: Long?,
    startIndex: Int,
    timestamp: Long,
  ): List<Long> {
    clearQueue()
    val entities =
      items.mapIndexed { index, (mediaId, sourcePlaylistEntryId) ->
        QueueEntryEntity(
          mediaId = mediaId,
          sourcePlaylistEntryId = sourcePlaylistEntryId,
          position = index,
          addedAt = timestamp,
        )
      }
    val insertedIds = if (entities.isNotEmpty()) insertQueueEntries(entities) else emptyList()
    val current = getPlaybackState() ?: PlaybackStateEntity()
    val newCurrentId = insertedIds.getOrNull(startIndex) ?: insertedIds.firstOrNull()
    upsertPlaybackState(
      current.copy(
        activePlaylistId = activePlaylistId,
        currentEntryId = newCurrentId,
        currentPosition = 0L,
      )
    )
    return insertedIds
  }

  @Transaction
  suspend fun clearQueueAndResetState() {
    clearQueue()
    val current = getPlaybackState() ?: PlaybackStateEntity()
    upsertPlaybackState(
      current.copy(
        activePlaylistId = null,
        currentEntryId = null,
        currentPosition = 0L,
      )
    )
  }
}

@Dao
interface FavoriteDao {

  @Transaction
  @Query("SELECT * FROM favorites ORDER BY created_at DESC")
  fun observeFavorites(): Flow<List<FavoriteWithMedia>>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE media_id = :mediaId)")
  fun observeIsFavorite(mediaId: Long): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun addFavorite(favorite: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE media_id = :mediaId")
  suspend fun removeFavorite(mediaId: Long)
}

@Dao
interface HistoryDao {

  @Transaction
  @Query("SELECT * FROM playback_history ORDER BY last_played_at DESC")
  fun observeHistory(): Flow<List<HistoryWithMedia>>

  @Transaction
  @Query("SELECT * FROM playback_history WHERE last_position > 0 ORDER BY last_played_at DESC LIMIT :limit")
  fun observeContinueWatching(limit: Int = 10): Flow<List<HistoryWithMedia>>

  @Transaction
  @Query("SELECT * FROM playback_history ORDER BY last_played_at DESC LIMIT :limit")
  fun observeRecentlyPlayed(limit: Int = 10): Flow<List<HistoryWithMedia>>

  @Query("SELECT * FROM playback_history WHERE media_id = :mediaId")
  suspend fun getHistoryForMedia(mediaId: Long): PlaybackHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(entry: PlaybackHistoryEntity)

  @Query("DELETE FROM playback_history WHERE media_id = :mediaId")
  suspend fun deleteHistoryForMedia(mediaId: Long)

  @Query("UPDATE playback_history SET last_position = 0")
  suspend fun clearResumePositions()

  @Query("DELETE FROM playback_history")
  suspend fun clearHistory()
}
