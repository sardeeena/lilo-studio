package com.example.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.local.db.RepeatMode
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPreferencesRepositoryTest {

  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun `default preferences and updates persist accurately`() = runTest {
    val testScope = TestScope(UnconfinedTestDispatcher(testScheduler))
    val dataStore =
      PreferenceDataStoreFactory.create(
        scope = testScope,
        produceFile = { File(tempFolder.newFolder(), "test_lilo_prefs.preferences_pb") },
      )
    val repo = UserPreferencesRepository(dataStore)

    val defaults = repo.userPreferences.first()
    assertEquals(ThemeMode.DARK, defaults.themeMode)
    assertEquals(1.0f, defaults.defaultPlaybackSpeed)
    assertTrue(defaults.resumePlayback)
    assertEquals(RepeatMode.OFF, defaults.repeatPreference)
    assertFalse(defaults.shufflePreference)
    assertTrue(defaults.subtitlesEnabled)
    assertEquals(18, defaults.subtitleFontSizeSp)
    assertFalse(defaults.backgroundAudioEnabled)
    assertEquals(0.5f, defaults.playerBrightness)

    repo.setThemeMode(ThemeMode.LIGHT)
    repo.setDefaultPlaybackSpeed(1.75f)
    repo.setResumePlayback(false)
    repo.setRepeatPreference(RepeatMode.ALL)
    repo.setShufflePreference(true)
    repo.setSubtitlesEnabled(false)
    repo.setSubtitleFontSizeSp(40) // clamped to 32
    repo.setBackgroundAudioEnabled(true)
    repo.setRememberBrightness(false)
    repo.setPlayerBrightness(0.82f)

    val updated = repo.userPreferences.first()
    assertEquals(ThemeMode.LIGHT, updated.themeMode)
    assertEquals(1.75f, updated.defaultPlaybackSpeed)
    assertFalse(updated.resumePlayback)
    assertEquals(RepeatMode.ALL, updated.repeatPreference)
    assertTrue(updated.shufflePreference)
    assertFalse(updated.subtitlesEnabled)
    assertEquals(32, updated.subtitleFontSizeSp)
    assertTrue(updated.backgroundAudioEnabled)
    assertFalse(updated.rememberBrightness)
    assertEquals(0.82f, updated.playerBrightness)
    repo.setPlayerBrightness(2.0f)
    assertEquals(1.0f, repo.userPreferences.first().playerBrightness)
    repo.setPlayerBrightness(0.0f)
    assertEquals(0.05f, repo.userPreferences.first().playerBrightness)
  }
}
