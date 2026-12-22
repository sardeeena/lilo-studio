package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StudioMagenta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal data class WordCue(val timeMs: Long, val text: String)
internal data class LyricLine(val timeMs: Long?, val text: String, val words: List<WordCue> = emptyList())
private enum class LyricsOrigin { MANUAL, EMBEDDED, AUTOMATIC, NONE }

@Composable
fun LyricsStage(
  mediaId: Long,
  title: String,
  artist: String,
  durationMs: Long,
  positionMs: Long,
  mediaUri: String,
  refreshKey: Int = 0,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val preferences = remember(context) { context.getSharedPreferences("lilo_lyrics", Context.MODE_PRIVATE) }
  var manualLyrics by remember(mediaId) { mutableStateOf(preferences.getString("manual_$mediaId", null)) }
  LaunchedEffect(mediaId, refreshKey) {
    manualLyrics = preferences.getString("manual_$mediaId", null)
  }
  var embeddedLyrics by remember(mediaId) { mutableStateOf(preferences.getString("embedded_$mediaId", null)) }
  var automaticLyrics by remember(mediaId) { mutableStateOf(preferences.getString("automatic_$mediaId", null)) }
  var loading by remember(mediaId) { mutableStateOf(false) }
  var forceOnlineSearch by remember(mediaId) { mutableStateOf(false) }
  var automaticSearchAttempted by remember(mediaId) { mutableStateOf(!automaticLyrics.isNullOrBlank()) }
  var embeddedChecked by remember(mediaId) { mutableStateOf(!embeddedLyrics.isNullOrBlank() || mediaUri.isBlank()) }
  var message by remember(mediaId) { mutableStateOf<String?>(null) }
  val origin = when {
    !manualLyrics.isNullOrBlank() -> LyricsOrigin.MANUAL
    !embeddedLyrics.isNullOrBlank() -> LyricsOrigin.EMBEDDED
    !automaticLyrics.isNullOrBlank() -> LyricsOrigin.AUTOMATIC
    else -> LyricsOrigin.NONE
  }
  val lyrics = manualLyrics?.takeIf(String::isNotBlank)
    ?: embeddedLyrics?.takeIf(String::isNotBlank)
    ?: automaticLyrics.orEmpty()
  val parsed = remember(lyrics) { parseLyrics(lyrics) }
  val timedLines = parsed.filter { it.timeMs != null }
  val activeIndex = timedLines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= positionMs }
  val listState = rememberLazyListState()
  var readingMode by remember(mediaId) { mutableStateOf(false) }
  var readingControlsVisible by remember(mediaId) { mutableStateOf(true) }
  var autoScroll by remember(mediaId) { mutableStateOf(false) }
  var scrollSpeed by remember { mutableStateOf(preferences.getFloat("reading_speed", 0.6f).coerceIn(0.1f, 3f)) }
  var fontSizeSp by remember { mutableStateOf(preferences.getInt("reading_font_size", 20).coerceIn(12, 40)) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) scope.launch {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          val mime = context.contentResolver.getType(uri).orEmpty()
          val name = queryDisplayName(context, uri).orEmpty()
          val isMp3 = mime.startsWith("audio/") || name.endsWith(".mp3", true) || name.endsWith(".mpga", true)
          val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            if (isMp3) readEmbeddedId3Lyrics(stream)
            else stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
          } ?: error("Android could not open the selected file.")
          raw.removePrefix("\uFEFF").trim().takeIf { it.isNotEmpty() }
            ?: error(if (isMp3) "No embedded ID3 lyrics were found in this MP3." else "The selected lyrics file is empty.")
        }.fold(
          onSuccess = { it to null },
          onFailure = { null to (it.message ?: "Could not read the selected file.") },
        )
      }
      val imported = result.first
      if (imported != null) {
        manualLyrics = imported
        preferences.edit().putString("manual_$mediaId", imported).apply()
        message = "Lyrics imported and saved for this track."
      } else message = result.second
    }
  }

  LaunchedEffect(mediaId, mediaUri) {
    if (embeddedLyrics.isNullOrBlank() && mediaUri.isNotBlank()) {
      val result = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.openInputStream(Uri.parse(mediaUri))?.use(::readEmbeddedId3Lyrics)
        }.getOrNull()
      }
      if (!result.isNullOrBlank()) {
        embeddedLyrics = result
        preferences.edit().putString("embedded_$mediaId", result).apply()
      }
    }
    embeddedChecked = true
  }

  LaunchedEffect(mediaId, title, artist, durationMs, manualLyrics, embeddedLyrics, embeddedChecked, forceOnlineSearch) {
    if (embeddedChecked && (forceOnlineSearch || (!automaticSearchAttempted && manualLyrics.isNullOrBlank() && embeddedLyrics.isNullOrBlank() &&
      automaticLyrics.isNullOrBlank())) && title != "Nothing Playing"
    ) {
      automaticSearchAttempted = true
      loading = true
      message = null
      val result = withContext(Dispatchers.IO) { fetchLyricsFromLrclib(title, artist, durationMs) }
      automaticLyrics = result
      if (!result.isNullOrBlank()) preferences.edit().putString("automatic_$mediaId", result).apply()
      else message = "No lyrics found. Load a lyrics file or an MP3 containing embedded lyrics."
      loading = false
      forceOnlineSearch = false
    }
  }

  LaunchedEffect(activeIndex, parsed.size, readingMode) {
    if (!readingMode && activeIndex >= 0 && parsed.isNotEmpty()) {
      listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
    }
  }

  LaunchedEffect(readingMode, autoScroll, scrollSpeed, parsed.size) {
    if (readingMode && autoScroll && parsed.isNotEmpty()) {
      while (true) {
        listState.scrollBy(scrollSpeed)
        delay(16L)
      }
    }
  }

  Surface(modifier = modifier.fillMaxSize(), shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = 0.48f), contentColor = Color.White) {
    Box(modifier = Modifier.background(Color.Black.copy(alpha = 0.30f))) {
      Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
          Column(modifier = Modifier.weight(1f)) {
            Text("LYRICS", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(when (origin) {
              LyricsOrigin.MANUAL -> "YOUR LYRICS"
              LyricsOrigin.EMBEDDED -> "MP3 EMBEDDED LYRICS"
              LyricsOrigin.AUTOMATIC -> "LRCLIB · AUTOMATIC"
              LyricsOrigin.NONE -> if (loading) "SEARCHING…" else "NO LYRICS LOADED"
            }, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
          }
          if (parsed.isEmpty()) {
            Column(horizontalAlignment = Alignment.End) {
              TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                Text("IMPORT LYRICS FILE", color = Color.White)
              }
              TextButton(onClick = { picker.launch(arrayOf("audio/mpeg", "audio/mp3", "application/octet-stream")) }) {
                Text("IMPORT MP3 LYRICS", color = Color.White)
              }
              TextButton(onClick = { forceOnlineSearch = true }, enabled = !loading) {
                Text(if (loading) "SEARCHING…" else "SEARCH ONLINE", color = Color.White)
              }
            }
          }
          if (!manualLyrics.isNullOrBlank()) TextButton(onClick = {
            preferences.edit().remove("manual_$mediaId").apply()
            manualLyrics = null
            message = null
          }) { Text("REMOVE", color = Color.White) }
        }
        if (parsed.isNotEmpty()) {
          Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            TextButton(onClick = {
              readingMode = !readingMode
              autoScroll = false
            }) { Text(if (readingMode) "EXIT READING" else "READING MODE", color = Color.White) }
          }
        }
        if (message != null) {
          Text(
            message.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          )
        }
        if (parsed.isNotEmpty()) {
          val displayLines = if (timedLines.isNotEmpty()) timedLines else parsed
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(top = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) {
            itemsIndexed(displayLines) { index, line ->
              val current = timedLines.isNotEmpty() && index == activeIndex
              val nextLineTime = timedLines.getOrNull(index + 1)?.timeMs
              val lineEndTime = nextLineTime ?: ((line.timeMs ?: positionMs) + 3_500L)
              val displayWords = line.words.ifEmpty {
                if (line.timeMs != null) estimateWordCues(line, nextLineTime) else emptyList()
              }
              val annotated = buildAnnotatedString {
                if (displayWords.isNotEmpty()) {
                  displayWords.forEachIndexed { wordIndex, word ->
                    val nextTime = displayWords.getOrNull(wordIndex + 1)?.timeMs
                    val highlighted = current && positionMs >= word.timeMs &&
                      positionMs < (nextTime ?: lineEndTime)
                    withStyle(SpanStyle(
                      color = if (highlighted) Color.White else Color.White.copy(alpha = if (current) 1f else 0.72f),
                      fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.Medium,
                    )) { append(word.text) }
                  }
                } else append(line.text)
              }
              Text(annotated,
                color = Color.White.copy(alpha = if (current) 1f else if (index < activeIndex) 0.62f else 0.82f),
                fontSize = if (readingMode) fontSizeSp.sp else if (current) 20.sp else 16.sp,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center, maxLines = if (readingMode) Int.MAX_VALUE else 3, overflow = if (readingMode) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp))
            }
          }
            if (readingMode && readingControlsVisible) {
              Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 4.dp).width(216.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.54f),
                contentColor = Color.White,
                tonalElevation = 0.dp,
              ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("READING", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      TextButton(onClick = { readingControlsVisible = false }) {
                        Text("HIDE", color = Color.White, style = MaterialTheme.typography.labelSmall)
                      }
                      TextButton(onClick = { autoScroll = !autoScroll }) {
                        Text(if (autoScroll) "PAUSE" else "PLAY", color = Color.White, style = MaterialTheme.typography.labelSmall)
                      }
                      TextButton(onClick = {
                        autoScroll = false
                        scope.launch { listState.animateScrollToItem(0) }
                      }) { Text("RESET", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                    }
                  }
                  Text("SPEED  ${"%.1f".format(java.util.Locale.US, scrollSpeed)}×", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelSmall)
                  Slider(
                    modifier = Modifier.height(30.dp),
                    value = scrollSpeed,
                    onValueChange = {
                      scrollSpeed = it
                      preferences.edit().putFloat("reading_speed", it).apply()
                    },
                    valueRange = 0.1f..3f,
                  )
                  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("FONT  ${fontSizeSp}sp", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = {
                      fontSizeSp = 20
                      preferences.edit().putInt("reading_font_size", 20).apply()
                    }) { Text("DEFAULT", color = Color.White, style = MaterialTheme.typography.labelSmall) }
                  }
                  Slider(
                    modifier = Modifier.height(30.dp),
                    value = fontSizeSp.toFloat(),
                    onValueChange = {
                      fontSizeSp = it.toInt()
                      preferences.edit().putInt("reading_font_size", fontSizeSp).apply()
                    },
                    valueRange = 12f..40f,
                    steps = 27,
                  )
                }
              }
            } else if (readingMode) {
              Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 4.dp),
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.42f),
                contentColor = Color.White,
                tonalElevation = 0.dp,
              ) {
                TextButton(
                  onClick = { readingControlsVisible = true },
                  modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                  Text("CONTROLS", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        } else Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(message ?: if (loading) "Finding lyrics for $title…" else "Load an .LRC, .TXT, .SRT or MP3 file",
            color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }
  }
}

