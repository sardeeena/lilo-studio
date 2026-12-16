package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {

  @Query("SELECT * FROM videos ORDER BY date_added DESC")
  fun observeAllVideos(): Flow<List<VideoEntity>>

  @Query("SELECT * FROM videos ORDER BY date_added DESC LIMIT :limit")
  fun observeRecentlyAdded(limit: Int = 10): Flow<List<VideoEntity>>

  @Query("SELECT * FROM videos WHERE id = :videoId")
  suspend fun getById(videoId: Long): VideoEntity?

  @Query("SELECT * FROM videos WHERE content_uri = :contentUri")
  suspend fun getByContentUri(contentUri: String): VideoEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(video: VideoEntity): Long

  @Update
  suspend fun update(video: VideoEntity)

  @Query("UPDATE videos SET availability_status = :status WHERE id = :videoId")
  suspend fun updateAvailability(videoId: Long, status: VideoAvailability)

  @Query("DELETE FROM videos WHERE id = :videoId")
  suspend fun deleteById(videoId: Long)
}

@Dao
interface PlaylistDao {

  @Query(
    """
    SELECT p.*,
           COUNT(pe.id) AS entry_count,
           COALESCE(SUM(v.duration), 0) AS total_duration
    FROM playlists p
    LEFT JOIN playlist_entries pe ON p.id = pe.playlist_id
    LEFT JOIN videos v ON pe.video_id = v.id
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
  fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntryWithVideo>>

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
  suspend fun appendVideosToPlaylist(
    playlistId: Long,
    videoIds: List<Long>,
    timestamp: Long,
  ): List<Long> {
    if (videoIds.isEmpty()) return emptyList()
    var nextPosition = getMaxPosition(playlistId) + 1
    val entries =
      videoIds.map { videoId ->
        PlaylistEntryEntity(
          playlistId = playlistId,
          videoId = videoId,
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
  fun observeQueue(): Flow<List<QueueEntryWithVideo>>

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
  fun observeFavorites(): Flow<List<FavoriteWithVideo>>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE video_id = :videoId)")
  fun observeIsFavorite(videoId: Long): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun addFavorite(favorite: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE video_id = :videoId")
  suspend fun removeFavorite(videoId: Long)
}

@Dao
interface HistoryDao {

  @Transaction
  @Query("SELECT * FROM playback_history ORDER BY last_played_at DESC")
  fun observeHistory(): Flow<List<HistoryWithVideo>>

  @Transaction
  @Query("SELECT * FROM playback_history WHERE last_position > 0 ORDER BY last_played_at DESC LIMIT :limit")
  fun observeContinueWatching(limit: Int = 10): Flow<List<HistoryWithVideo>>

  @Transaction
  @Query("SELECT * FROM playback_history ORDER BY last_played_at DESC LIMIT :limit")
  fun observeRecentlyPlayed(limit: Int = 10): Flow<List<HistoryWithVideo>>

  @Query("SELECT * FROM playback_history WHERE video_id = :videoId")
  suspend fun getHistoryForVideo(videoId: Long): PlaybackHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertHistory(entry: PlaybackHistoryEntity)

  @Query("DELETE FROM playback_history WHERE video_id = :videoId")
  suspend fun deleteHistoryForVideo(videoId: Long)

  @Query("DELETE FROM playback_history")
  suspend fun clearHistory()
}
