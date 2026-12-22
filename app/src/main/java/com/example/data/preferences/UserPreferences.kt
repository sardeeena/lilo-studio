package com.example.data.preferences

import com.example.data.local.db.RepeatMode

enum class ThemeMode(val label: String) {
  DARK("Obsidian Dark"),
  LIGHT("Daylight"),
  SYSTEM("System"),
}

data class UserPreferences(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val defaultPlaybackSpeed: Float = 1.0f,
  val resumePlayback: Boolean = true,
  val repeatPreference: RepeatMode = RepeatMode.OFF,
  val shufflePreference: Boolean = false,
  val subtitlesEnabled: Boolean = true,
  val subtitleFontSizeSp: Int = 18,
  val backgroundAudioEnabled: Boolean = false,
  val rememberBrightness: Boolean = true,
  val playerBrightness: Float = 0.5f,
  val autoPlayNext: Boolean = true,
  val complimentNotificationsEnabled: Boolean = false,
) {
  companion object {
    val SUPPORTED_SPEEDS: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
  }
}
