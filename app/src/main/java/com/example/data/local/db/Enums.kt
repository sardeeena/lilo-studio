package com.example.data.local.db

enum class MediaType(val label: String) {
  AUDIO("Audio"),
  VIDEO("Video"),
}

enum class MediaAvailability {
  AVAILABLE,
  MISSING,
  PERMISSION_REVOKED,
  UNSUPPORTED,
}

enum class RepeatMode(val label: String) {
  OFF("Off"),
  ONE("Repeat One"),
  ALL("Repeat All"),
}

enum class LibraryMediaFilter(val label: String) {
  ALL("All"),
  AUDIO("Audio"),
  VIDEO("Video"),
}
