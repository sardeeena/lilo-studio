package com.example.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class EqualizerBandClassifierTest {
  @Test
  fun `frequencies are grouped into bass mid and treble`() {
    assertEquals(EqualizerBandClassifier.BASS, EqualizerBandClassifier.classify(60))
    assertEquals(EqualizerBandClassifier.BASS, EqualizerBandClassifier.classify(249))
    assertEquals(EqualizerBandClassifier.MID, EqualizerBandClassifier.classify(250))
    assertEquals(EqualizerBandClassifier.MID, EqualizerBandClassifier.classify(1_000))
    assertEquals(EqualizerBandClassifier.MID, EqualizerBandClassifier.classify(3_999))
    assertEquals(EqualizerBandClassifier.TREBLE, EqualizerBandClassifier.classify(4_000))
    assertEquals(EqualizerBandClassifier.TREBLE, EqualizerBandClassifier.classify(12_000))
  }
}
