package com.example.playback

import com.example.data.local.db.MediaType

internal fun shouldKeepPlaybackInBackground(
  backgroundAudioEnabled: Boolean,
  mediaType: MediaType?,
  isPictureInPicture: Boolean,
  isPlaying: Boolean,
  isBuffering: Boolean,
): Boolean =
  (backgroundAudioEnabled && mediaType == MediaType.AUDIO) ||
    (isPictureInPicture && mediaType == MediaType.VIDEO && (isPlaying || isBuffering))

internal fun shouldAutoEnterPictureInPicture(
  sdkInt: Int,
  isVideo: Boolean,
  isPlaying: Boolean,
  alreadyInPictureInPicture: Boolean,
): Boolean =
  sdkInt >= 26 && isVideo && isPlaying && !alreadyInPictureInPicture
