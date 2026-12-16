package com.example.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation

data class PlaylistEntryWithVideo(
  @Embedded val entry: PlaylistEntryEntity,
  @Relation(parentColumn = "video_id", entityColumn = "id") val video: VideoEntity,
)

data class QueueEntryWithVideo(
  @Embedded val entry: QueueEntryEntity,
  @Relation(parentColumn = "video_id", entityColumn = "id") val video: VideoEntity,
)

data class PlaylistSummary(
  @Embedded val playlist: PlaylistEntity,
  @ColumnInfo(name = "entry_count") val entryCount: Int,
  @ColumnInfo(name = "total_duration") val totalDuration: Long,
)

data class FavoriteWithVideo(
  @Embedded val favorite: FavoriteEntity,
  @Relation(parentColumn = "video_id", entityColumn = "id") val video: VideoEntity,
)

data class HistoryWithVideo(
  @Embedded val history: PlaybackHistoryEntity,
  @Relation(parentColumn = "video_id", entityColumn = "id") val video: VideoEntity,
)
