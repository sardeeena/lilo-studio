package com.example.data.media

import android.provider.DocumentsContract
import com.example.data.local.db.MediaType

object MediaFormatClassifier {

  private val AUDIO_MIME_PREFIXES = listOf("audio/")
  private val VIDEO_MIME_PREFIXES = listOf("video/")

  private val EXTRA_AUDIO_MIMES =
    setOf(
      "application/ogg",
      "application/x-ogg",
      "application/flac",
      "application/x-flac",
    )

  private val EXTRA_VIDEO_MIMES =
    setOf(
      "application/x-matroska",
      "application/vnd.rn-realmedia",
    )

  private val FALLBACK_AUDIO_EXTENSIONS =
    setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "oga", "amr", "3ga", "wma")

  private val FALLBACK_VIDEO_EXTENSIONS =
    setOf("mp4", "m4v", "mkv", "webm", "3gp", "3g2", "mov", "mpeg", "mpg", "ts", "m2ts", "avi")

  fun isDirectory(mimeType: String?): Boolean =
    mimeType == DocumentsContract.Document.MIME_TYPE_DIR

  /**
   * Classifies media from provider metadata without letting an unfamiliar provider MIME
   * (for example application/x-* or vendor-specific values) hide a well-known media extension.
   * Explicit audio/video MIME types remain authoritative; generic and non-media MIME values
   * fall back to the extension allow-list. Directories and known non-media extensions stay out.
   */
  fun classify(mimeType: String?, displayName: String?): MediaType? {
    val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    if (isDirectory(normalizedMime)) return null

    val mimeClassification = when {
      AUDIO_MIME_PREFIXES.any { normalizedMime.startsWith(it) } ||
        normalizedMime in EXTRA_AUDIO_MIMES -> MediaType.AUDIO
      VIDEO_MIME_PREFIXES.any { normalizedMime.startsWith(it) } ||
        normalizedMime in EXTRA_VIDEO_MIMES -> MediaType.VIDEO
      else -> null
    }
    if (mimeClassification != null) return mimeClassification

    val ext = displayName
      ?.substringAfterLast('.', missingDelimiterValue = "")
      ?.trim()
      ?.lowercase()
      .orEmpty()
    return when {
      ext in FALLBACK_AUDIO_EXTENSIONS -> MediaType.AUDIO
      ext in FALLBACK_VIDEO_EXTENSIONS -> MediaType.VIDEO
      else -> null
    }
  }
}
