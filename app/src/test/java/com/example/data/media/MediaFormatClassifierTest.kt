package com.example.data.media

import android.provider.DocumentsContract
import com.example.data.local.db.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFormatClassifierTest {

  @Test
  fun `classifies audio and video MIME types reliably`() {
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/mpeg", "song.mp3"))
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/flac", "lossless.flac"))
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/mp4", "track.m4a"))
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/ogg", "voice.ogg"))
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/opus", "podcast.opus"))
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("audio/wav", "sample.wav"))

    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify("video/mp4", "movie.mp4"))
    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify("video/x-matroska", "clip.mkv"))
    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify("video/webm", "stream.webm"))
    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify("video/3gpp", "mobile.3gp"))
  }

  @Test
  fun `ignores directories and unrelated document MIME types`() {
    assertTrue(MediaFormatClassifier.isDirectory(DocumentsContract.Document.MIME_TYPE_DIR))
    assertNull(
      MediaFormatClassifier.classify(DocumentsContract.Document.MIME_TYPE_DIR, "Subfolder")
    )
    assertNull(MediaFormatClassifier.classify("image/jpeg", "cover.jpg"))
    assertNull(MediaFormatClassifier.classify("application/pdf", "manual.pdf"))
    assertNull(MediaFormatClassifier.classify("text/plain", "notes.txt"))
  }

  @Test
  fun `falls back to known extension when provider reports an unknown or mismatched MIME`() {
    assertEquals(MediaType.AUDIO, MediaFormatClassifier.classify("application/x-vendor-audio", "demo.mp3"))
    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify("application/octet-stream; charset=binary", "concert.mkv"))
    assertNull(MediaFormatClassifier.classify("application/pdf", "manual.pdf"))
  }

  @Test
  fun `falls back to extension only when MIME is generic octet-stream or missing`() {
    assertEquals(
      MediaType.AUDIO,
      MediaFormatClassifier.classify("application/octet-stream", "demo.flac"),
    )
    assertEquals(MediaType.VIDEO, MediaFormatClassifier.classify(null, "concert.mkv"))
    assertNull(MediaFormatClassifier.classify("application/octet-stream", "archive.zip"))
  }
}
