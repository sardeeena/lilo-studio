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

  @Query("DELETE FROM media_items WHERE id = :mediaId")
  suspend fun deleteById(mediaId: Long)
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
}

@Dao
interface PlaylistDao {

  @Query(
    """
    SELECT p.*,
           COUNT(pe.id) AS entry_count,
           COALESCE(SUM(m.duration), 0) AS total_duration,
           COALESCE(SUM(CASE WHEN m.media_type = 'AUDIO' THEN 1 ELSE 0 END), 0) AS audio_count,
           COALESCE(SUM(CASE WHEN m.media_type = 'VIDEO' THEN 1 ELSE 0 END), 0) AS video_count
    FROM playlists p
    LEFT JOIN playlist_entries pe ON p.id = pe.playlist_id
    LEFT JOIN media_items m ON pe.media_id = m.id
    GROUP BY p.id
    ORDER BY p.updated_at DESC
    """
  )
  fun observePlaylistSummaries(): Flow<List<PlaylistSummary>>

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

  @Query("DELETE FROM playlist_entries WHERE playlist_id = :playlistId")
  suspend fun clearPlaylistEntries(playlistId: Long)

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
    orderedEntryIds.forEachIndexed { index, entryId ->
      updateEntryPosition(entryId = entryId, position = index)
    }
    touchPlaylist(playlistId, updatedAt)
  }

  @Transaction
  suspend fun removeEntryAndReindex(playlistId: Long, entryId: Long, updatedAt: Long) {
    deleteEntryById(entryId)
    val remaining = getPlaylistEntriesSync(playlistId)
    remaining.forEachIndexed { index, entry ->
      if (entry.position != index) {
        updateEntryPosition(entryId = entry.id, position = index)
      }
    }
    touchPlaylist(playlistId, updatedAt)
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

  @Insert
  suspend fun insertQueueEntries(entries: List<QueueEntryEntity>): List<Long>

  @Query("UPDATE queue_entries SET position = :position WHERE id = :queueEntryId")
  suspend fun updateQueueEntryPosition(queueEntryId: Long, position: Int)

  @Query("DELETE FROM queue_entries WHERE id = :queueEntryId")
  suspend fun deleteQueueEntry(queueEntryId: Long)

  @Query("DELETE FROM queue_entries")
  suspend fun clearQueue()

  @Transaction
  suspend fun replaceQueue(entries: List<QueueEntryEntity>) {
    clearQueue()
    if (entries.isNotEmpty()) {
      insertQueueEntries(entries)
    }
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

  @Query("DELETE FROM playback_history")
  suspend fun clearHistory()
}
