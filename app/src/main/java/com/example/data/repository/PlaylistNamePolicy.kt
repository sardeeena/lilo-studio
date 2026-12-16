package com.example.data.repository

enum class PlaylistNameError(val message: String) {
  BLANK("Playlist name cannot be empty."),
  TOO_LONG("Playlist name must be 64 characters or fewer."),
  DUPLICATE("A playlist with this name already exists."),
}

sealed interface PlaylistMutationResult {
  data class Success(val playlistId: Long) : PlaylistMutationResult

  data class ValidationError(val error: PlaylistNameError) : PlaylistMutationResult
}

object PlaylistNamePolicy {
  const val MAX_NAME_LENGTH = 64

  fun normalize(rawName: String): String =
    rawName.replace('\n', ' ').replace('\r', ' ').trim()

  fun validate(
    rawName: String,
    existingPlaylists: List<Pair<Long, String>>,
    ignorePlaylistId: Long? = null,
  ): PlaylistNameError? {
    val normalized = normalize(rawName)
    if (normalized.isEmpty()) return PlaylistNameError.BLANK
    if (normalized.length > MAX_NAME_LENGTH) return PlaylistNameError.TOO_LONG
    val conflict =
      existingPlaylists.any { (id, name) ->
        id != ignorePlaylistId && normalize(name).equals(normalized, ignoreCase = true)
      }
    return if (conflict) PlaylistNameError.DUPLICATE else null
  }

  fun generateCopyName(
    sourceName: String,
    existingNames: Collection<String>,
  ): String {
    val normalizedExisting = existingNames.mapTo(HashSet()) { normalize(it).lowercase() }
    val cleanBase = normalize(sourceName).ifEmpty { "Playlist" }

    fun candidate(suffix: String): String {
      val maxBaseLen = (MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)
      val prefix = cleanBase.take(maxBaseLen).trimEnd()
      return "$prefix$suffix"
    }

    val first = candidate(" (Copy)")
    if (first.lowercase() !in normalizedExisting) return first

    var counter = 2
    while (counter < 10_000) {
      val next = candidate(" (Copy $counter)")
      if (next.lowercase() !in normalizedExisting) return next
      counter++
    }
    return candidate(" (${System.currentTimeMillis() % 10_000})")
  }
}
