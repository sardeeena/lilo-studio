package com.example.playback

import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackStatus {
  IDLE,
  BUFFERING,
  READY,
  PLAYING,
  PAUSED,
  ENDED,
  ERROR,
}

data class PlaybackSessionSnapshot(
  val queue: List<QueueEntryWithMedia> = emptyList(),
  val currentEntry: QueueEntryWithMedia? = null,
  val status: PlaybackStatus = PlaybackStatus.IDLE,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val repeatMode: RepeatMode = RepeatMode.OFF,
  val shuffleEnabled: Boolean = false,
  val shuffleSeed: Long = DEFAULT_SHUFFLE_SEED,
  val errorMessage: String? = null,
) {
  val mediaType: MediaType?
    get() = currentEntry?.media?.mediaType

  companion object {
    const val DEFAULT_SHUFFLE_SEED = 0x51A0_2026L
  }
}

/**
 * Unified playback engine contract shared across Audio and Video media items.
 * Backed by queue/state preparation in M1.1-M3 and Media3 ExoPlayer in M4.
 */
interface PlaybackController {
  val session: StateFlow<PlaybackSessionSnapshot>

  fun bindQueue(queue: List<QueueEntryWithMedia>, currentEntryId: Long?, positionMs: Long = 0L)

  fun playEntry(entryId: Long)

  fun play()

  fun pause()

  fun togglePlayPause()

  fun setVolume(volume: Float)

  fun setEqualizerGain(band: String, gainDb: Float)

  fun seekTo(positionMs: Long)

  fun skipNext()

  fun skipPrevious()

  fun setPlaybackSpeed(speed: Float)

  fun setRepeatMode(mode: RepeatMode)

  fun setAutoPlayNextEnabled(enabled: Boolean)

  fun setShuffleEnabled(enabled: Boolean, seed: Long? = null)

  fun release()
}

class SessionPlaybackController : PlaybackController {
  private val _session = MutableStateFlow(PlaybackSessionSnapshot())
  override val session: StateFlow<PlaybackSessionSnapshot> = _session.asStateFlow()

  override fun bindQueue(
    queue: List<QueueEntryWithMedia>,
    currentEntryId: Long?,
    positionMs: Long,
  ) {
    val active =
      currentEntryId?.let { id -> queue.firstOrNull { it.entry.id == id } } ?: queue.firstOrNull()
    _session.update { prev ->
      prev.copy(
        queue = queue,
        currentEntry = active,
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = active?.media?.duration ?: 0L,
        status =
          if (active == null) {
            PlaybackStatus.IDLE
          } else if (prev.status == PlaybackStatus.IDLE) {
            PlaybackStatus.PAUSED
          } else {
            prev.status
          },
      )
    }
  }

  override fun playEntry(entryId: Long) {
    _session.update { prev ->
      val target = prev.queue.firstOrNull { it.entry.id == entryId } ?: return@update prev
      prev.copy(
        currentEntry = target,
        positionMs = 0L,
        durationMs = target.media.duration,
        status = PlaybackStatus.PLAYING,
        errorMessage = null,
      )
    }
  }

  override fun play() {
    _session.update { prev ->
      if (prev.currentEntry == null) prev else prev.copy(status = PlaybackStatus.PLAYING)
    }
  }

  override fun pause() {
    _session.update { prev ->
      if (prev.currentEntry == null) prev else prev.copy(status = PlaybackStatus.PAUSED)
    }
  }

  override fun setVolume(volume: Float) = Unit

  override fun setEqualizerGain(band: String, gainDb: Float) = Unit

  override fun togglePlayPause() {
    _session.update { prev ->
      if (prev.currentEntry == null) {
        prev
      } else {
        val nextStatus =
          if (prev.status == PlaybackStatus.PLAYING) PlaybackStatus.PAUSED else PlaybackStatus.PLAYING
        prev.copy(status = nextStatus)
      }
    }
  }

  override fun seekTo(positionMs: Long) {
    _session.update { prev ->
      val clamped = positionMs.coerceIn(0L, prev.durationMs.coerceAtLeast(0L))
      prev.copy(positionMs = clamped)
    }
  }

  override fun skipNext() {
    _session.update { prev ->
      val currentId = prev.currentEntry?.entry?.id ?: return@update prev
      val next =
        QueueOrderPlanner.nextEntry(
          canonicalQueue = prev.queue,
          currentEntryId = currentId,
          shuffleEnabled = prev.shuffleEnabled,
          repeatMode = prev.repeatMode,
          shuffleSeed = prev.shuffleSeed,
          isAutoAdvance = false,
        ) ?: return@update prev
      prev.copy(currentEntry = next, positionMs = 0L, durationMs = next.media.duration)
    }
  }

  override fun skipPrevious() {
    _session.update { prev ->
      val currentId = prev.currentEntry?.entry?.id ?: return@update prev
      val previous =
        QueueOrderPlanner.previousEntry(
          canonicalQueue = prev.queue,
          currentEntryId = currentId,
          shuffleEnabled = prev.shuffleEnabled,
          repeatMode = prev.repeatMode,
          shuffleSeed = prev.shuffleSeed,
        ) ?: return@update prev
      prev.copy(currentEntry = previous, positionMs = 0L, durationMs = previous.media.duration)
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    _session.update { it.copy(playbackSpeed = speed.coerceIn(0.25f, 2.0f)) }
  }

  override fun setRepeatMode(mode: RepeatMode) {
    _session.update { it.copy(repeatMode = mode) }
  }

  override fun setAutoPlayNextEnabled(enabled: Boolean) = Unit

  override fun setShuffleEnabled(enabled: Boolean, seed: Long?) {
    _session.update { prev ->
      prev.copy(
        shuffleEnabled = enabled,
        shuffleSeed = seed ?: prev.shuffleSeed,
      )
    }
  }

  override fun release() {
    _session.value = PlaybackSessionSnapshot()
  }
}