internal fun parseLyrics(raw: String): List<LyricLine> {
  val lines = raw.removePrefix("\uFEFF").lines()
  val linePattern = Regex("^\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\](.*)$")
  val wordPattern = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
  val lrc = mutableListOf<LyricLine>()
  for (source in lines) {
    val match = linePattern.matchEntire(source.trim()) ?: continue
    val base = timestampMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
    val body = match.groupValues[4]
    val wordMatches = wordPattern.findAll(body).toList()
    val words = mutableListOf<WordCue>()
    if (wordMatches.isNotEmpty()) {
      wordMatches.forEachIndexed { index, wordMatch ->
        val start = wordMatch.range.last + 1
        val end = wordMatches.getOrNull(index + 1)?.range?.first ?: body.length
        val token = body.substring(start, end).trim()
        if (token.isNotEmpty()) words += WordCue(timestampMs(wordMatch.groupValues[1], wordMatch.groupValues[2], wordMatch.groupValues[3]), token + " ")
      }
    }
    val cleanText = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else body.trim()
    val tags = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]").findAll(source).toList()
    if (tags.size > 1) tags.forEach { tag ->
      lrc += LyricLine(timestampMs(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3]), cleanText, words)
    } else lrc += LyricLine(base, cleanText, words)
  }
  if (lrc.isNotEmpty()) return lrc.sortedBy { it.timeMs }

  val srt = mutableListOf<LyricLine>()
  var currentTime: Long? = null
  val srtPattern = Regex("^(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s+-->.*$")
  for (line in lines) {
    val match = srtPattern.matchEntire(line.trim())
    if (match != null) currentTime = match.groupValues[1].toLong() * 3_600_000L +
      match.groupValues[2].toLong() * 60_000L + match.groupValues[3].toLong() * 1_000L + match.groupValues[4].toLong()
    else if (line.isNotBlank() && !line.trim().matches(Regex("^\\d+$")) && currentTime != null) {
      srt += LyricLine(currentTime, line.trim())
    }
  }
  if (srt.isNotEmpty()) return srt.sortedBy { it.timeMs }
  return lines.map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(null, it) }
}

