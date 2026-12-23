package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.data.local.db.MediaItemEntity
import com.example.ui.components.readEmbeddedId3Lyrics
import com.example.data.local.db.LiloDatabase
import com.example.data.local.db.RepeatMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.ui.components.LiloStudioTopHeader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  preferences: UserPreferences,
  onThemeChange: (ThemeMode) -> Unit,
  onSpeedChange: (Float) -> Unit,
  onResumeChange: (Boolean) -> Unit,
  onAutoPlayNextChange: (Boolean) -> Unit,
  onRepeatChange: (RepeatMode) -> Unit,
  onShuffleChange: (Boolean) -> Unit,
  onSubtitlesChange: (Boolean) -> Unit,
  onSubtitleSizeChange: (Int) -> Unit,
  onBackgroundAudioChange: (Boolean) -> Unit,
  onRememberBrightnessChange: (Boolean) -> Unit,
  onComplimentNotificationsChange: (Boolean) -> Unit,
  audioTracks: List<MediaItemEntity>,
  onOpenSongLibrary: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showLyricsSongPicker by remember { mutableStateOf(false) }
  var pendingLyricsSongId by remember { mutableStateOf<Long?>(null) }
  var lyricsImportMessage by remember { mutableStateOf("") }
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  val lyricsFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    val songId = pendingLyricsSongId
    if (uri != null && songId != null) {
      scope.launch {
        val imported = withContext(Dispatchers.IO) {
          runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val displayName = context.contentResolver.query(
              uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else "" }.orEmpty()
            val isMp3 = mime.startsWith("audio/") || mime.contains("mpeg") ||
              displayName.endsWith(".mp3", ignoreCase = true) || displayName.endsWith(".mpga", ignoreCase = true)
            context.contentResolver.openInputStream(uri)?.use { stream ->
              if (isMp3) readEmbeddedId3Lyrics(stream)
              else stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
          }.getOrNull()
        }
        if (!imported.isNullOrBlank()) {
          context.getSharedPreferences("lilo_lyrics", Context.MODE_PRIVATE)
            .edit().putString("manual_$songId", imported).apply()
          lyricsImportMessage = "Lyrics saved for the selected song."
        } else {
          lyricsImportMessage = "No readable lyrics were found in that file."
        }
        pendingLyricsSongId = null
      }
    }
  }

  if (showLyricsSongPicker) {
    AlertDialog(
      onDismissRequest = { showLyricsSongPicker = false },
      title = { Text("Choose a song") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().height(360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          audioTracks.forEach { track ->
            TextButton(
              onClick = {
                pendingLyricsSongId = track.id
                showLyricsSongPicker = false
                lyricsFilePicker.launch(arrayOf("text/*", "application/x-subrip", "audio/mpeg", "audio/mp3", "application/octet-stream"))
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(track.trackTitle?.takeIf { it.isNotBlank() } ?: track.displayName, modifier = Modifier.fillMaxWidth())
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showLyricsSongPicker = false }) { Text("CANCEL") } },
    )
  }

  Column(modifier = modifier.fillMaxSize().testTag("screen_settings")) {
    LiloStudioTopHeader(
      title = "Settings",
      subtitle = "Appearance, playback defaults & local studio info",
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("settings_list"),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item {
        SettingsCard(title = "Appearance") {
          Text(
            text = "Theme",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ThemeMode.entries.forEach { mode ->
              val selected = preferences.themeMode == mode
              FilterChip(
                selected = selected,
                onClick = { onThemeChange(mode) },
                modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}"),
                label = { Text(mode.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }
          }
        }
      }

      item {
        SettingsCard(title = "Music & Lyrics Import") {
          Text(
            "Import audio into your library, or attach a lyrics file to an individual song. Lyrics you attach are saved locally for that song and reused whenever it plays.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(onClick = onOpenSongLibrary, modifier = Modifier.fillMaxWidth()) {
            Text("IMPORT SONGS INTO LIBRARY")
          }
          Spacer(modifier = Modifier.height(8.dp))
          Button(onClick = { showLyricsSongPicker = true }, modifier = Modifier.fillMaxWidth(), enabled = audioTracks.isNotEmpty()) {
            Text("IMPORT LYRICS FOR A SONG")
          }
          Text(
            "Supported lyric files: .LRC, .TXT, .SRT and MP3 files with embedded ID3 lyrics. Automatic online lookup is also available from the player.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
          )
          if (audioTracks.isEmpty()) {
            Text("Add songs to your Library first to assign lyrics to a specific track.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
          if (lyricsImportMessage.isNotBlank()) {
            Text(lyricsImportMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
          }
        }
      }

      item {
        SettingsCard(title = "Playback Defaults") {
          Text(
            text = "Default Playback Speed",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            UserPreferences.SUPPORTED_SPEEDS.forEach { speed ->
              val selected = preferences.defaultPlaybackSpeed == speed
              val label =
                if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
              FilterChip(
                selected = selected,
                onClick = { onSpeedChange(speed) },
                modifier = Modifier.testTag("settings_speed_$label"),
                label = { Text(label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(14.dp))

          Text(
            text = "Default Repeat Mode",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            RepeatMode.entries.forEach { mode ->
              val selected = preferences.repeatPreference == mode
              FilterChip(
                selected = selected,
                onClick = { onRepeatChange(mode) },
                modifier = Modifier.testTag("settings_repeat_${mode.name.lowercase()}"),
                label = { Text(mode.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          SettingsSwitchRow(
            title = "Resume playback position",
            subtitle = "Continue local videos from where you left off",
            checked = preferences.resumePlayback,
            testTag = "settings_switch_resume",
            onCheckedChange = onResumeChange,
          )
          SettingsSwitchRow(
            title = "Play queue automatically",
            subtitle = "Off = Single Track (stop after this track). On = continue to the next track. With Shuffle off and Repeat off, playback is In Order.",
            checked = preferences.autoPlayNext,
            testTag = "settings_switch_autoplay",
            onCheckedChange = onAutoPlayNextChange,
          )
          SettingsSwitchRow(
            title = "Shuffle by default",
            subtitle = "On = Shuffle. Off = In Order (when Repeat is Off).",
            checked = preferences.shufflePreference,
            testTag = "settings_switch_shuffle",
            onCheckedChange = onShuffleChange,
          )
        }
      }

      item {
        SettingsCard(title = "Subtitles & Audio") {
          SettingsSwitchRow(
            title = "Enable subtitles by default",
            subtitle = "Load embedded or matching subtitle tracks automatically",
            checked = preferences.subtitlesEnabled,
            testTag = "settings_switch_subtitles",
            onCheckedChange = onSubtitlesChange,
          )
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Subtitle font size",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${preferences.subtitleFontSizeSp} sp",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { onSubtitleSizeChange(preferences.subtitleFontSizeSp - 2) },
                enabled = preferences.subtitleFontSizeSp > 12,
                modifier = Modifier.testTag("settings_subtitle_decrease"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Remove,
                  contentDescription = "Decrease subtitle font size",
                )
              }
              IconButton(
                onClick = { onSubtitleSizeChange(preferences.subtitleFontSizeSp + 2) },
                enabled = preferences.subtitleFontSizeSp < 32,
                modifier = Modifier.testTag("settings_subtitle_increase"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = "Increase subtitle font size",
                )
              }
            }
          }
          SettingsSwitchRow(
            title = "Background audio playback",
            subtitle = "Keep audio playing when the app is minimized or in the background",
            checked = preferences.backgroundAudioEnabled,
            testTag = "settings_switch_background_audio",
            onCheckedChange = onBackgroundAudioChange,
          )
          SettingsSwitchRow(
            title = "Remember screen brightness",
            subtitle = "Restore the brightness level selected in the video player's Tune panel",
            checked = preferences.rememberBrightness,
            testTag = "settings_switch_brightness",
            onCheckedChange = onRememberBrightnessChange,
          )
        }
      }

      item {
        SettingsCard(title = "Daily Superstar Reminders") {
          Text("A little love in your notification bar, with a different encouraging message about every 8 hours.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          SettingsSwitchRow(
            title = "Compliment notifications",
            subtitle = "Around 3 gentle reminders per day. You can turn them off anytime.",
            checked = preferences.complimentNotificationsEnabled,
            testTag = "settings_switch_compliment_notifications",
            onCheckedChange = onComplimentNotificationsChange,
          )
        }
      }

      item {
        SettingsCard(title = "About Lilo Studio") {
          InfoRow(label = "Application", value = "Lilo Studio 1.0")
          InfoRow(label = "Package ID", value = "com.lilostudio.player")
          InfoRow(label = "Network Mode", value = "100% Offline (No Cloud / No Ads)")
          InfoRow(
            label = "Database Schema",
            value = "Room SQLite v${LiloDatabase.DATABASE_VERSION} (Non-destructive)",
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceContainer,
      border =
        androidx.compose.foundation.BorderStroke(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
        Text(
          text = title.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        content()
      }
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun InfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
