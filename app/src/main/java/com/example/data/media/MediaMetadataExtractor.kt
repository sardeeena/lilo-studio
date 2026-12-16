package com.example.data.media

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.local.db.MediaType
import java.io.FileNotFoundException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExtractedMediaMetadata(
  val durationMs: Long = 0L,
  val width: Int = 0,
  val height: Int = 0,
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val embeddedArtwork: ByteArray? = null,
  val extractionSucceeded: Boolean = false,
  val unsupportedOrCorrupt: Boolean = false,
  val permissionRevoked: Boolean = false,
  val fileMissing: Boolean = false,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ExtractedMediaMetadata) return false
    return durationMs == other.durationMs &&
      width == other.width &&
      height == other.height &&
      title == other.title &&
      artist == other.artist &&
      album == other.album &&
      embeddedArtwork.contentEquals(other.embeddedArtwork) &&
      extractionSucceeded == other.extractionSucceeded &&
      unsupportedOrCorrupt == other.unsupportedOrCorrupt &&
      permissionRevoked == other.permissionRevoked &&
      fileMissing == other.fileMissing
  }

  override fun hashCode(): Int {
    var result = durationMs.hashCode()
    result = 31 * result + width
    result = 31 * result + height
    result = 31 * result + (title?.hashCode() ?: 0)
    result = 31 * result + (artist?.hashCode() ?: 0)
    result = 31 * result + (album?.hashCode() ?: 0)
    result = 31 * result + (embeddedArtwork?.contentHashCode() ?: 0)
    result = 31 * result + extractionSucceeded.hashCode()
    result = 31 * result + unsupportedOrCorrupt.hashCode()
    result = 31 * result + permissionRevoked.hashCode()
    result = 31 * result + fileMissing.hashCode()
    return result
  }
}

interface MediaMetadataExtractor {
  suspend fun extract(uri: Uri, mediaType: MediaType, mimeType: String?): ExtractedMediaMetadata
}

class AndroidMediaMetadataExtractor(
  private val contentResolver: ContentResolver,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MediaMetadataExtractor {

  override suspend fun extract(
    uri: Uri,
    mediaType: MediaType,
    mimeType: String?,
  ): ExtractedMediaMetadata =
    withContext(ioDispatcher) {
      val retriever = MediaMetadataRetriever()
      try {
        val pfd = contentResolver.openFileDescriptor(uri, "r")
          ?: return@withContext ExtractedMediaMetadata(fileMissing = true)

        pfd.use { descriptor ->
          retriever.setDataSource(descriptor.fileDescriptor)
          val durationMs =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
              ?.toLongOrNull()
              ?.coerceAtLeast(0L) ?: 0L

          if (mediaType == MediaType.VIDEO) {
            val rawWidth =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawHeight =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val (width, height) =
              if (rotation == 90 || rotation == 270) {
                rawHeight to rawWidth
              } else {
                rawWidth to rawHeight
              }
            ExtractedMediaMetadata(
              durationMs = durationMs,
              width = width.coerceAtLeast(0),
              height = height.coerceAtLeast(0),
              extractionSucceeded = true,
            )
          } else {
            val title =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val artist =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val album =
              retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val artwork = runCatching { retriever.embeddedPicture }.getOrNull()
            ExtractedMediaMetadata(
              durationMs = durationMs,
              title = title,
              artist = artist,
              album = album,
              embeddedArtwork = artwork,
              extractionSucceeded = true,
            )
          }
        }
      } catch (_: SecurityException) {
        ExtractedMediaMetadata(permissionRevoked = true)
      } catch (_: FileNotFoundException) {
        ExtractedMediaMetadata(fileMissing = true)
      } catch (_: IllegalArgumentException) {
        ExtractedMediaMetadata(unsupportedOrCorrupt = true)
      } catch (_: RuntimeException) {
        ExtractedMediaMetadata(unsupportedOrCorrupt = true)
      } finally {
        runCatching { retriever.release() }
      }
    }
}