/** Creates approximate word cues for ordinary line-timed lyrics; explicit SYLT/enhanced-LRC cues always win. */
internal fun estimateWordCues(line: LyricLine, nextLineTime: Long?): List<WordCue> {
  val start = line.timeMs ?: return emptyList()
  val tokens = line.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
  if (tokens.isEmpty()) return emptyList()
  val totalWeight = tokens.sumOf { it.length }.coerceAtLeast(1)
  val interval = ((nextLineTime ?: (start + 3_500L)) - start).coerceAtLeast(tokens.size.toLong() * 90L)
  var consumed = 0
  return tokens.map { token ->
    val cue = WordCue(start + interval * consumed / totalWeight, "$token ")
    consumed += token.length
    cue
  }
}

private fun timestampMs(minutes: String, seconds: String, fraction: String): Long {
  val millis = fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
  return minutes.toLong() * 60_000L + seconds.toLong() * 1_000L + millis
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
  return runCatching {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) cursor.getString(0) else null
    }
  }.getOrNull()
}

/** Reads ID3v2 USLT (unsynchronised text) and SYLT (synchronised text) frames. */
internal fun readEmbeddedId3Lyrics(input: InputStream): String? {
  val header = ByteArray(10)
  if (!readFully(input, header) || header.copyOfRange(0, 3).toString(Charsets.ISO_8859_1) != "ID3") return null
  val major = header[3].toInt() and 0xff
  if (major !in 3..4) return null
  val tagSize = synchsafeInt(header, 6)
  if (tagSize <= 0 || tagSize > 16 * 1024 * 1024) return null
  val tag = ByteArray(tagSize)
  if (!readFully(input, tag)) return null
  val data = if ((header[5].toInt() and 0x80) != 0) removeUnsynchronisation(tag) else tag
  var offset = if ((header[5].toInt() and 0x40) != 0) {
    if (major == 3 && data.size >= 4) 4 + int32(data, 0)
    else if (major == 4 && data.size >= 4) 4 + synchsafeInt(data, 0)
    else 0
  } else 0
  while (offset + 10 <= data.size) {
    val id = data.copyOfRange(offset, offset + 4).toString(Charsets.ISO_8859_1)
    if (id.all { it == '\u0000' || it == ' ' }) break
    val frameSize = if (major == 4) synchsafeInt(data, offset + 4) else int32(data, offset + 4)
    if (frameSize <= 0 || offset + 10 + frameSize > data.size) break
    val flags = ((data[offset + 8].toInt() and 0xff) shl 8) or (data[offset + 9].toInt() and 0xff)
    val frame = data.copyOfRange(offset + 10, offset + 10 + frameSize)
    offset += 10 + frameSize
    if ((flags and 0x00c0) != 0 || frame.isEmpty()) continue
    if (id == "SYLT") parseSylt(frame)?.let { return it }
    if (id == "USLT") parseUslt(frame)?.let { return it }
  }
  return null
}

