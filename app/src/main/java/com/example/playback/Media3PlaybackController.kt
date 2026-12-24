package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.session.SessionCommand
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Production PlaybackController backed by a MediaController connected to
 * [LiloPlaybackService]. The service owns ExoPlayer; this class owns no Player
 * instance and is safe to use from the app's ViewModel layer.
 */
@UnstableApi
class Media3PlaybackController(context: Context) : PlaybackController {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val _session = MutableStateFlow(PlaybackSessionSnapshot())
  override val session: StateFlow<PlaybackSessionSnapshot> = _session.asStateFlow()

  private var mediaController: MediaController? = null

  val player: Player?
    get() = mediaController
  private var queue: List<QueueEntryWithMedia> = emptyList()
  private var currentEntryId: Long? = null
  private var currentPositionMs: Long = 0L
  private var shuffleEnabled = false
  private var shuffleSeed = PlaybackSessionSnapshot.DEFAULT_SHUFFLE_SEED
  private var repeatMode = RepeatMode.OFF
  private var autoPlayNextEnabled = true
  private var playbackSpeed = 1.0f
  private var playbackVolume = 1.0f
  private val equalizerGainsDb = mutableMapOf(
    LiloPlaybackService.BAND_BASS to 0f,
    LiloPlaybackService.BAND_MID to 0f,
    LiloPlaybackService.BAND_TREBLE to 0f,
  )
  private var desiredPlayWhenReady = false
  private var appliedMediaIds: List<String> = emptyList()
  private var appliedCurrentEntryId: Long? = null
  private var released = false

  private val listener =
    object : Player.Listener {
      override fun onEvents(player: Player, events: Player.Events) {
        publish(player)
      }

