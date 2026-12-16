package com.example.data.local.db

enum class MediaType(val label: String) {
  AUDIO("Audio"),
  VIDEO("Video"),
}

enum class MediaAvailability(val label: String) {
  AVAILABLE("Available"),
  MISSING("Missing"),
  PERMISSION_REVOKED("Permission Revoked"),
  UNSUPPORTED("Unsupported"),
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

enum class LibrarySortOption(val label: String) {
  NAME("Name"),
  DATE_ADDED("Date Added"),
  DURATION("Duration"),
  SIZE("Size"),
}
