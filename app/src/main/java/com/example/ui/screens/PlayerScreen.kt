package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.provider.OpenableColumns
import android.util.TypedValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.data.local.db.MediaType
import com.example.data.local.db.RepeatMode
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.formatDuration
import com.example.ui.components.LyricsStage
import com.example.ui.theme.StudioMagenta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(markerClass = [UnstableApi::class])
@Composable
fun PlayerScreen(
  uiState: MainUiState,
  viewModel: MainViewModel,
  onBack: () -> Unit,
  onOpenQueue: () -> Unit,
) {
  var performanceLock by remember { mutableStateOf(false) }
  var videoFullscreen by remember(uiState.currentQueueItem?.entry?.id) {
    mutableStateOf(uiState.currentQueueItem?.media?.mediaType == MediaType.VIDEO)
  }
  var videoResizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
  var volume by remember(viewModel) { mutableStateOf(1f) }
  var showVideoAudioPanel by remember { mutableStateOf(false) }
  var showAudioTunePanel by remember { mutableStateOf(false) }
  var showLyrics by remember(uiState.currentQueueItem?.entry?.id) { mutableStateOf(true) }
  var brightnessDraft by remember(uiState.preferences.playerBrightness) { mutableStateOf(uiState.preferences.playerBrightness) }
  BackHandler(enabled = true) {
    if (performanceLock) performanceLock = false else onBack()
  }
  val hostView = LocalView.current
  val context = LocalContext.current
  val isPipMode = (context.findActivity() as? com.example.MainActivity)?.isInPipMode == true
  val playerWindow = remember(context) { context.findActivity()?.window }
  val originalWindowBrightness = remember(playerWindow) { playerWindow?.attributes?.screenBrightness ?: -1f }
  SideEffect {
    if (playerWindow != null) {
      val isVideoSurface = uiState.currentQueueItem?.media?.mediaType == MediaType.VIDEO
      playerWindow.attributes = playerWindow.attributes.apply {
        screenBrightness = if (isVideoSurface && uiState.preferences.rememberBrightness) {
          uiState.preferences.playerBrightness.coerceIn(0.05f, 1.0f)
        } else {
          originalWindowBrightness
        }
      }
    }
  }
  DisposableEffect(playerWindow) {
    onDispose {
      if (playerWindow != null) {
        playerWindow.attributes = playerWindow.attributes.apply {
          screenBrightness = originalWindowBrightness
        }
      }
    }
  }
  DisposableEffect(hostView, performanceLock) {
    hostView.keepScreenOn = performanceLock
    onDispose { hostView.keepScreenOn = false }
  }
  val mediaPlayer = viewModel.mediaPlayer
  DisposableEffect(mediaPlayer, uiState.preferences.subtitlesEnabled) {
    mediaPlayer?.let { player ->
      player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !uiState.preferences.subtitlesEnabled)
        .build()
    }
    onDispose { }
  }
  val current = uiState.currentQueueItem
  var lyricsRefreshKey by remember(current?.media?.id) { mutableStateOf(0) }
  var lyricsImportMessage by remember(current?.media?.id) { mutableStateOf<String?>(null) }
  var lyricsImportFailed by remember(current?.media?.id) { mutableStateOf(false) }
  var hasManualLyrics by remember(current?.media?.id) {
    mutableStateOf(current?.media?.id?.let { context.getSharedPreferences("lilo_lyrics", android.content.Context.MODE_PRIVATE).contains("manual_$it") } == true)
  }
  val scope = rememberCoroutineScope()
  val lyricsImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    val mediaId = current?.media?.id
    if (uri == null) {
      lyricsImportMessage = "Lyrics import cancelled."
      lyricsImportFailed = false
    } else if (mediaId == null) {
      lyricsImportMessage = "Play a song before importing lyrics."
      lyricsImportFailed = true
    } else {
      scope.launch {
        val result = withContext(Dispatchers.IO) {
          runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val displayName = context.contentResolver.query(
              uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else "" }.orEmpty()
            val isMp3 = mime.startsWith("audio/") || displayName.endsWith(".mp3", true) ||
              displayName.endsWith(".mpga", true)
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
              if (isMp3) com.example.ui.components.readEmbeddedId3Lyrics(stream)
              else stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } ?: error("Android could not open the selected file.")
            raw.removePrefix("\uFEFF").trim().takeIf { it.isNotEmpty() }
              ?: error(if (isMp3) "No embedded ID3 lyrics were found in this MP3." else "The selected lyrics file is empty.")
          }.fold(
            onSuccess = { it to null },
            onFailure = { null to (it.message ?: "Could not read the selected file.") },
          )
        }
        val imported = result.first
        if (imported != null) {
          context.getSharedPreferences("lilo_lyrics", android.content.Context.MODE_PRIVATE)
            .edit().putString("manual_$mediaId", imported).apply()
          lyricsRefreshKey += 1
          lyricsImportFailed = false
          hasManualLyrics = true
          lyricsImportMessage = null
        } else {
          lyricsImportFailed = true
          lyricsImportMessage = result.second
        }
      }
    }
  }
  val title =
    current?.media?.trackTitle?.takeIf { it.isNotBlank() }
      ?: current?.media?.displayName
      ?: "Nothing Playing"
  val artist = current?.media?.artist?.takeIf { it.isNotBlank() } ?: "Lilo Studio"
  val duration = (uiState.playbackDurationMs.takeIf { it > 0L } ?: current?.media?.duration ?: 0L).coerceAtLeast(0L)
  val position = uiState.playbackPositionMs.coerceIn(0L, duration)
  val isVideo = current?.media?.mediaType == MediaType.VIDEO
  val bassGain by viewModel.bassGainDb.collectAsStateWithLifecycle()
  val midGain by viewModel.midGainDb.collectAsStateWithLifecycle()
  val trebleGain by viewModel.trebleGainDb.collectAsStateWithLifecycle()

  if (isVideo && videoFullscreen) {
    Box(
      modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black),
    ) {
      AndroidView(
        factory = { context ->
          (android.view.LayoutInflater.from(context)
            .inflate(com.example.R.layout.lilo_player_view_texture, null) as PlayerView).apply {
            resizeMode = videoResizeMode
            player = viewModel.mediaPlayer
            applySubtitlePreferences(uiState.preferences.subtitlesEnabled, uiState.preferences.subtitleFontSizeSp)
          }
        },
        update = { playerView ->
          playerView.player = viewModel.mediaPlayer
          playerView.resizeMode = videoResizeMode
          playerView.applySubtitlePreferences(uiState.preferences.subtitlesEnabled, uiState.preferences.subtitleFontSizeSp)
        },
        onRelease = { playerView -> playerView.player = null },
        modifier = Modifier.fillMaxSize(),
      )
      if (!isPipMode) Row(
        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f)),
        ) {
          Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Tune, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
            TextButton(onClick = { showVideoAudioPanel = !showVideoAudioPanel }) {
              Text(if (showVideoAudioPanel) "CLOSE TUNE" else "TUNE", color = androidx.compose.ui.graphics.Color.White)
            }
          }
        }
        TextButton(
          onClick = { (context.findActivity() as? com.example.MainActivity)?.enterPictureInPictureFromPlayer() },
          enabled = current != null,
        ) {
          Text("PIP", color = androidx.compose.ui.graphics.Color.White)
        }
        IconButton(onClick = onBack) {
          Icon(Icons.Filled.Close, contentDescription = "Close player", tint = androidx.compose.ui.graphics.Color.White)
        }
      }
      if (!isPipMode && uiState.playbackErrorMessage != null) {
        Surface(
          modifier = Modifier.align(Alignment.Center).padding(20.dp),
          color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.86f),
          shape = RoundedCornerShape(12.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              "VIDEO PLAYBACK ERROR\n${uiState.playbackErrorMessage}",
              color = androidx.compose.ui.graphics.Color.White,
              textAlign = TextAlign.Center,
              style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = viewModel::togglePlayback) {
              Text("RETRY", color = StudioMagenta)
            }
          }
        }
      }
      if (!isPipMode) Column(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
          .background(
            Brush.verticalGradient(
              listOf(
                androidx.compose.ui.graphics.Color.Transparent,
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.94f),
              )
            )
          )
          .padding(horizontal = 18.dp, vertical = 14.dp),
      ) {
        Slider(
          value = position.toFloat(),
          onValueChange = { viewModel.seekPlayback(it.toLong()) },
          valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
          enabled = current != null && duration > 0L && !performanceLock,
          colors = SliderDefaults.colors(
            thumbColor = StudioMagenta,
            activeTrackColor = StudioMagenta,
            inactiveTrackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
          ),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(formatDuration(position), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = viewModel::toggleQueueShuffle, enabled = current != null && !performanceLock) {
              Icon(Icons.Filled.Shuffle, contentDescription = "Toggle shuffle", tint = if (uiState.playbackState.shuffleEnabled) StudioMagenta else androidx.compose.ui.graphics.Color.White)
            }
            IconButton(onClick = viewModel::skipPreviousInQueue, enabled = current != null) {
              Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous video", tint = androidx.compose.ui.graphics.Color.White)
            }
            IconButton(onClick = viewModel::togglePlayback, enabled = current != null) {
              Icon(
                if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(44.dp),
              )
            }
            IconButton(onClick = viewModel::skipNextInQueue, enabled = current != null) {
              Icon(Icons.Filled.SkipNext, contentDescription = "Next video", tint = androidx.compose.ui.graphics.Color.White)
            }
            IconButton(onClick = viewModel::cycleQueueRepeatMode, enabled = current != null && !performanceLock) {
              Icon(Icons.Filled.Repeat, contentDescription = "Cycle repeat mode", tint = if (uiState.playbackState.repeatMode != RepeatMode.OFF) androidx.compose.ui.graphics.Color(0xFFD39E36) else androidx.compose.ui.graphics.Color.White)
            }
          }
          Text(formatDuration(duration), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
        }

      }
      if (!isPipMode && showVideoAudioPanel) {
        Surface(
          modifier = Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 16.dp).width(300.dp),
          shape = RoundedCornerShape(18.dp),
          color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f),
          border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.24f)),
          shadowElevation = 12.dp,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("VIDEO CONTROLS", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
              IconButton(onClick = { showVideoAudioPanel = false }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close controls", tint = androidx.compose.ui.graphics.Color.White)
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("BRIGHTNESS", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
              Slider(
                value = brightnessDraft,
                onValueChange = { brightnessDraft = it },
                onValueChangeFinished = { viewModel.setPlayerBrightness(brightnessDraft) },
                valueRange = 0.05f..1.0f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                enabled = current != null && uiState.preferences.rememberBrightness,
              )
              Text("${(brightnessDraft * 100).toInt()}%", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("VOL", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
              Slider(
                value = volume,
                onValueChange = {
                  volume = it
                  viewModel.setPlaybackVolume(it)
                },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                enabled = current != null,
              )
              Text("${(volume * 100).toInt()}%", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
            }
            listOf(Triple("BASS", bassGain, "bass"), Triple("MID", midGain, "mid"), Triple("TREBLE", trebleGain, "treble")).forEach { (label, gain, band) ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.width(54.dp), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(
                  value = gain,
                  onValueChange = { viewModel.setEqualizerGain(band, it) },
                  valueRange = -10f..10f,
                  modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                  enabled = current != null,
                )
                Text("${gain.toInt()} dB", modifier = Modifier.width(42.dp), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End)
              }
            }
          }
        }
      }
    }
  } else {
    Column(
      modifier = Modifier.fillMaxSize()
        .then(if (isVideo) Modifier.background(MaterialTheme.colorScheme.background)
          else Modifier.background(Color.Black).paint(painterResource(id = com.example.R.drawable.mp3_player_background), contentScale = ContentScale.Crop))
        .verticalScroll(rememberScrollState()),
    ) {
    if (!videoFullscreen) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          if (!performanceLock) {
            IconButton(onClick = onBack) {
              Icon(Icons.Filled.ArrowBack, contentDescription = if (isVideo) "Minimize video" else "Back", tint = if (isVideo) MaterialTheme.colorScheme.onSurface else Color.White)
            }
          } else {
            Spacer(Modifier.size(48.dp))
          }
          Text("NOW PLAYING", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.size(48.dp))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = { performanceLock = !performanceLock },
            modifier = Modifier.size(44.dp),
          ) {
            Icon(
              if (performanceLock) Icons.Filled.Lock else Icons.Filled.LockOpen,
              contentDescription = if (performanceLock) "Unlock player controls" else "Lock player controls",
              tint = if (isVideo) MaterialTheme.colorScheme.onSurface else Color.White,
            )
          }
          if (!isVideo) {
            IconButton(
              onClick = { showLyrics = !showLyrics },
              enabled = current != null,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                Icons.Filled.MusicNote,
                contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                tint = Color.White,
              )
            }
            if (!hasManualLyrics) {
              IconButton(
                onClick = { lyricsImportPicker.launch(arrayOf("*/*")) },
                enabled = current != null,
                modifier = Modifier.size(44.dp),
              ) {
                Icon(Icons.Filled.FileOpen, contentDescription = "Import lyrics", tint = Color.White)
              }
            }
            IconButton(
              onClick = { showAudioTunePanel = !showAudioTunePanel },
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                Icons.Filled.Tune,
                contentDescription = if (showAudioTunePanel) "Close audio tuning" else "Open audio tuning",
                tint = Color.White,
              )
            }
          }
          if (isVideo) {
            IconButton(
              onClick = { videoResizeMode = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                Icons.Filled.AspectRatio,
                contentDescription = if (videoResizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) "Fill video" else "Fit video",
              )
            }
            IconButton(
              onClick = { videoFullscreen = !videoFullscreen },
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                if (videoFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (videoFullscreen) "Exit fullscreen" else "Enter fullscreen",
              )
            }
          }
          IconButton(
            onClick = onOpenQueue,
            enabled = !performanceLock,
            modifier = Modifier.size(44.dp),
          ) {
            Icon(Icons.Filled.QueueMusic, contentDescription = "Open playback queue", tint = if (isVideo) MaterialTheme.colorScheme.onSurface else Color.White)
          }
        }
        if (!isVideo && showAudioTunePanel) {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text("VOLUME & EQUALIZER", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("VOL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                  value = volume,
                  onValueChange = { volume = it; viewModel.setPlaybackVolume(it) },
                  valueRange = 0f..1f,
                  modifier = Modifier.weight(1f),
                  enabled = current != null,
                )
                Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              EqualizerGainRow("Bass", bassGain, current != null && !performanceLock) { viewModel.setEqualizerGain("bass", it) }
              EqualizerGainRow("Mid", midGain, current != null && !performanceLock) { viewModel.setEqualizerGain("mid", it) }
              EqualizerGainRow("Treble", trebleGain, current != null && !performanceLock) { viewModel.setEqualizerGain("treble", it) }
            }
          }
        }
        if (lyricsImportMessage != null && lyricsImportFailed) {
          Text(
            lyricsImportMessage.orEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            color = if (lyricsImportFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
          )
        }
      }
    }

    if (isVideo) {
      Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(androidx.compose.ui.graphics.Color.Black),
      ) {
        AndroidView(
          factory = { context ->
            (android.view.LayoutInflater.from(context)
            .inflate(com.example.R.layout.lilo_player_view_texture, null) as PlayerView).apply {
            resizeMode = videoResizeMode
            player = viewModel.mediaPlayer
            applySubtitlePreferences(uiState.preferences.subtitlesEnabled, uiState.preferences.subtitleFontSizeSp)
          }
          },
          update = { playerView ->
            playerView.player = viewModel.mediaPlayer
            playerView.resizeMode = videoResizeMode
            playerView.applySubtitlePreferences(uiState.preferences.subtitlesEnabled, uiState.preferences.subtitleFontSizeSp)
          },
          onRelease = { playerView -> playerView.player = null },
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
          shape = RoundedCornerShape(24.dp),
          color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f)),
        ) {
          TextButton(
            onClick = {
              showVideoAudioPanel = true
              videoFullscreen = true
            },
            enabled = !performanceLock,
          ) {
            Icon(Icons.Filled.Tune, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
            Spacer(Modifier.width(6.dp))
            Text("TUNE", color = androidx.compose.ui.graphics.Color.White)
          }
        }
        Column(
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.88f))))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Slider(
            value = position.toFloat(),
            onValueChange = { viewModel.seekPlayback(it.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = current != null && duration > 0L && !performanceLock,
            colors = SliderDefaults.colors(
              thumbColor = StudioMagenta,
              activeTrackColor = StudioMagenta,
              inactiveTrackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
            ),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = viewModel::skipPreviousInQueue, enabled = current != null) {
              Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = androidx.compose.ui.graphics.Color.White)
            }
            IconButton(onClick = viewModel::togglePlayback, enabled = current != null) {
              Icon(if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (uiState.isPlaying) "Pause" else "Play", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = viewModel::skipNextInQueue, enabled = current != null) {
              Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = androidx.compose.ui.graphics.Color.White)
            }
          }
        }
      }
    } else {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(420.dp)
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Transparent),
        contentAlignment = Alignment.Center,
      ) {
        if (current != null && showLyrics) {
          LyricsStage(
            mediaId = current.media.id,
            title = title,
            artist = artist,
            durationMs = duration,
            positionMs = position,
            mediaUri = current.media.contentUri,
            refreshKey = lyricsRefreshKey,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = "Audio artwork",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(112.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = {
          viewModel.mediaPlayer?.let { player ->
            TrackSelectionDialogBuilder(context, "Audio track", player, C.TRACK_TYPE_AUDIO).build().show()
          }
        },
        enabled = current != null && !performanceLock && viewModel.mediaPlayer != null,
      ) { Text("AUDIO TRACK", color = if (isVideo) MaterialTheme.colorScheme.primary else Color.White) }
      if (isVideo) {
        TextButton(
          onClick = {
            viewModel.mediaPlayer?.let { player ->
              player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
              if (!uiState.preferences.subtitlesEnabled) viewModel.setSubtitlesEnabled(true)
              TrackSelectionDialogBuilder(context, "Subtitles", player, C.TRACK_TYPE_TEXT).build().show()
            }
          },
          enabled = current != null && !performanceLock && viewModel.mediaPlayer != null,
        ) { Text("SUBTITLES") }
      }
    }


    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        title,
        style = MaterialTheme.typography.headlineSmall,
        color = if (isVideo) MaterialTheme.colorScheme.onBackground else Color.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        artist,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isVideo) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.82f),
        maxLines = 1,
      )
      if (uiState.playbackErrorMessage != null) {
        Spacer(Modifier.height(8.dp))
        Text(
          uiState.playbackErrorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center,
        )
      }
      if (!isVideo) {
        Spacer(Modifier.height(18.dp))
        Slider(
          value = position.toFloat(),
          onValueChange = { viewModel.seekPlayback(it.toLong()) },
          valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
          enabled = current != null && duration > 0L && !performanceLock,
          colors = SliderDefaults.colors(
            thumbColor = StudioMagenta,
            activeTrackColor = StudioMagenta,
            inactiveTrackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
          ),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(formatDuration(position), style = MaterialTheme.typography.labelSmall, color = Color.White)
          Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        Spacer(Modifier.height(12.dp))
      }
      if (isVideo) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = viewModel::toggleQueueShuffle, enabled = current != null && !performanceLock) {
            Icon(Icons.Filled.Shuffle, contentDescription = "Toggle shuffle", tint = Color.White)
          }
          IconButton(onClick = viewModel::cycleQueueRepeatMode, enabled = current != null && !performanceLock) {
            Icon(Icons.Filled.Repeat, contentDescription = "Cycle repeat mode", tint = Color.White)
          }
        }
      } else {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = viewModel::toggleQueueShuffle,
          enabled = current != null && !performanceLock,
          modifier = Modifier.size(44.dp),
        ) {
          Icon(
            Icons.Filled.Shuffle,
            contentDescription = "Toggle shuffle",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
        IconButton(
          onClick = viewModel::skipPreviousInQueue,
          enabled = current != null,
          modifier = Modifier.size(52.dp),
        ) {
          Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous track", tint = Color.White, modifier = Modifier.size(30.dp))
        }
        FilledIconButton(
          onClick = viewModel::togglePlayback,
          enabled = current != null,
          modifier = Modifier.size(64.dp),
          colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White,
          ),
        ) {
          Icon(
            if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (uiState.isPlaying) "Pause" else "Play",
            tint = Color.White,
            modifier = Modifier.size(38.dp),
          )
        }
        IconButton(
          onClick = viewModel::skipNextInQueue,
          enabled = current != null,
          modifier = Modifier.size(52.dp),
        ) {
          Icon(Icons.Filled.SkipNext, contentDescription = "Next track", tint = Color.White, modifier = Modifier.size(30.dp))
        }
        IconButton(
          onClick = viewModel::cycleQueueRepeatMode,
          enabled = current != null && !performanceLock,
          modifier = Modifier.size(44.dp),
        ) {
          Icon(
            Icons.Filled.Repeat,
            contentDescription = "Cycle repeat mode",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Spacer(Modifier.height(12.dp))
      Text(
        if (performanceLock) "STAGE LOCK ACTIVE · Screen stays awake · Queue and seek controls locked" else when (uiState.playbackState.repeatMode) {
          RepeatMode.OFF -> if (uiState.playbackState.shuffleEnabled) "Shuffle on · Repeat off" else "Shuffle off · Repeat off"
          RepeatMode.ONE -> if (uiState.playbackState.shuffleEnabled) "Shuffle on · Repeat one" else "Shuffle off · Repeat one"
          RepeatMode.ALL -> if (uiState.playbackState.shuffleEnabled) "Shuffle on · Repeat all" else "Shuffle off · Repeat all"
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (isVideo) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.78f),
      )
    }
  }
  }
}
}


