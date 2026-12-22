package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.db.RepeatMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

val Context.liloPreferencesDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "lilo_studio_preferences")

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
    val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
    val REPEAT_PREFERENCE = stringPreferencesKey("repeat_preference")
    val SHUFFLE_PREFERENCE = booleanPreferencesKey("shuffle_preference")
    val SUBTITLES_ENABLED = booleanPreferencesKey("subtitles_enabled")
    val SUBTITLE_FONT_SIZE_SP = intPreferencesKey("subtitle_font_size_sp")
    val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
    val REMEMBER_BRIGHTNESS = booleanPreferencesKey("remember_brightness")
    val PLAYER_BRIGHTNESS = floatPreferencesKey("player_brightness")
    val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
    val COMPLIMENT_NOTIFICATIONS_ENABLED = booleanPreferencesKey("compliment_notifications_enabled")
  }

  val userPreferences: Flow<UserPreferences> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs -> mapPreferences(prefs) }

  suspend fun setThemeMode(mode: ThemeMode) {
    dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setDefaultPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.25f, 2.0f)
    dataStore.edit { prefs -> prefs[Keys.DEFAULT_PLAYBACK_SPEED] = clamped }
  }

  suspend fun setResumePlayback(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.RESUME_PLAYBACK] = enabled }
  }

  suspend fun setRepeatPreference(mode: RepeatMode) {
    dataStore.edit { prefs -> prefs[Keys.REPEAT_PREFERENCE] = mode.name }
  }

  suspend fun setShufflePreference(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.SHUFFLE_PREFERENCE] = enabled }
  }

  suspend fun setSubtitlesEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.SUBTITLES_ENABLED] = enabled }
  }

  suspend fun setSubtitleFontSizeSp(sizeSp: Int) {
    val clamped = sizeSp.coerceIn(12, 32)
    dataStore.edit { prefs -> prefs[Keys.SUBTITLE_FONT_SIZE_SP] = clamped }
  }

  suspend fun setBackgroundAudioEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.BACKGROUND_AUDIO_ENABLED] = enabled }
  }

  suspend fun setRememberBrightness(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.REMEMBER_BRIGHTNESS] = enabled }
  }

  suspend fun setPlayerBrightness(brightness: Float) {
    dataStore.edit { prefs -> prefs[Keys.PLAYER_BRIGHTNESS] = brightness.coerceIn(0.05f, 1.0f) }
  }

  suspend fun setAutoPlayNext(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.AUTO_PLAY_NEXT] = enabled }
  }

  suspend fun setComplimentNotificationsEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.COMPLIMENT_NOTIFICATIONS_ENABLED] = enabled }
  }

  private fun mapPreferences(prefs: Preferences): UserPreferences {
    val themeMode =
      prefs[Keys.THEME_MODE]?.let { raw ->
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.DARK)
      } ?: ThemeMode.DARK

    val repeatMode =
      prefs[Keys.REPEAT_PREFERENCE]?.let { raw ->
        runCatching { RepeatMode.valueOf(raw) }.getOrDefault(RepeatMode.OFF)
      } ?: RepeatMode.OFF

    return UserPreferences(
      themeMode = themeMode,
      defaultPlaybackSpeed = prefs[Keys.DEFAULT_PLAYBACK_SPEED] ?: 1.0f,
      resumePlayback = prefs[Keys.RESUME_PLAYBACK] ?: true,
      repeatPreference = repeatMode,
      shufflePreference = prefs[Keys.SHUFFLE_PREFERENCE] ?: false,
      subtitlesEnabled = prefs[Keys.SUBTITLES_ENABLED] ?: true,
      subtitleFontSizeSp = prefs[Keys.SUBTITLE_FONT_SIZE_SP] ?: 18,
      backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO_ENABLED] ?: false,
      rememberBrightness = prefs[Keys.REMEMBER_BRIGHTNESS] ?: true,
      playerBrightness = (prefs[Keys.PLAYER_BRIGHTNESS] ?: 0.5f).coerceIn(0.05f, 1.0f),
      autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
      complimentNotificationsEnabled = prefs[Keys.COMPLIMENT_NOTIFICATIONS_ENABLED] ?: false,
    )
  }
}
