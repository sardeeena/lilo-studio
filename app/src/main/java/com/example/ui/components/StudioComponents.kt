package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryWithMedia
import com.example.ui.theme.StudioMagenta

@Composable
fun LiloStudioTopHeader(
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.weight(1f),
      ) {
        Surface(
          modifier = Modifier.size(40.dp).testTag("app_logo"),
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          border = androidx.compose.foundation.BorderStroke(1.dp, StudioMagenta.copy(alpha = 0.65f)),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.MusicNote,
              contentDescription = "Lilo Studio",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(24.dp),
            )
          }
        }
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border =
          androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
          ),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = "OFFLINE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(1.dp)
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                  MaterialTheme.colorScheme.outlineVariant,
                  MaterialTheme.colorScheme.background,
                )
            )
          )
    )
  }
}

@Composable
fun StudioEmptyState(
  icon: ImageVector,
  title: String,
  description: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  actionTestTag: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 2.dp,
    border =
      androidx.compose.foundation.BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier =
          Modifier.size(64.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f),
                  )
              )
            )
            .border(
              width = 1.dp,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
              shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(20.dp))
        FilledTonalButton(
          onClick = onAction,
          modifier =
            if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier,
        ) {
          Text(text = actionLabel)
        }
      }
    }
  }
}

@Composable
fun MiniPlayerBar(
  currentItem: QueueEntryWithMedia,
  queueIndex: Int,
  queueSize: Int,
  progressFraction: Float,
  onOpenQueue: () -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  isPlaying: Boolean,
  onTogglePlayPause: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val titleText =
    currentItem.media.trackTitle?.takeIf { it.isNotBlank() } ?: currentItem.media.displayName
  val subtitlePrefix =
    if (currentItem.media.mediaType == MediaType.AUDIO) "Audio" else "Video"

  Surface(
    modifier = modifier.fillMaxWidth().testTag("mini_player_bar").clickable(onClick = onOpenQueue),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      LinearProgressIndicator(
        progress = { progressFraction.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(2.dp),
        color = StudioMagenta,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (currentItem.media.mediaType == MediaType.AUDIO) Icons.Filled.AudioFile else Icons.Outlined.Movie,
              contentDescription = if (currentItem.media.mediaType == MediaType.AUDIO) "Audio playing" else "Video playing",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(23.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = titleText,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$subtitlePrefix · ${queueIndex + 1} of $queueSize",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onPrevious,
          modifier = Modifier.testTag("mini_player_previous"),
        ) {
          Icon(
            imageVector = Icons.Filled.SkipPrevious,
            contentDescription = stringResource(R.string.cd_mini_player_previous),
          )
        }
        IconButton(
          onClick = onTogglePlayPause,
          enabled = true,
          modifier = Modifier.testTag("mini_player_play_pause"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause playback" else "Start playback",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(
          onClick = onNext,
          modifier = Modifier.testTag("mini_player_next"),
        ) {
          Icon(
            imageVector = Icons.Filled.SkipNext,
            contentDescription = stringResource(R.string.cd_mini_player_next),
          )
        }
      }
    }
  }
}

@Composable
fun MediaThumbnailBox(
  thumbnailPath: String?,
  mediaType: com.example.data.local.db.MediaType,
  loadThumbnail: suspend (String) -> androidx.compose.ui.graphics.ImageBitmap?,
  modifier: Modifier = Modifier,
) {
  val bitmapState =
    androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
      initialValue = null,
      key1 = thumbnailPath,
    ) {
      value = if (thumbnailPath != null) loadThumbnail(thumbnailPath) else null
    }
  val bitmap = bitmapState.value

  Surface(
    modifier = modifier.size(width = 64.dp, height = 48.dp),
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    border =
      androidx.compose.foundation.BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    if (bitmap != null) {
      Image(
        bitmap = bitmap,
        contentDescription = "${mediaType.label} thumbnail",
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.fillMaxWidth(),
      )
    } else {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.background(
            Brush.linearGradient(
              colors =
                listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                  MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            )
          ),
      ) {
        Icon(
          imageVector =
            if (mediaType == com.example.data.local.db.MediaType.AUDIO) {
              androidx.compose.material.icons.Icons.Filled.AudioFile
            } else {
              androidx.compose.material.icons.Icons.Outlined.Movie
            },
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}

fun formatDuration(durationMs: Long): String {
  if (durationMs <= 0L) return "00:00"
  val totalSeconds = durationMs / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format("%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format("%02d:%02d", minutes, seconds)
  }
}

fun formatFileSize(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format("%.2f GB", gb)
    mb >= 1.0 -> String.format("%.1f MB", mb)
    kb >= 1.0 -> String.format("%.0f KB", kb)
    else -> "$bytes B"
  }
}