@Composable
private fun EqualizerGainRow(
  label: String,
  gainDb: Float,
  enabled: Boolean,
  onGainChange: (Float) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(label, modifier = Modifier.size(width = 48.dp, height = 24.dp), style = MaterialTheme.typography.labelMedium)
    Slider(
      value = gainDb,
      onValueChange = onGainChange,
      valueRange = -10f..10f,
      steps = 19,
      modifier = Modifier.weight(1f),
      enabled = enabled,
    )
    Text(
      String.format(java.util.Locale.US, "%+.0f dB", gainDb),
      modifier = Modifier.size(width = 52.dp, height = 24.dp),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.End,
    )
  }
}


@OptIn(markerClass = [UnstableApi::class])
private fun PlayerView.applySubtitlePreferences(enabled: Boolean, sizeSp: Int) {
  subtitleView?.apply {
    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp.coerceIn(12, 32).toFloat())
    setApplyEmbeddedStyles(false)
    setApplyEmbeddedFontSizes(false)
  }
  player?.let { mediaPlayer ->
    mediaPlayer.trackSelectionParameters = mediaPlayer.trackSelectionParameters.buildUpon()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
      .build()
  }
}


private fun android.content.Context.findActivity(): android.app.Activity? {
  var current: android.content.Context? = this
  while (current is android.content.ContextWrapper) {
    if (current is android.app.Activity) return current
    current = current.baseContext
  }
  return current as? android.app.Activity
}
