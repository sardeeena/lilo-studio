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
  val errorMessage: String? = null,
) {
  val mediaType: MediaType?
    get() = currentEntry?.media?.mediaType
}

/**
 * Unified playback engine contract shared across Audio and Video media items.
 * Backed by an in-memory session state holder in M1.1 and Media3 ExoPlayer in M4.
 */
interface PlaybackController {
  val session: StateFlow<PlaybackSessionSnapshot>

  fun bindQueue(queue: List<QueueEntryWithMedia>, currentEntryId: Long?, positionMs: Long = 0L)

  fun playEntry(entryId: Long)

  fun play()

  fun pause()

  fun togglePlayPause()

  fun seekTo(positionMs: Long)

  fun skipNext()

  fun skipPrevious()

  fun setPlaybackSpeed(speed: Float)

  fun setRepeatMode(mode: RepeatMode)

  fun setShuffleEnabled(enabled: Boolean)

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
      val idx = prev.queue.indexOfFirst { it.entry.id == currentId }
      if (idx == -1 || idx + 1 >= prev.queue.size) return@update prev
      val next = prev.queue[idx + 1]
      prev.copy(currentEntry = next, positionMs = 0L, durationMs = next.media.duration)
    }
  }

  override fun skipPrevious() {
    _session.update { prev ->
      val currentId = prev.currentEntry?.entry?.id ?: return@update prev
      val idx = prev.queue.indexOfFirst { it.entry.id == currentId }
      if (idx <= 0) return@update prev
      val previous = prev.queue[idx - 1]
      prev.copy(currentEntry = previous, positionMs = 0L, durationMs = previous.media.duration)
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    _session.update { it.copy(playbackSpeed = speed.coerceIn(0.25f, 2.0f)) }
  }

  override fun setRepeatMode(mode: RepeatMode) {
    _session.update { it.copy(repeatMode = mode) }
  }

  override fun setShuffleEnabled(enabled: Boolean) {
    _session.update { it.copy(shuffleEnabled = enabled) }
  }

  override fun release() {
    _session.value = PlaybackSessionSnapshot()
  }
}
