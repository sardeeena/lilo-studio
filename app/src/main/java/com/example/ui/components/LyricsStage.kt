package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StudioMagenta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private data class LyricLine(val timeMs: Long?, val text: String)

private enum class LyricsOrigin { MANUAL, AUTOMATIC, NONE }

@Composable
fun LyricsStage(
  mediaId: Long,
  title: String,
  artist: String,
  durationMs: Long,
  positionMs: Long,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val preferences = remember(context) {
    context.getSharedPreferences("lilo_lyrics", Context.MODE_PRIVATE)
  }
  var manualLyrics by remember(mediaId) {
    mutableStateOf(preferences.getString("manual_$mediaId", null))
  }
  var automaticLyrics by remember(mediaId) {
    mutableStateOf(preferences.getString("automatic_$mediaId", null))
  }
  var loading by remember(mediaId) { mutableStateOf(false) }
  var message by remember(mediaId) { mutableStateOf<String?>(null) }
  val origin = when {
    !manualLyrics.isNullOrBlank() -> LyricsOrigin.MANUAL
    !automaticLyrics.isNullOrBlank() -> LyricsOrigin.AUTOMATIC
    else -> LyricsOrigin.NONE
  }
  val lyrics = manualLyrics?.takeIf { it.isNotBlank() } ?: automaticLyrics.orEmpty()
  val parsed = remember(lyrics) { parseLyrics(lyrics) }
  val timedLines = parsed.filter { it.timeMs != null }
  val activeIndex = if (timedLines.isEmpty()) -1 else {
    timedLines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= positionMs }.coerceAtLeast(0)
  }
  val listState = rememberLazyListState()

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        val text = withContext(Dispatchers.IO) {
          runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
          }.getOrNull()
        }
        if (!text.isNullOrBlank()) {
          manualLyrics = text
          preferences.edit().putString("manual_$mediaId", text).apply()
          message = "Your lyrics are saved for this track."
        } else {
          message = "Couldn't read that lyrics file. Try an LRC, TXT, or SRT file."
        }
      }
    }
  }

  LaunchedEffect(mediaId, title, artist, durationMs, manualLyrics) {
    if (manualLyrics.isNullOrBlank() && automaticLyrics.isNullOrBlank() && title != "Nothing Playing") {
      loading = true
      message = null
      val result = withContext(Dispatchers.IO) {
        fetchLyricsFromLrclib(title, artist, durationMs)
      }
      automaticLyrics = result
      if (!result.isNullOrBlank()) {
        preferences.edit().putString("automatic_$mediaId", result).apply()
      } else {
        message = "No automatic lyrics found. You can load your own file."
      }
      loading = false
    }
  }

  LaunchedEffect(activeIndex, parsed.size) {
    if (activeIndex >= 0 && parsed.isNotEmpty()) {
      listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth().height(320.dp),
    shape = RoundedCornerShape(24.dp),
    color = Color(0xFF111116),
  ) {
    Box(
      modifier = Modifier.background(
        Brush.verticalGradient(
          listOf(Color(0xFF211329), Color(0xFF111116), Color(0xFF09090D)),
        ),
      ),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("LYRICS", color = StudioMagenta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(
              when (origin) {
                LyricsOrigin.MANUAL -> "YOUR LYRICS"
                LyricsOrigin.AUTOMATIC -> "LRCLIB · AUTOMATIC"
                LyricsOrigin.NONE -> if (loading) "SEARCHING FOR LYRICS…" else "NO LYRICS LOADED"
              },
              color = Color.White.copy(alpha = 0.58f),
              style = MaterialTheme.typography.labelSmall,
            )
          }
          TextButton(onClick = { picker.launch(arrayOf("text/*", "application/octet-stream", "application/x-subrip")) }) {
            Text("LOAD FILE", color = StudioMagenta)
          }
          if (manualLyrics != null) {
            TextButton(onClick = {
              preferences.edit().remove("manual_$mediaId").apply()
              manualLyrics = null
              message = "Manual lyrics removed. Automatic lyrics will be used if available."
            }) { Text("REMOVE", color = Color.White.copy(alpha = 0.7f)) }
          }
        }

        if (parsed.isNotEmpty()) {
          if (timedLines.isEmpty()) {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(top = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              itemsIndexed(parsed) { _, line ->
                Text(
                  line.text,
                  color = Color.White.copy(alpha = 0.88f),
                  textAlign = TextAlign.Center,
                  style = MaterialTheme.typography.titleMedium,
                )
              }
            }
          } else {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize().padding(top = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
              itemsIndexed(timedLines) { index, line ->
                Text(
                  line.text,
                  color = if (index == activeIndex) Color.White else Color.White.copy(alpha = if (index < activeIndex) 0.38f else 0.62f),
                  fontSize = if (index == activeIndex) 20.sp else 16.sp,
                  fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Medium,
                  textAlign = TextAlign.Center,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
              }
            }
          }
        } else {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
              message ?: if (loading) "Finding lyrics for $title…" else "Load an .LRC, .TXT or .SRT file",
              color = Color.White.copy(alpha = 0.68f),
              textAlign = TextAlign.Center,
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      }
    }
  }
}

