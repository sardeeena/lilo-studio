package com.example.data.local.db

import androidx.room.TypeConverter

class Converters {

  @TypeConverter
  fun fromMediaType(type: MediaType): String = type.name

  @TypeConverter
  fun toMediaType(raw: String): MediaType =
    runCatching { MediaType.valueOf(raw) }.getOrDefault(MediaType.VIDEO)

  @TypeConverter
  fun fromMediaAvailability(status: MediaAvailability): String = status.name

  @TypeConverter
  fun toMediaAvailability(raw: String): MediaAvailability =
    runCatching { MediaAvailability.valueOf(raw) }.getOrDefault(MediaAvailability.AVAILABLE)

  @TypeConverter
  fun fromRepeatMode(mode: RepeatMode): String = mode.name

  @TypeConverter
  fun toRepeatMode(raw: String): RepeatMode =
    runCatching { RepeatMode.valueOf(raw) }.getOrDefault(RepeatMode.OFF)
}
