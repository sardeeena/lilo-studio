package com.example.playback

/** Maps an equalizer band's center frequency to the three user-facing tone controls. */
object EqualizerBandClassifier {
  const val BASS = "bass"
  const val MID = "mid"
  const val TREBLE = "treble"

  fun classify(centerFrequencyHz: Int): String = when {
    centerFrequencyHz < 250 -> BASS
    centerFrequencyHz < 4_000 -> MID
    else -> TREBLE
  }
}
