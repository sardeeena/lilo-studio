package com.example.ui.screens

import android.app.DownloadManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Build
import android.provider.MediaStore
import android.database.Cursor
import com.example.data.media.YoutubeDownloadFormat
import com.example.data.media.YoutubeMediaDownloader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DownloadRow(
  val id: Long,
  val title: String,
  val status: Int,
  val downloadedBytes: Long,
  val totalBytes: Long,
  val reason: Int,
  val contentUri: Uri? = null,
)

@Composable
fun DownloaderScreen() {
  val context = LocalContext.current
  val manager = remember { context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager }
  var url by rememberSaveable { mutableStateOf("") }
  var fileName by rememberSaveable { mutableStateOf("") }
  var message by remember { mutableStateOf<String?>(null) }
  var downloads by remember { mutableStateOf(emptyList<DownloadRow>()) }
  var refreshing by remember { mutableStateOf(true) }
  var youtubeFormat by rememberSaveable { mutableStateOf(YoutubeDownloadFormat.AUDIO.name) }
  var youtubeProgress by remember { mutableStateOf<Float?>(null) }
  var youtubeDownloading by remember { mutableStateOf(false) }
  val youtubeDownloader = remember(context) { YoutubeMediaDownloader(context) }
  val cookiesFile = remember(context) { java.io.File(context.filesDir, "youtube-cookies.txt") }
  val cookiesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) runCatching {
      context.contentResolver.openInputStream(uri)?.use { input -> cookiesFile.outputStream().use { output -> input.copyTo(output) } }
        ?: error("Could not read the selected cookies file.")
      require(cookiesFile.length() > 0L) { "The selected cookies file is empty." }
      message = "YouTube cookies imported into Lilo Studio's private app storage."
    }.onFailure { message = it.message ?: "Could not import cookies." }
  }
  val isYoutubeUrl = YoutubeMediaDownloader.isSupportedYoutubeUrl(url)
  val scope = rememberCoroutineScope()

  suspend fun refreshDownloads() {
    val rows = withContext(Dispatchers.IO) {
      val result = mutableListOf<DownloadRow>()
      val cursor: Cursor? = manager.query(DownloadManager.Query())
      cursor?.use {
        val idCol = it.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleCol = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val statusCol = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val downloadedCol = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalCol = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        val reasonCol = it.getColumnIndex(DownloadManager.COLUMN_REASON)
        while (it.moveToNext()) {
          result += DownloadRow(
            id = it.getLong(idCol),
            title = it.getString(titleCol) ?: "Download",
            status = it.getInt(statusCol),
            downloadedBytes = it.getLong(downloadedCol).coerceAtLeast(0L),
            totalBytes = it.getLong(totalCol).coerceAtLeast(0L),
            reason = it.getInt(reasonCol),
          )
        }
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val projection = arrayOf(
          MediaStore.Downloads._ID,
          MediaStore.Downloads.DISPLAY_NAME,
          MediaStore.Downloads.MIME_TYPE,
          MediaStore.Downloads.SIZE,
        )
        context.contentResolver.query(
          MediaStore.Downloads.EXTERNAL_CONTENT_URI,
          projection,
          "${MediaStore.Downloads.RELATIVE_PATH} = ?",
          arrayOf(Environment.DIRECTORY_DOWNLOADS + "/Lilo Studio/"),
          "${MediaStore.Downloads.DATE_ADDED} DESC",
        )?.use { mediaCursor ->
          val idIndex = mediaCursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
          val nameIndex = mediaCursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
          val sizeIndex = mediaCursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
          while (mediaCursor.moveToNext()) {
            val mediaId = mediaCursor.getLong(idIndex)
            val mediaUri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, mediaId.toString())
            val size = mediaCursor.getLong(sizeIndex).coerceAtLeast(0L)
            result += DownloadRow(
              id = -mediaId,
              title = mediaCursor.getString(nameIndex) ?: "Downloaded media",
              status = DownloadManager.STATUS_SUCCESSFUL,
              downloadedBytes = size,
              totalBytes = size,
              reason = 0,
              contentUri = mediaUri,
            )
          }
        }
      }
      result.sortedByDescending { it.id }
    }
    downloads = rows
    refreshing = false
  }

  LaunchedEffect(manager) {
    refreshDownloads()
  }

  DisposableEffect(context, manager) {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(receiverContext: Context?, intent: Intent?) {
        if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
          scope.launch { refreshDownloads() }
        }
      }
    }
    ContextCompat.registerReceiver(
      context,
      receiver,
      IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    onDispose { runCatching { context.unregisterReceiver(receiver) } }
  }

  fun startDownload() {
    if (isYoutubeUrl) {
      val selectedFormat = runCatching { YoutubeDownloadFormat.valueOf(youtubeFormat) }.getOrDefault(YoutubeDownloadFormat.AUDIO)
      youtubeDownloading = true
      youtubeProgress = 0f
      message = "Preparing YouTube download…"
      scope.launch {
        runCatching {
          youtubeDownloader.download(url.trim(), selectedFormat, cookiesFile.takeIf { it.isFile }) { progress, line ->
            scope.launch(Dispatchers.Main.immediate) {
              youtubeProgress = progress
              message = line.take(180)
            }
          }
        }.onSuccess { result ->
          val location = if (result.contentUri != null) "Downloads/Lilo Studio" else "Lilo Studio app storage"
          message = "Saved to $location: ${result.displayName}"
          url = ""
          fileName = ""
          scope.launch { refreshDownloads() }
        }.onFailure { error ->
          message = error.message ?: "YouTube download failed. Try again later."
        }
        youtubeDownloading = false
        youtubeProgress = null
      }
      return
    }
    val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull()
    if (parsed == null || parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) {
      message = "Enter a valid direct HTTP or HTTPS download link."
      return
    }
    val requestedName = fileName.trim().ifBlank {
      parsed.lastPathSegment?.takeIf { it.isNotBlank() } ?: "lilo-download"
    }
    val safeName = requestedName.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120)
    runCatching {
      val request = DownloadManager.Request(parsed)
        .setTitle(safeName)
        .setDescription("Downloading to your Downloads folder")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
      manager.enqueue(request)
    }.onSuccess {
      message = "Download started. Android will notify you when it finishes."
      url = ""
      fileName = ""
      scope.launch { refreshDownloads() }
    }.onFailure {
      message = it.message ?: "Unable to start this download."
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().padding(18.dp).testTag("screen_downloader"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
      Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Text("Downloader", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 10.dp))
    }
    Text(
      "Download files and media from direct links you are authorized to save. Downloads are stored in your Android Downloads folder.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Card(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = url,
          onValueChange = { url = it; message = null },
          modifier = Modifier.fillMaxWidth().testTag("downloader_url_input"),
          label = { Text("YouTube or direct download URL") },
          placeholder = { Text("https://youtu.be/… or https://example.com/video.mp4") },
          singleLine = true,
        )
        if (!isYoutubeUrl) OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it },
          modifier = Modifier.fillMaxWidth().testTag("downloader_filename_input"),
          label = { Text("File name (optional)") },
          placeholder = { Text("video.mp4") },
          singleLine = true,
        )
        if (isYoutubeUrl) {
          Text("Download format", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { youtubeFormat = YoutubeDownloadFormat.AUDIO.name }, enabled = !youtubeDownloading) { Text(if (youtubeFormat == YoutubeDownloadFormat.AUDIO.name) "✓ Audio" else "Audio") }
            TextButton(onClick = { youtubeFormat = YoutubeDownloadFormat.VIDEO.name }, enabled = !youtubeDownloading) { Text(if (youtubeFormat == YoutubeDownloadFormat.VIDEO.name) "✓ Video" else "Video") }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { cookiesPicker.launch(arrayOf("text/*", "application/octet-stream")) }, enabled = !youtubeDownloading) {
              Text(if (cookiesFile.isFile) "Replace YouTube cookies" else "Import YouTube cookies")
            }
            if (cookiesFile.isFile) TextButton(onClick = { cookiesFile.delete(); message = "Saved YouTube cookies removed from this device." }, enabled = !youtubeDownloading) { Text("Remove cookies") }
          }
          Text("Cookies are optional and stay in private app storage. Import a Netscape-format cookies.txt file exported from your own signed-in browser. Only download media you are authorized to save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
          onClick = ::startDownload,
          enabled = url.isNotBlank() && !youtubeDownloading,
          modifier = Modifier.fillMaxWidth().testTag("downloader_start_btn"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null)
          Text(if (isYoutubeUrl) "Download from YouTube" else "Start Download", modifier = Modifier.padding(start = 8.dp))
        }
        if (youtubeDownloading) {
          LinearProgressIndicator(
            progress = { ((youtubeProgress ?: 0f) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            youtubeProgress?.let { "Downloading: " + it.toInt() + "%" } ?: "Preparing YouTube download…",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        message?.let {
          Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
      Text("Downloads", style = MaterialTheme.typography.titleMedium)
      TextButton(onClick = { scope.launch { refreshing = true; refreshDownloads() } }) { Text("Refresh") }
    }
    if (refreshing) {
      CircularProgressIndicator()
    } else if (downloads.isEmpty()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
      ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text("No downloads yet", style = MaterialTheme.typography.titleMedium)
          Text("Completed files will appear in your Android Downloads folder.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(downloads, key = { it.id }) { item ->
          Card(
            modifier = Modifier.fillMaxWidth().testTag("download_row_${item.id}"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                  Text(downloadStatus(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.status == DownloadManager.STATUS_SUCCESSFUL) {
                  IconButton(onClick = {
                    val uri = item.contentUri ?: manager.getUriForDownloadedFile(item.id)
                    if (uri != null) {
                      val mime = if (item.contentUri != null) {
                        context.contentResolver.getType(uri) ?: "*/*"
                      } else {
                        manager.getMimeTypeForDownloadedFile(item.id) ?: "*/*"
                      }
                      runCatching {
                        context.startActivity(
                          Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        )
                      }.onFailure { message = "No app can open this downloaded file." }
                    }
                  }) { Icon(Icons.Filled.FolderOpen, contentDescription = "Open download") }
                }
                IconButton(onClick = {
                  if (item.contentUri != null) {
                    context.contentResolver.delete(item.contentUri, null, null)
                  } else {
                    manager.remove(item.id)
                  }
                  message = "Download removed."
                  scope.launch { refreshDownloads() }
                }) { Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove download") }
              }
              if (item.status == DownloadManager.STATUS_RUNNING && item.totalBytes > 0L) {
                LinearProgressIndicator(
                  progress = { (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth(),
                )
                Text("${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    }
  }
}

private fun downloadStatus(item: DownloadRow): String =
  when (item.status) {
    DownloadManager.STATUS_PENDING -> "Waiting"
    DownloadManager.STATUS_RUNNING -> "Downloading"
    DownloadManager.STATUS_PAUSED -> "Paused"
    DownloadManager.STATUS_SUCCESSFUL -> "Completed"
    DownloadManager.STATUS_FAILED -> "Failed (code ${item.reason})"
    else -> "Status unavailable"
  }

private fun formatBytes(bytes: Long): String =
  when {
    bytes >= 1_000_000_000L -> String.format("%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format("%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format("%.0f KB", bytes / 1_000.0)
    else -> "${bytes} B"
  }
