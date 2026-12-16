package com.example.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "media_items",
  indices = [
    Index(value = ["content_uri"], unique = true),
    Index(value = ["media_type"]),
    Index(value = ["date_added"]),
  ],
)
data class MediaItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "content_uri") val contentUri: String,
  @ColumnInfo(name = "display_name") val displayName: String,
  @ColumnInfo(name = "media_type") val mediaType: MediaType,
  @ColumnInfo(name = "mime_type") val mimeType: String? = null,
  @ColumnInfo(name = "duration") val duration: Long = 0L,
  @ColumnInfo(name = "size") val size: Long = 0L,
  @ColumnInfo(name = "date_added") val dateAdded: Long,
  @ColumnInfo(name = "last_modified") val lastModified: Long,
  @ColumnInfo(name = "availability_status")
  val availabilityStatus: MediaAvailability = MediaAvailability.AVAILABLE,
  @ColumnInfo(name = "width") val width: Int = 0,
  @ColumnInfo(name = "height") val height: Int = 0,
  @ColumnInfo(name = "artist") val artist: String? = null,
  @ColumnInfo(name = "album") val album: String? = null,
  @ColumnInfo(name = "track_title") val trackTitle: String? = null,
  @ColumnInfo(name = "source_tree_uri") val sourceTreeUri: String? = null,
  @ColumnInfo(name = "thumbnail_path") val thumbnailPath: String? = null,
  @ColumnInfo(name = "folder_order", defaultValue = "0") val folderOrder: Int = 0,
  @ColumnInfo(name = "folder_path", defaultValue = "''") val folderPath: String = "",
)

@Entity(
  tableName = "media_folders",
  indices = [Index(value = ["tree_uri"], unique = true)],
)
data class MediaFolderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "tree_uri") val treeUri: String,
  @ColumnInfo(name = "display_name") val displayName: String,
  @ColumnInfo(name = "added_at") val addedAt: Long,
  @ColumnInfo(name = "last_scanned_at") val lastScannedAt: Long? = null,
  @ColumnInfo(name = "status") val status: MediaAvailability = MediaAvailability.AVAILABLE,
  @ColumnInfo(name = "item_count") val itemCount: Int = 0,
)

@Entity(
  tableName = "playlists",
  indices = [Index(value = ["updated_at"])],
)
data class PlaylistEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "repeat_mode") val repeatMode: RepeatMode = RepeatMode.OFF,
  @ColumnInfo(name = "shuffle_preference") val shufflePreference: Boolean = false,
)

@Entity(
  tableName = "playlist_entries",
  foreignKeys = [
    ForeignKey(
      entity = PlaylistEntity::class,
      parentColumns = ["id"],
      childColumns = ["playlist_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = MediaItemEntity::class,
      parentColumns = ["id"],
      childColumns = ["media_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["playlist_id", "position"]),
    Index(value = ["media_id"]),
  ],
)
data class PlaylistEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "playlist_id") val playlistId: Long,
  @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "position") val position: Int,
  @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
  tableName = "queue_entries",
  foreignKeys = [
    ForeignKey(
      entity = MediaItemEntity::class,
      parentColumns = ["id"],
      childColumns = ["media_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["position"]),
    Index(value = ["media_id"]),
  ],
)
data class QueueEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "source_playlist_entry_id") val sourcePlaylistEntryId: Long? = null,
  @ColumnInfo(name = "position") val position: Int,
  @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
  tableName = "playback_state",
  foreignKeys = [
    ForeignKey(
      entity = PlaylistEntity::class,
      parentColumns = ["id"],
      childColumns = ["active_playlist_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
    ForeignKey(
      entity = QueueEntryEntity::class,
      parentColumns = ["id"],
      childColumns = ["current_entry_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["active_playlist_id"]),
    Index(value = ["current_entry_id"]),
  ],
)
data class PlaybackStateEntity(
  @PrimaryKey val id: Int = SINGLETON_ID,
  @ColumnInfo(name = "active_playlist_id") val activePlaylistId: Long? = null,
  @ColumnInfo(name = "current_entry_id") val currentEntryId: Long? = null,
  @ColumnInfo(name = "current_position") val currentPosition: Long = 0L,
  @ColumnInfo(name = "repeat_mode") val repeatMode: RepeatMode = RepeatMode.OFF,
  @ColumnInfo(name = "shuffle_enabled") val shuffleEnabled: Boolean = false,
  @ColumnInfo(name = "playback_speed") val playbackSpeed: Float = 1.0f,
) {
  companion object {
    const val SINGLETON_ID = 1
  }
}

@Entity(
  tableName = "favorites",
  foreignKeys = [
    ForeignKey(
      entity = MediaItemEntity::class,
      parentColumns = ["id"],
      childColumns = ["media_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["created_at"])],
)
data class FavoriteEntity(
  @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "playback_history",
  foreignKeys = [
    ForeignKey(
      entity = MediaItemEntity::class,
      parentColumns = ["id"],
      childColumns = ["media_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["last_played_at"])],
)
data class PlaybackHistoryEntity(
  @PrimaryKey @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long,
  @ColumnInfo(name = "last_position") val lastPosition: Long,
  @ColumnInfo(name = "play_count") val playCount: Int = 1,
)
