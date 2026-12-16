package com.example.data.local.db

import androidx.room.TypeConverter

class Converters {

  @TypeConverter
  fun fromVideoAvailability(status: VideoAvailability): String = status.name

  @TypeConverter
  fun toVideoAvailability(raw: String): VideoAvailability =
    runCatching { VideoAvailability.valueOf(raw) }.getOrDefault(VideoAvailability.AVAILABLE)

  @TypeConverter
  fun fromRepeatMode(mode: RepeatMode): String = mode.name

  @TypeConverter
  fun toRepeatMode(raw: String): RepeatMode =
    runCatching { RepeatMode.valueOf(raw) }.getOrDefault(RepeatMode.OFF)
}
