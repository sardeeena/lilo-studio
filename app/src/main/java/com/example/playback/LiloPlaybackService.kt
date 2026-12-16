package com.example.playback

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Owns the single application playback player and its system MediaSession.
 *
 * MediaSessionService manages the media notification and foreground-service
 * lifecycle while playback is active. The service is intentionally local-only:
 * it does not configure network data sources or remote media.
 */
@OptIn(UnstableApi::class)
class LiloPlaybackService : MediaSessionService() {

  private var mediaSession: MediaSession? = null
  private var player: ExoPlayer? = null

  override fun onCreate() {
    super.onCreate()

    val exoPlayer =
      ExoPlayer.Builder(this)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        .apply {
          setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
          setHandleAudioBecomingNoisy(true)
          repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
          shuffleModeEnabled = false
        }

    player = exoPlayer
    mediaSession = MediaSession.Builder(this, exoPlayer).build()
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
    mediaSession

  override fun onDestroy() {
    mediaSession?.release()
    mediaSession = null
    player?.release()
    player = null
    super.onDestroy()
  }
}
