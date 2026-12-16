package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
  entities = [
    MediaItemEntity::class,
    MediaFolderEntity::class,
    PlaylistEntity::class,
    PlaylistEntryEntity::class,
    QueueEntryEntity::class,
    PlaybackStateEntity::class,
    FavoriteEntity::class,
    PlaybackHistoryEntity::class,
  ],
  version = LiloDatabase.DATABASE_VERSION,
  exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class LiloDatabase : RoomDatabase() {

  abstract fun mediaItemDao(): MediaItemDao

  abstract fun mediaFolderDao(): MediaFolderDao

  abstract fun playlistDao(): PlaylistDao

  abstract fun playbackStateDao(): PlaybackStateDao

  abstract fun favoriteDao(): FavoriteDao

  abstract fun historyDao(): HistoryDao

  companion object {
    const val DATABASE_NAME = "lilo_studio.db"
    const val DATABASE_VERSION = 3

    fun create(context: Context): LiloDatabase =
      Room.databaseBuilder(
          context.applicationContext,
          LiloDatabase::class.java,
          DATABASE_NAME,
        )
        .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
        .build()
  }
}