private fun parseLyrics(raw: String): List<LyricLine> {
  val lines = raw.replace("\uFEFF", "").lines()
  val lrcPattern = Regex("^\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\](.*)$")
  val srtPattern = Regex("^(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s+-->.*$")
  val lrc = mutableListOf<LyricLine>()
  lines.forEach { line ->
    val match = lrcPattern.matchEntire(line.trim())
    if (match != null) {
      val minutes = match.groupValues[1].toLong()
      val seconds = match.groupValues[2].toLong()
      val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
      val text = match.groupValues[4].trim()
      val timestamps = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
      val allTimes = timestamps.findAll(line).map { found ->
        val minute = found.groupValues[1].toLong()
        val second = found.groupValues[2].toLong()
        val millis = found.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        minute * 60_000L + second * 1_000L + millis
      }.toList()
      if (allTimes.isEmpty()) lrc += LyricLine(minutes * 60_000L + seconds * 1_000L + fraction, text)
      else allTimes.forEach { lrc += LyricLine(it, text) }
    }
  }
  if (lrc.isNotEmpty()) return lrc.sortedBy { it.timeMs }

  val srt = mutableListOf<LyricLine>()
  var currentTime: Long? = null
  lines.forEach { line ->
    val match = srtPattern.matchEntire(line.trim())
    if (match != null) {
      val h = match.groupValues[1].toLong()
      val m = match.groupValues[2].toLong()
      val s = match.groupValues[3].toLong()
      val ms = match.groupValues[4].toLong()
      currentTime = h * 3_600_000L + m * 60_000L + s * 1_000L + ms
    } else if (line.isNotBlank() && !line.trim().matches(Regex("^\\d+$"))) {
      val time = currentTime
      if (time != null) srt += LyricLine(time, line.trim())
    }
  }
  if (srt.isNotEmpty()) return srt.sortedBy { it.timeMs }
  return lines.map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(null, it) }
}

private fun fetchLyricsFromLrclib(title: String, artist: String, durationMs: Long): String? {
  var connection: HttpURLConnection? = null
  return try {
    val query = buildString {
      append("https://lrclib.net/api/search?track_name=")
      append(URLEncoder.encode(title, "UTF-8"))
      if (artist.isNotBlank() && artist != "Lilo Studio") {
        append("&artist_name=")
        append(URLEncoder.encode(artist, "UTF-8"))
      }
      if (durationMs > 0L) append("&duration=").append((durationMs / 1_000L).toInt())
    }
    connection = (URL(query).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 6_000
      readTimeout = 6_000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("User-Agent", "LiloStudio/1.0 (Android music player)")
    }
    if (connection.responseCode !in 200..299) return null
    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    val results = JSONArray(body)
    var bestSynced: String? = null
    var bestPlain: String? = null
    for (index in 0 until results.length()) {
      val item = results.optJSONObject(index) ?: continue
      val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
      val plain = item.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
      if (synced != null) { bestSynced = synced; break }
      if (bestPlain == null) bestPlain = plain
    }
    bestSynced ?: bestPlain
  } catch (_: Exception) {
    null
  } finally {
    connection?.disconnect()
  }
}
