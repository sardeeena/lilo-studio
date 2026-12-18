package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dev.ffmpegkit_maintained.ytdlp.DownloadProgressCallback
import dev.ffmpegkit_maintained.ytdlp.YtDlp
import dev.ffmpegkit_maintained.ytdlp.YtDlpRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class YoutubeDownloadFormat { AUDIO, VIDEO }

data class YoutubeDownloadResult(
  val displayName: String,
  val contentUri: Uri?,
)

class YoutubeMediaDownloader(private val context: Context) {
  suspend fun download(
    url: String,
    format: YoutubeDownloadFormat,
    cookiesFile: File? = null,
    onProgress: (Float, String) -> Unit,
  ): YoutubeDownloadResult = withContext(Dispatchers.IO) {
    require(isSupportedYoutubeUrl(url)) { "Enter a valid YouTube video URL." }
    val downloadRoot = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    val outputDir = File(downloadRoot, "youtube").apply {
      if (!exists() && !mkdirs()) error("Unable to create the download folder.")
    }
    val before = outputDir.listFiles()?.map { it.absolutePath }?.toSet().orEmpty()
    val formatSelector = when (format) {
      YoutubeDownloadFormat.AUDIO -> "bestaudio[ext=m4a]/bestaudio"
      YoutubeDownloadFormat.VIDEO -> "best[ext=mp4]/best"
    }
    YtDlp.init(context.applicationContext)
    val request = YtDlpRequest(url)
      .setOutputTemplate(File(outputDir, "%(title).120B [%(id)s]_${System.currentTimeMillis()}.%(ext)s").absolutePath)
      .addOption("-f", formatSelector)
      .addOption("--no-playlist")
      .addOption("--remote-components", "ejs:github")
      .addOption("--extractor-args", "youtube:player_client=default,android_vr")
      .addOption("--retries", "5")
      .addOption("--fragment-retries", "5")
      .addOption("--newline")
      .addOption("--no-warnings")
      .also { request -> cookiesFile?.takeIf { it.isFile && it.length() > 0L }?.let { request.addOption("--cookies", it.absolutePath) } }
    val response = YtDlp.executeAsync(request, DownloadProgressCallback { progress, eta, line ->
      onProgress(progress.coerceIn(0f, 100f), line.ifBlank { if (eta > 0) "About $eta seconds remaining" else "Downloading…" })
    }).get(2, TimeUnit.HOURS)
    check(response.isSuccess) {
      val details = response.errorOutput.ifBlank { "yt-dlp exited with code ${response.exitCode}." }
      if (details.contains("403", ignoreCase = true) || details.contains("Forbidden", ignoreCase = true)) {
        "YouTube rejected the request (HTTP 403). Import a fresh YouTube cookies.txt file from a browser signed into YouTube, then retry. Some videos may still be restricted by YouTube."
      } else "YouTube download failed: ${details.take(900)}"
    }
    val completed = outputDir.listFiles()
      ?.filter { it.isFile && it.absolutePath !in before && !it.name.endsWith(".part") }
      ?.maxByOrNull { it.lastModified() }
      ?: error("The download finished but no media file was found.")
    val uri = publishToDownloads(completed, format)
    YoutubeDownloadResult(completed.name, uri)
  }

  private fun publishToDownloads(file: File, format: YoutubeDownloadFormat): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val mime = when (file.extension.lowercase()) {
      "m4a" -> "audio/mp4"
      "webm" -> if (format == YoutubeDownloadFormat.AUDIO) "audio/webm" else "video/webm"
      "mp4" -> "video/mp4"
      "mp3" -> "audio/mpeg"
      else -> "application/octet-stream"
    }
    val values = ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME, file.name)
      put(MediaStore.Downloads.MIME_TYPE, mime)
      put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Lilo Studio")
      put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
      ?: error("Could not create the file in Downloads.")
    try {
      resolver.openOutputStream(uri)?.use { output ->
        file.inputStream().use { input -> input.copyTo(output) }
      } ?: error("Could not write the downloaded media.")
      values.clear()
      values.put(MediaStore.Downloads.IS_PENDING, 0)
      check(resolver.update(uri, values, null, null) > 0) {
        "The downloaded file was copied, but Android could not publish it in Downloads."
      }
      file.delete()
      return uri
    } catch (error: Throwable) {
      resolver.delete(uri, null, null)
      throw error
    }
  }

  companion object {
    fun isSupportedYoutubeUrl(raw: String): Boolean {
      val uri = runCatching { android.net.Uri.parse(raw.trim()) }.getOrNull() ?: return false
      val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
      return uri.scheme in setOf("http", "https") &&
        host in setOf("youtube.com", "m.youtube.com", "youtu.be", "music.youtube.com")
    }
  }
}
