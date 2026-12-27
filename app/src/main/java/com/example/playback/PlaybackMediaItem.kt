package com.example.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import com.example.data.local.db.MediaType
import com.example.data.local.db.QueueEntryWithMedia
import java.io.FileNotFoundException

/**
 * Content-provider URIs often have opaque paths. Supplying the indexed MIME type (or a safe
 * extension fallback) lets Media3 select the right progressive-media extractor.
 */
internal fun resolvePlaybackMimeType(mimeType: String?, displayName: String, mediaType: MediaType): String? {
  val normalized = mimeType
    ?.substringBefore(';')
    ?.trim()
    ?.lowercase()
    ?.takeIf { it.isNotEmpty() && it != "application/octet-stream" && it != "application/*" && !it.endsWith("/*") }

  // Only pass a MIME hint that agrees with the indexed media type. Document providers
  // sometimes report vendor/application MIME values for otherwise recognizable media.
  val compatible = normalized?.takeIf { value ->
    when (mediaType) {
      MediaType.AUDIO -> value.startsWith("audio/") ||
        value in setOf("application/ogg", "application/x-ogg", "application/flac", "application/x-flac")
      MediaType.VIDEO -> value.startsWith("video/") ||
        value in setOf("application/x-matroska", "application/vnd.rn-realmedia")
    }
  }
  if (compatible != null) return compatible

  val extension = displayName.substringAfterLast('.', "").lowercase()
  return when (mediaType) {
    MediaType.VIDEO -> when (extension) {
      "mp4", "m4v" -> "video/mp4"
      "mkv" -> "video/x-matroska"
      "webm" -> "video/webm"
      "3gp" -> "video/3gpp"
      "3g2" -> "video/3gpp2"
      "mov" -> "video/quicktime"
      "ts", "m2ts" -> "video/mp2t"
      "mpeg", "mpg" -> "video/mpeg"
      "avi" -> "video/x-msvideo"
      else -> null
    }
    MediaType.AUDIO -> when (extension) {
      "mp3", "mpga" -> "audio/mpeg"
      "m4a", "mp4" -> "audio/mp4"
      "aac" -> "audio/aac"
      "flac" -> "audio/flac"
      "wav" -> "audio/wav"
      "ogg", "oga" -> "audio/ogg"
      "opus" -> "audio/opus"
      "amr", "3ga" -> "audio/amr"
      "wma" -> "audio/x-ms-wma"
      else -> null
    }
  }
}

internal fun buildPlaybackMediaItem(item: QueueEntryWithMedia): MediaItem {
  val media = item.media
  val title = media.trackTitle?.takeIf { it.isNotBlank() } ?: media.displayName
  val metadata = MediaMetadata.Builder()
    .setTitle(title)
    .setArtist(media.artist)
    .setAlbumTitle(media.album)
    .build()
  val builder = MediaItem.Builder()
    .setMediaId(item.entry.id.toString())
    .setUri(Uri.parse(media.contentUri))
    .setMediaMetadata(metadata)
  resolvePlaybackMimeType(media.mimeType, media.displayName, media.mediaType)?.let(builder::setMimeType)
  return builder.build()
}

/** Convert low-level Media3 failures into actionable messages without hiding the original detail. */
internal fun describePlaybackFailure(error: PlaybackException, displayName: String?): String {
  val causeMessages = generateSequence<Throwable>(error) { it.cause }
    .mapNotNull { it.message }
    .joinToString(" — ")
  val detail = causeMessages.ifBlank { error.errorCodeName }
  val accessFailure = error.errorCodeName.contains("IO_NO_PERMISSION", ignoreCase = true) ||
    generateSequence<Throwable>(error) { it.cause }.any { it is SecurityException }
  val missingFile = error.errorCodeName.contains("IO_FILE_NOT_FOUND", ignoreCase = true) ||
    generateSequence<Throwable>(error) { it.cause }.any { it is FileNotFoundException }
  val decodingFailure = error.errorCodeName.contains("DECODING", ignoreCase = true) ||
    error.errorCodeName.contains("PARSING_CONTAINER_UNSUPPORTED", ignoreCase = true) ||
    error.errorCodeName.contains("PARSING_MANIFEST_UNSUPPORTED", ignoreCase = true)
  val name = displayName?.takeIf { it.isNotBlank() } ?: "This media file"
  return when {
    accessFailure -> "$name: Android denied access to this file. Re-import it from the original folder or file picker."
    missingFile -> "$name: The original file is missing or has been moved."
    decodingFailure -> "$name: The media container or audio/video codec is not supported by this device, or the file is damaged. $detail"
    else -> "$name: Playback failed. $detail"
  }
}
