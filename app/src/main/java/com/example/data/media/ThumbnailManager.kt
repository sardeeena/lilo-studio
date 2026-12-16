package com.example.data.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.local.db.MediaType
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface ThumbnailGenerator {
  suspend fun ensureThumbnail(
    contentUri: Uri,
    mediaType: MediaType,
    embeddedArtwork: ByteArray?,
  ): String?

  suspend fun loadThumbnailBitmap(path: String): ImageBitmap?
}

class LocalThumbnailManager(
  context: Context,
  private val contentResolver: ContentResolver,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ThumbnailGenerator {

  private val cacheDir: File by lazy {
    File(context.applicationContext.filesDir, "thumbnails").apply {
      if (!exists()) mkdirs()
    }
  }

  private val memoryCache = LruCache<String, ImageBitmap>(60)

  override suspend fun ensureThumbnail(
    contentUri: Uri,
    mediaType: MediaType,
    embeddedArtwork: ByteArray?,
  ): String? =
    withContext(ioDispatcher) {
      val targetFile = thumbnailFileFor(contentUri.toString())
      if (targetFile.exists() && targetFile.length() > 0L) {
        return@withContext targetFile.absolutePath
      }

      when (mediaType) {
        MediaType.AUDIO -> {
          val bytes = embeddedArtwork ?: return@withContext null
          val bitmap = decodeSampledBitmap(bytes, maxDimensionPx = 320) ?: return@withContext null
          try {
            if (writeJpeg(bitmap, targetFile)) targetFile.absolutePath else null
          } finally {
            bitmap.recycle()
          }
        }
        MediaType.VIDEO -> {
          val bitmap = extractVideoFrame(contentUri) ?: return@withContext null
          try {
            if (writeJpeg(bitmap, targetFile)) targetFile.absolutePath else null
          } finally {
            bitmap.recycle()
          }
        }
      }
    }

  override suspend fun loadThumbnailBitmap(path: String): ImageBitmap? {
    memoryCache.get(path)?.let { return it }
    return withContext(ioDispatcher) {
      val file = File(path)
      if (!file.exists() || file.length() == 0L) return@withContext null
      val decoded = BitmapFactory.decodeFile(path) ?: return@withContext null
      val imageBitmap = decoded.asImageBitmap()
      memoryCache.put(path, imageBitmap)
      imageBitmap
    }
  }

  fun thumbnailFileFor(contentUri: String): File =
    File(cacheDir, "thumb_${sha256Hex(contentUri)}.jpg")

  private fun extractVideoFrame(uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
      val pfd = contentResolver.openFileDescriptor(uri, "r") ?: return null
      pfd.use { descriptor ->
        retriever.setDataSource(descriptor.fileDescriptor)
        val raw =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
              1_000_000L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              320,
              320,
            )
          } else {
            retriever.getFrameAtTime(
              1_000_000L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            )
          } ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

        raw?.let { frame -> downscaleIfNeeded(frame, maxDimensionPx = 320) }
      }
    } catch (_: Exception) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > maxDimensionPx * 2 ||
        bounds.outHeight / sampleSize > maxDimensionPx * 2
    ) {
      sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
    return downscaleIfNeeded(decoded, maxDimensionPx)
  }

  private fun downscaleIfNeeded(bitmap: Bitmap, maxDimensionPx: Int): Bitmap {
    val maxSide = maxOf(bitmap.width, bitmap.height)
    if (maxSide <= maxDimensionPx || maxSide <= 0) return bitmap
    val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
    val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    if (scaled !== bitmap) {
      bitmap.recycle()
    }
    return scaled
  }

  private fun writeJpeg(bitmap: Bitmap, outFile: File): Boolean =
    try {
      FileOutputStream(outFile).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
      }
      true
    } catch (_: Exception) {
      outFile.delete()
      false
    }

  private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
  }
}