private fun parseUslt(frame: ByteArray): String? {
  if (frame.size < 5) return null
  val encoding = frame[0].toInt() and 0xff
  val terminator = findTerminator(frame, 4, encoding)
  if (terminator < 0) return null
  val textStart = terminator + terminatorLength(encoding)
  val text = decodeText(frame.copyOfRange(textStart, frame.size), encoding).trim()
  return text.takeIf { it.isNotBlank() }
}

private fun parseSylt(frame: ByteArray): String? {
  if (frame.size < 7) return null
  val encoding = frame[0].toInt() and 0xff
  val timestampFormat = frame[4].toInt() and 0xff
  val descriptorEnd = findTerminator(frame, 6, encoding)
  if (descriptorEnd < 0) return null
  var offset = descriptorEnd + terminatorLength(encoding)
  val cues = mutableListOf<Pair<Long, String>>()
  while (offset < frame.size) {
    val end = findTerminator(frame, offset, encoding)
    if (end < 0 || end + terminatorLength(encoding) + 4 > frame.size) break
    val text = decodeText(frame.copyOfRange(offset, end), encoding).trim()
    offset = end + terminatorLength(encoding)
    val stamp = int32(frame, offset).toLong() and 0xffffffffL
    offset += 4
    if (text.isNotBlank()) {
      val timeMs = if (timestampFormat == 2) stamp else stamp * 1_000L / 75L
      cues += timeMs to text
    }
  }
  if (cues.isEmpty()) return null
  return cues.joinToString("\n") { (time, word) ->
    val minutes = time / 60_000L
    val seconds = (time % 60_000L) / 1_000L
    val hundredths = (time % 1_000L) / 10L
    "[%02d:%02d.%02d]<%02d:%02d.%02d>%s".format(
      minutes, seconds, hundredths, minutes, seconds, hundredths, word
    )
  }
}

