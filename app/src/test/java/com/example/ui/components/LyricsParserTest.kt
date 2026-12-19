package com.example.ui.components

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {
  @Test fun enhancedLrcParsesWordTimestamps() {
    val lines = parseLyrics("[00:10.00]<00:10.10>Hello <00:10.80>world")
    assertEquals(1, lines.size)
    assertEquals(10_000L, lines.single().timeMs)
    assertEquals("Hello world", lines.single().text)
    assertEquals(listOf(10_100L, 10_800L), lines.single().words.map { it.timeMs })
  }

  @Test fun ordinaryLrcParsesLineTimestamps() {
    val lines = parseLyrics("[01:02.50]A lyric line")
    assertEquals(62_500L, lines.single().timeMs)
    assertEquals("A lyric line", lines.single().text)
    assertTrue(lines.single().words.isEmpty())
  }

  @Test fun plainTextRemainsUnsynchronised() {
    val lines = parseLyrics("First line\nSecond line")
    assertEquals(listOf("First line", "Second line"), lines.map { it.text })
    assertTrue(lines.all { it.timeMs == null })
  }

  @Test fun srtParsesCueTimes() {
    val lines = parseLyrics("1\n00:00:02,250 --> 00:00:04,000\nA subtitle")
    assertEquals(2_250L, lines.single().timeMs)
    assertEquals("A subtitle", lines.single().text)
  }

  @Test fun readsId3UnsynchronisedLyricsFrame() {
    val payload = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + "Embedded words".toByteArray()
    val lyrics = readEmbeddedId3Lyrics(ByteArrayInputStream(id3Tag("USLT", payload)))
    assertEquals("Embedded words", lyrics)
  }

  @Test fun readsId3SynchronisedLyricsAsWordTimedLrc() {
    val payload = ByteArrayOutputStream().apply {
      write(byteArrayOf(3))
      write("eng".toByteArray())
      write(byteArrayOf(2, 1, 0)) // milliseconds, lyrics, empty descriptor
      write("Hello".toByteArray()); write(0); write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(1_000).array())
      write("world".toByteArray()); write(0); write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(1_600).array())
    }.toByteArray()
    val lyrics = readEmbeddedId3Lyrics(ByteArrayInputStream(id3Tag("SYLT", payload)))!!
    val lines = parseLyrics(lyrics)
    assertEquals(2, lines.size)
    assertEquals(1_000L, lines[0].timeMs)
    assertEquals("Hello", lines[0].text)
    assertEquals(1_600L, lines[1].words.single().timeMs)
  }


  @Test fun lineTimedLyricsReceiveEstimatedWordCues() {
    val line = parseLyrics("[00:10.00]Hello beautiful world").single()
    val cues = estimateWordCues(line, 14_000L)
    assertEquals(3, cues.size)
    assertEquals(10_000L, cues.first().timeMs)
    assertTrue(cues[1].timeMs > cues[0].timeMs)
    assertTrue(cues[2].timeMs > cues[1].timeMs)
  }

  private fun id3Tag(frameId: String, payload: ByteArray): ByteArray {
    val frame = ByteArrayOutputStream().apply {
      write(frameId.toByteArray())
      write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
      write(byteArrayOf(0, 0))
      write(payload)
    }.toByteArray()
    val size = frame.size
    val header = byteArrayOf(
      'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
      ((size shr 21) and 0x7f).toByte(),
      ((size shr 14) and 0x7f).toByte(),
      ((size shr 7) and 0x7f).toByte(),
      (size and 0x7f).toByte(),
    )
    return header + frame
  }
}
