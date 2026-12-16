package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.ui.MainUiState
import com.example.ui.components.LiloStudioTopHeader
import com.example.ui.components.MediaThumbnailBox
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.formatDuration
import com.example.ui.navigation.MainDestination

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  uiState: MainUiState,
  onNavigate: (MainDestination) -> Unit,
  onLoadThumbnail: suspend (String) -> ImageBitmap? = { null },
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().testTag("screen_home")) {
    LiloStudioTopHeader(
      title = stringResource(R.string.app_name),
      subtitle = stringResource(R.string.app_tagline),
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border =
              androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
              ),
          ) {
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .background(
                    Brush.linearGradient(
                      colors =
                        listOf(
                          MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                          MaterialTheme.colorScheme.surfaceContainer,
                          MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    )
                  )
                  .padding(20.dp)
            ) {
              Text(
                text = "STUDIO WORKSPACE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Local Audio, Video & Playlist Engine",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "All audio and video stays on your device. Import folders safely via Storage Access Framework and organize mixed playlists without altering original files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(16.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                StatPill(
                  label = "Total",
                  value = uiState.mediaItems.size.toString(),
                  modifier = Modifier.weight(1f).testTag("home_stat_total"),
                )
                StatPill(
                  label = "Audio",
                  value = uiState.audioCount.toString(),
                  modifier = Modifier.weight(1f).testTag("home_stat_audio"),
                )
                StatPill(
                  label = "Video",
                  value = uiState.videoCount.toString(),
                  modifier = Modifier.weight(1f).testTag("home_stat_video"),
                )
                StatPill(
                  label = "Playlists",
                  value = uiState.playlists.size.toString(),
                  modifier = Modifier.weight(1f).testTag("home_stat_playlists"),
                )
              }
              Spacer(modifier = Modifier.height(14.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                QuickNavChip(
                  label = "Import Media",
                  icon = Icons.Filled.VideoLibrary,
                  testTag = "home_chip_library",
                  onClick = { onNavigate(MainDestination.LIBRARY) },
                )
                QuickNavChip(
                  label = "Playlists",
                  icon = Icons.AutoMirrored.Filled.QueueMusic,
                  testTag = "home_chip_playlists",
                  onClick = { onNavigate(MainDestination.PLAYLISTS) },
                )
                QuickNavChip(
                  label = "Settings",
                  icon = Icons.Filled.Settings,
                  testTag = "home_chip_settings",
                  onClick = { onNavigate(MainDestination.SETTINGS) },
                )
              }
            }
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "Recently Added",
          icon = Icons.Outlined.LibraryMusic,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          if (uiState.recentlyAdded.isEmpty()) {
            StudioEmptyState(
              icon = Icons.Filled.VideoLibrary,
              title = "Your Local Library Is Empty",
              description =
                "Open Library to select local folders or audio and video files from your device.",
              actionLabel = "Add Media in Library",
              actionTestTag = "home_empty_library_btn",
              onAction = { onNavigate(MainDestination.LIBRARY) },
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(uiState.recentlyAdded, key = { it.id }) { item ->
                HomeMediaThumbnailCard(
                  item = item,
                  onLoadThumbnail = onLoadThumbnail,
                )
              }
            }
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "Continue Playing",
          icon = Icons.Filled.PlayCircleOutline,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          if (uiState.continueWatching.isEmpty()) {
            SectionEmptyTile(
              message = "Paused audio or video tracks and saved positions will appear here."
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(uiState.continueWatching, key = { it.media.id }) { item ->
                HomeMediaCard(
                  title = item.media.trackTitle?.takeIf { it.isNotBlank() } ?: item.media.displayName,
                  meta =
                    "${item.media.mediaType.label} · Resume ${formatDuration(item.history.lastPosition)}",
                )
              }
            }
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "Last Active Playlist",
          icon = Icons.AutoMirrored.Filled.QueueMusic,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          val active = uiState.lastActivePlaylist
          if (active == null) {
            SectionEmptyTile(
              message = "No active playlist yet. Your most recent playlist session will appear here."
            )
          } else {
            HomeMediaCard(
              title = active.playlist.name,
              meta = "${active.entryCount} entries · ${formatDuration(active.totalDuration)}",
            )
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "Recently Played",
          icon = Icons.Filled.History,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          if (uiState.recentlyPlayed.isEmpty()) {
            SectionEmptyTile(message = "Your recent playback sessions will be tracked locally here.")
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(uiState.recentlyPlayed, key = { it.media.id }) { item ->
                HomeMediaCard(
                  title = item.media.trackTitle?.takeIf { it.isNotBlank() } ?: item.media.displayName,
                  meta = "${item.media.mediaType.label} · ${item.history.playCount} plays",
                )
              }
            }
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "My Playlists",
          icon = Icons.AutoMirrored.Filled.QueueMusic,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          if (uiState.playlists.isEmpty()) {
            SectionEmptyTile(
              message =
                "No playlists created yet. Unlimited mixed audio & video playlists are stored locally in Room."
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(uiState.playlists, key = { it.playlist.id }) { summary ->
                HomeMediaCard(
                  title = summary.playlist.name,
                  meta = "${summary.entryCount} items",
                )
              }
            }
          }
        }
      }

      item {
        HomeSectionHeader(
          title = "Favorites",
          icon = Icons.Filled.Favorite,
          modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        )
      }
      item {
        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
          if (uiState.favorites.isEmpty()) {
            SectionEmptyTile(
              message = "Star any audio or video item in your library to pin it to Favorites."
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(uiState.favorites, key = { it.media.id }) { fav ->
                HomeMediaCard(
                  title = fav.media.trackTitle?.takeIf { it.isNotBlank() } ?: fav.media.displayName,
                  meta = "${fav.media.mediaType.label} · ${formatDuration(fav.media.duration)}",
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HomeMediaThumbnailCard(
  item: MediaItemEntity,
  onLoadThumbnail: suspend (String) -> ImageBitmap?,
) {
  val title = item.trackTitle?.takeIf { it.isNotBlank() } ?: item.displayName
  val typeTag = if (item.mediaType == MediaType.AUDIO) "Audio" else "Video"
  Surface(
    modifier =
      Modifier.widthIn(min = 196.dp, max = 230.dp)
        .clip(RoundedCornerShape(14.dp))
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant,
          shape = RoundedCornerShape(14.dp),
        ),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MediaThumbnailBox(
        thumbnailPath = item.thumbnailPath,
        mediaType = item.mediaType,
        loadThumbnail = onLoadThumbnail,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "$typeTag · ${formatDuration(item.duration)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    border =
      androidx.compose.foundation.BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun QuickNavChip(
  label: String,
  icon: ImageVector,
  testTag: String,
  onClick: () -> Unit,
) {
  AssistChip(
    onClick = onClick,
    modifier = Modifier.testTag(testTag),
    label = { Text(label) },
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    colors =
      AssistChipDefaults.assistChipColors(
        containerColor = MaterialTheme.colorScheme.surface,
        labelColor = MaterialTheme.colorScheme.onSurface,
      ),
  )
}

@Composable
private fun HomeSectionHeader(
  title: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
  }
}

@Composable
private fun SectionEmptyTile(message: String) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      androidx.compose.foundation.BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(16.dp),
    )
  }
}

@Composable
private fun HomeMediaCard(title: String, meta: String) {
  Surface(
    modifier =
      Modifier.widthIn(min = 180.dp, max = 220.dp)
        .clip(RoundedCornerShape(14.dp))
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outlineVariant,
          shape = RoundedCornerShape(14.dp),
        ),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = meta,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
