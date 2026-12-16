package com.example.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation

data class PlaylistEntryWithMedia(
  @Embedded val entry: PlaylistEntryEntity,
  @Relation(parentColumn = "media_id", entityColumn = "id") val media: MediaItemEntity,
)

data class QueueEntryWithMedia(
  @Embedded val entry: QueueEntryEntity,
  @Relation(parentColumn = "media_id", entityColumn = "id") val media: MediaItemEntity,
)

data class PlaylistSummary(
  @Embedded val playlist: PlaylistEntity,
  @ColumnInfo(name = "entry_count") val entryCount: Int,
  @ColumnInfo(name = "total_duration") val totalDuration: Long,
  @ColumnInfo(name = "audio_count") val audioCount: Int,
  @ColumnInfo(name = "video_count") val videoCount: Int,
)

data class FavoriteWithMedia(
  @Embedded val favorite: FavoriteEntity,
  @Relation(parentColumn = "media_id", entityColumn = "id") val media: MediaItemEntity,
)

data class HistoryWithMedia(
  @Embedded val history: PlaybackHistoryEntity,
  @Relation(parentColumn = "media_id", entityColumn = "id") val media: MediaItemEntity,
)

data class PlaylistThumbnailRow(
  @ColumnInfo(name = "playlist_id") val playlistId: Long,
  @ColumnInfo(name = "thumbnail_path") val thumbnailPath: String?,
  @ColumnInfo(name = "media_type") val mediaType: MediaType,
)
