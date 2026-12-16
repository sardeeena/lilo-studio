package com.example.data.local.db

enum class VideoAvailability {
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
