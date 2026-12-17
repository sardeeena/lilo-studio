package com.example.playback

import android.media.audiofx.Equalizer
import android.os.Bundle
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Owns the single application playback player, system MediaSession and audio effects.
 * Media files remain local; no network media source is configured.
 */
@UnstableApi
class LiloPlaybackService : MediaSessionService() {

  private var mediaSession: MediaSession? = null
  private var player: ExoPlayer? = null
  private var equalizer: Equalizer? = null

  private val requestedGainsMb = mutableMapOf(
    BAND_BASS to 0,
    BAND_MID to 0,
    BAND_TREBLE to 0,
  )

  private val sessionCallback = object : MediaSession.Callback {
    override fun onConnectAsync(
      session: MediaSession,
      controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.ConnectionResult> {
      val commands =
        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
          .add(SessionCommand(ACTION_SET_EQ, Bundle.EMPTY))
          .build()
      return Futures.immediateFuture(
        MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
          .setAvailableSessionCommands(commands)
          .build()
      )
    }

    override fun onCustomCommand(
      session: MediaSession,
      controller: MediaSession.ControllerInfo,
      customCommand: SessionCommand,
      args: Bundle,
    ): ListenableFuture<SessionResult> {
      if (customCommand.customAction != ACTION_SET_EQ) {
        return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
      }

      val band = args.getString(KEY_EQ_BAND)
      val gainDb = args.getFloat(KEY_EQ_GAIN_DB, Float.NaN)
      if (band == null || !requestedGainsMb.containsKey(band) || !gainDb.isFinite()) {
        return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
      }

      requestedGainsMb[band] = (gainDb.coerceIn(-10f, 10f) * 100f).toInt()
      applyEqualizerGains()
      return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }
  }

  private val playerListener = object : Player.Listener {
    override fun onAudioSessionIdChanged(audioSessionId: Int) {
      attachEqualizer(audioSessionId)
    }
  }

  override fun onCreate() {
    super.onCreate()

    val exoPlayer =
      ExoPlayer.Builder(this)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        .apply {
          setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
          setHandleAudioBecomingNoisy(true)
          repeatMode = Player.REPEAT_MODE_OFF
          shuffleModeEnabled = false
          addListener(playerListener)
        }

    player = exoPlayer
    mediaSession = MediaSession.Builder(this, exoPlayer)
      .setCallback(sessionCallback)
      .build()
    attachEqualizer(exoPlayer.audioSessionId)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
    mediaSession

  /**
   * Keep active performance audio alive if Android removes the task from Recents.
   * MediaSessionService manages foreground notification promotion while playing.
   */
  override fun onTaskRemoved(rootIntent: Intent?) {
    val playbackActive = player?.let { it.isPlaying || it.playWhenReady } == true
    if (!playbackActive) {
      stopSelf()
    }
  }

  private fun attachEqualizer(audioSessionId: Int) {
    releaseEqualizer()
    if (audioSessionId <= 0) return
    runCatching {
      Equalizer(0, audioSessionId).also { effect ->
        equalizer = effect
        effect.enabled = true
        applyEqualizerGains()
      }
    }.onFailure {
      releaseEqualizer()
    }
  }

  private fun applyEqualizerGains() {
    val effect = equalizer ?: return
    runCatching {
      val range = effect.bandLevelRange
      val minLevel = range.getOrNull(0)?.toInt() ?: -1500
      val maxLevel = range.getOrNull(1)?.toInt() ?: 1500
      for (index in 0 until effect.numberOfBands.toInt()) {
        val band = index.toShort()
        val centerHz = effect.getCenterFreq(band) / 1000
        val key = EqualizerBandClassifier.classify(centerHz)
        val target = requestedGainsMb.getValue(key).coerceIn(minLevel, maxLevel)
        effect.setBandLevel(band, target.toShort())
      }
      effect.enabled = true
    }.onFailure {
      releaseEqualizer()
    }
  }

  private fun releaseEqualizer() {
    runCatching { equalizer?.enabled = false }
    runCatching { equalizer?.release() }
    equalizer = null
  }

  override fun onDestroy() {
    player?.removeListener(playerListener)
    releaseEqualizer()
    mediaSession?.release()
    mediaSession = null
    player?.release()
    player = null
    super.onDestroy()
  }

  companion object {
    const val ACTION_SET_EQ = "com.lilostudio.player.action.SET_EQUALIZER"
    const val KEY_EQ_BAND = "eq_band"
    const val KEY_EQ_GAIN_DB = "eq_gain_db"
    const val BAND_BASS = "bass"
    const val BAND_MID = "mid"
    const val BAND_TREBLE = "treble"
  }
}