private fun findTerminator(data: ByteArray, start: Int, encoding: Int): Int {
  val step = if (encoding == 1 || encoding == 2) 2 else 1
  var index = start
  while (index + step <= data.size) {
    if (data[index].toInt() == 0 && (step == 1 || data[index + 1].toInt() == 0)) return index
    index += step
  }
  return -1
}

private fun terminatorLength(encoding: Int) = if (encoding == 1 || encoding == 2) 2 else 1

private fun decodeText(bytes: ByteArray, encoding: Int): String {
  val charset = when (encoding) {
    0 -> Charsets.ISO_8859_1
    1 -> Charsets.UTF_16
    2 -> Charsets.UTF_16BE
    3 -> Charsets.UTF_8
    else -> Charsets.UTF_8
  }
  return runCatching { bytes.toString(charset) }.getOrDefault("")
}

private fun synchsafeInt(bytes: ByteArray, offset: Int): Int =
  ((bytes[offset].toInt() and 0x7f) shl 21) or
    ((bytes[offset + 1].toInt() and 0x7f) shl 14) or
    ((bytes[offset + 2].toInt() and 0x7f) shl 7) or
    (bytes[offset + 3].toInt() and 0x7f)

private fun int32(bytes: ByteArray, offset: Int): Int =
  ((bytes[offset].toInt() and 0xff) shl 24) or
    ((bytes[offset + 1].toInt() and 0xff) shl 16) or
    ((bytes[offset + 2].toInt() and 0xff) shl 8) or
    (bytes[offset + 3].toInt() and 0xff)

private fun removeUnsynchronisation(bytes: ByteArray): ByteArray {
  val output = ByteArrayOutputStream(bytes.size)
  var index = 0
  while (index < bytes.size) {
    output.write(bytes[index].toInt())
    if (bytes[index].toInt() == 0xff && index + 1 < bytes.size && bytes[index + 1].toInt() == 0) index++
    index++
  }
  return output.toByteArray()
}

private fun readFully(input: InputStream, target: ByteArray): Boolean {
  var offset = 0
  while (offset < target.size) {
    val count = input.read(target, offset, target.size - offset)
    if (count <= 0) return false
    offset += count
  }
  return true
}

private fun fetchLyricsFromLrclib(title: String, artist: String, durationMs: Long): String? {
  var connection: HttpURLConnection? = null
  return try {
    val query = buildString {
      append("https://lrclib.net/api/search?track_name=").append(URLEncoder.encode(title, "UTF-8"))
      if (artist.isNotBlank() && artist != "Lilo Studio") append("&artist_name=").append(URLEncoder.encode(artist, "UTF-8"))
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
    val results = JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    var plain: String? = null
    for (index in 0 until results.length()) {
      val item = results.optJSONObject(index) ?: continue
      val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
      val unsynced = item.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
      if (synced != null) return synced
      if (plain == null) plain = unsynced
    }
    plain
  } catch (_: Exception) { null } finally { connection?.disconnect() }
}