      override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val player = mediaController
        if (player != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
          !autoPlayNextEnabled && repeatMode == RepeatMode.OFF) {
          val previousIndex = player.currentMediaItemIndex - 1
          if (previousIndex >= 0) {
            player.pause()
            player.seekTo(previousIndex, currentPositionMs.coerceAtLeast(0L))
            currentEntryId = player.getMediaItemAt(previousIndex).mediaId.toLongOrNull()
            desiredPlayWhenReady = false
            publish(player)
            return
          }
        }
        val id = mediaItem?.mediaId?.toLongOrNull()
        if (id != null) currentEntryId = id
        player?.let(::publish)
      }

    }

  private var controllerFuture: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null
  private var reconnectJob: kotlinx.coroutines.Job? = null

  private val controllerListener =
    object : MediaController.Listener {
      override fun onDisconnected(controller: MediaController) {
        if (mediaController !== controller || released) return
        currentPositionMs = controller.currentPosition.coerceAtLeast(0L)
        controller.removeListener(listener)
        mediaController = null
        appliedMediaIds = emptyList()
        appliedCurrentEntryId = null
        _session.update {
          it.copy(
            status = if (desiredPlayWhenReady) PlaybackStatus.BUFFERING else PlaybackStatus.PAUSED,
            positionMs = currentPositionMs,
            errorMessage = "Playback service disconnected. Reconnecting…",
          )
        }
        scheduleReconnect()
      }
    }

  init {
    connectController()

    // Media3 does not emit a listener callback for every playback-position tick.
    // Publish lightweight snapshots while a media item is active so the UI and
    // resume state can reflect real playback progress.
    scope.launch {
      while (isActive) {
        mediaController?.let(::publish)
        delay(500L)
      }
    }
  }

  private fun connectController() {
    if (released || mediaController != null || controllerFuture != null) return
    val future =
      MediaController.Builder(
          appContext,
          SessionToken(appContext, ComponentName(appContext, LiloPlaybackService::class.java)),
        )
        .setListener(controllerListener)
        .buildAsync()
    controllerFuture = future
    future.addListener(
      {
        if (released || controllerFuture !== future) {
          MediaController.releaseFuture(future)
          return@addListener
        }
        runCatching { future.get() }
          .onSuccess { controller ->
            controllerFuture = null
            mediaController = controller
            controller.addListener(listener)
            controller.setPlaybackSpeed(playbackSpeed)
            controller.volume = playbackVolume
            applyQueue()
            applyEqualizerGains()
            if (desiredPlayWhenReady) controller.play()
            publish(controller)
            reconnectJob?.cancel()
            reconnectJob = null
          }
          .onFailure { error ->
            controllerFuture = null
            // A failed connection future must be released before retrying; otherwise stale
            // bindings can accumulate across service restarts and Activity recreation.
            runCatching { MediaController.releaseFuture(future) }
            _session.update {
              it.copy(
                status = PlaybackStatus.ERROR,
                errorMessage = error.message ?: "Unable to connect to the playback service",
              )
            }
            scheduleReconnect()
          }
      },
      ContextCompat.getMainExecutor(appContext),
    )
  }

  private fun scheduleReconnect() {
    if (released || reconnectJob?.isActive == true) return
    reconnectJob = scope.launch {
      while (isActive && !released && mediaController == null) {
        delay(2_000L)
        connectController()
      }
    }
  }

  override fun bindQueue(
    queue: List<QueueEntryWithMedia>,
    currentEntryId: Long?,
    positionMs: Long,
  ) {
    val oldIds = this.queue.map { it.entry.id }
    val newIds = queue.map { it.entry.id }
    val queueChanged = oldIds != newIds
    val currentChanged = this.currentEntryId != currentEntryId

    this.queue = queue
    if (currentEntryId != null || this.currentEntryId == null) {
      this.currentEntryId = currentEntryId
    }
    if (currentChanged) currentPositionMs = positionMs.coerceAtLeast(0L)

    val activeEntry = this.queue.firstOrNull { entry -> entry.entry.id == this.currentEntryId }
    _session.update {
      it.copy(
        queue = queue,
        currentEntry = activeEntry,
        positionMs = currentPositionMs,
        durationMs = activeEntry?.media?.duration ?: 0L,
        repeatMode = repeatMode,
        shuffleEnabled = shuffleEnabled,
        shuffleSeed = shuffleSeed,
      )
    }

    if (queueChanged || currentChanged) applyQueue()
  }

  override fun playEntry(entryId: Long) {
    if (queue.none { it.entry.id == entryId }) return
    desiredPlayWhenReady = true
    currentEntryId = entryId
    currentPositionMs = 0L
    _session.update { snapshot ->
      snapshot.copy(
        currentEntry = queue.firstOrNull { it.entry.id == entryId },
        positionMs = 0L,
        durationMs = queue.firstOrNull { it.entry.id == entryId }?.media?.duration ?: 0L,
        errorMessage = null,
      )
    }
    // Force the active MediaController to replace its timeline for an explicit
    // selection. This avoids a stale audio item remaining active when switching
    // directly to a video (or vice versa) after a queue observer race.
    applyQueue(force = true)
    if (mediaController == null) connectController()
    mediaController?.let { player ->
      val index = effectiveQueue().indexOfFirst { it.entry.id == entryId }
      if (index >= 0) {
        player.seekTo(index, 0L)
        player.play()
      }
    }
  }

  override fun play() {
    desiredPlayWhenReady = true
    if (mediaController == null) connectController()
    mediaController?.let { player ->
      if (player.playbackState == Player.STATE_ENDED || player.playerError != null) {
        player.seekTo(0L)
        if (player.playerError != null) player.prepare()
      }
      player.play()
    }
  }

  override fun pause() {
    desiredPlayWhenReady = false
    mediaController?.pause()
  }

  override fun togglePlayPause() {
    mediaController?.let { player ->
      if (player.isPlaying) pause() else play()
    } ?: run {
      desiredPlayWhenReady = !desiredPlayWhenReady
      if (desiredPlayWhenReady) connectController()
    }
  }

  override fun setVolume(volume: Float) {
    playbackVolume = volume.coerceIn(0f, 1f)
    mediaController?.volume = playbackVolume
  }

  override fun setEqualizerGain(band: String, gainDb: Float) {
    if (band !in setOf(LiloPlaybackService.BAND_BASS, LiloPlaybackService.BAND_MID, LiloPlaybackService.BAND_TREBLE)) return
    val safeGain = gainDb.coerceIn(-10f, 10f)
    equalizerGainsDb[band] = safeGain
    sendEqualizerGain(band, safeGain)
  }

  // Keep the last UI values locally so a restarted/reconnected service receives them again.
  private fun applyEqualizerGains() {
    equalizerGainsDb.forEach { (band, gainDb) -> sendEqualizerGain(band, gainDb) }
  }

  private fun sendEqualizerGain(band: String, gainDb: Float) {
    val args = Bundle().apply {
      putString(LiloPlaybackService.KEY_EQ_BAND, band)
      putFloat(LiloPlaybackService.KEY_EQ_GAIN_DB, gainDb)
    }
    mediaController?.sendCustomCommand(
      SessionCommand(LiloPlaybackService.ACTION_SET_EQ, Bundle.EMPTY),
      args,
    )
  }

  override fun seekTo(positionMs: Long) {
    val target = positionMs.coerceAtLeast(0L)
    currentPositionMs = target
    mediaController?.seekTo(target)
  }

  override fun skipNext() {
    mediaController?.let { player ->
      if (player.hasNextMediaItem()) player.seekToNextMediaItem()
      else if (repeatMode == RepeatMode.ALL && player.mediaItemCount > 0) {
        player.seekTo(0, 0L)
        player.play()
      }
    }
  }

  override fun skipPrevious() {
    mediaController?.let { player ->
      if (player.currentPosition > 3_000L) {
        player.seekTo(0L)
        player.play()
      } else if (player.hasPreviousMediaItem()) {
        player.seekToPreviousMediaItem()
      } else if (player.mediaItemCount > 0) {
        player.seekTo(0, 0L)
        player.play()
      }
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    val safeSpeed = speed.coerceIn(0.25f, 2.0f)
    playbackSpeed = safeSpeed
    mediaController?.setPlaybackSpeed(safeSpeed)
    _session.update { it.copy(playbackSpeed = safeSpeed) }
  }

  override fun setAutoPlayNextEnabled(enabled: Boolean) {
    autoPlayNextEnabled = enabled
  }

  override fun setRepeatMode(mode: RepeatMode) {
    repeatMode = mode
    mediaController?.repeatMode =
      when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
      }
    _session.update { it.copy(repeatMode = mode) }
  }

  override fun setShuffleEnabled(enabled: Boolean, seed: Long?) {
    val changed = shuffleEnabled != enabled || (seed != null && shuffleSeed != seed)
    shuffleEnabled = enabled
    if (seed != null) shuffleSeed = seed
    _session.update { it.copy(shuffleEnabled = enabled, shuffleSeed = shuffleSeed) }
    if (changed) applyQueue()
  }

  override fun release() {
    released = true
    reconnectJob?.cancel()
    reconnectJob = null
    mediaController?.removeListener(listener)
    mediaController = null
    controllerFuture?.let(MediaController::releaseFuture)
    controllerFuture = null
    scope.cancel()
    _session.value = PlaybackSessionSnapshot()
  }

  private fun effectiveQueue(): List<QueueEntryWithMedia> =
    QueueOrderPlanner.buildEffectiveOrder(
      canonicalQueue = queue,
      currentEntryId = currentEntryId,
      shuffleEnabled = shuffleEnabled,
      shuffleSeed = shuffleSeed,
    )

  private fun applyQueue(force: Boolean = false) {
    val player = mediaController ?: return
    val ordered = effectiveQueue()
    val mediaIds = ordered.map { it.entry.id.toString() }
    val targetId = currentEntryId
    val targetIndex = ordered.indexOfFirst { it.entry.id == targetId }
    if (!shouldReplaceMediaTimeline(force, mediaIds, appliedMediaIds, targetId, appliedCurrentEntryId)) return

    val wasPlayWhenReady = player.playWhenReady
    if (ordered.isEmpty()) {
      player.clearMediaItems()
      appliedMediaIds = emptyList()
      appliedCurrentEntryId = null
      currentEntryId = null
      currentPositionMs = 0L
      desiredPlayWhenReady = false
      publish(player)
      return
    }
    val startIndex = targetIndex.takeIf { it >= 0 } ?: 0
    val startPosition = if (targetIndex >= 0) currentPositionMs else 0L
    val mediaItems = ordered.map(::toMediaItem)

    player.setMediaItems(mediaItems, startIndex, startPosition)
    player.setPlaybackSpeed(playbackSpeed)
    player.volume = playbackVolume
    player.repeatMode =
      when (repeatMode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
      }
    player.prepare()
    if (wasPlayWhenReady || desiredPlayWhenReady) player.play()

    appliedMediaIds = mediaIds
    appliedCurrentEntryId = targetId
  }

  private fun toMediaItem(item: QueueEntryWithMedia): MediaItem = buildPlaybackMediaItem(item)


  private fun publish(player: Player) {
    val id = player.currentMediaItem?.mediaId?.toLongOrNull()
    if (id != null) currentEntryId = id
    currentPositionMs = player.currentPosition.coerceAtLeast(0L)

    val status =
      when {
        player.playerError != null -> PlaybackStatus.ERROR
        player.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
        player.playbackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
        player.isPlaying -> PlaybackStatus.PLAYING
        player.playbackState == Player.STATE_READY -> PlaybackStatus.PAUSED
        else -> PlaybackStatus.IDLE
      }

    _session.value =
      PlaybackSessionSnapshot(
        queue = queue,
        currentEntry = queue.firstOrNull { it.entry.id == currentEntryId },
        status = status,
        positionMs = currentPositionMs,
        durationMs = player.duration.takeIf { it > 0L } ?: 0L,
        playbackSpeed = player.playbackParameters.speed,
        repeatMode = repeatMode,
        shuffleEnabled = shuffleEnabled,
        shuffleSeed = shuffleSeed,
        errorMessage = player.playerError?.let { describePlaybackFailure(it, queue.firstOrNull { entry -> entry.entry.id == id }?.media?.displayName) },
      )
  }
}


/**
 * Explicit user selection must replace the player timeline even when the selected
 * queue identity is unchanged; this also refreshes the underlying audio/video source.
 */
internal fun shouldReplaceMediaTimeline(
  force: Boolean,
  requestedMediaIds: List<String>,
  appliedMediaIds: List<String>,
  requestedEntryId: Long?,
  appliedEntryId: Long?,
): Boolean =
  force || requestedMediaIds != appliedMediaIds || requestedEntryId != appliedEntryId
