package com.example.ui

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.util.UnstableApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.LibrarySortOption
import com.example.data.local.db.MediaAvailability
import com.example.data.local.db.MediaFolderEntity
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistEntryEntity
import com.example.data.local.db.PlaylistEntryWithMedia
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.PlaylistThumbnailRow
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import com.example.data.media.ScanProgress
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistMutationResult
import com.example.data.repository.PlaylistRepository
import com.example.di.AppContainer
import com.example.playback.PlaybackController
import com.example.playback.Media3PlaybackController
import androidx.media3.common.Player
import com.example.playback.PlaybackSessionSnapshot
import com.example.playback.PlaybackStatus
import com.example.playback.shouldKeepPlaybackInBackground
import com.example.playback.QueueOrderPlanner
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class MainUiState(
  val preferences: UserPreferences = UserPreferences(),
  val mediaItems: List<MediaItemEntity> = emptyList(),
  val filteredMediaItems: List<MediaItemEntity> = emptyList(),
  val folders: List<MediaFolderEntity> = emptyList(),
  val libraryFilter: LibraryMediaFilter = LibraryMediaFilter.ALL,
  val libraryFolderFilter: String? = null,
  val libraryQuery: String = "",
  val librarySort: LibrarySortOption = LibrarySortOption.DATE_ADDED,
  val sortAscending: Boolean = false,
  val scanProgress: ScanProgress = ScanProgress(),
  val isLibraryLoading: Boolean = true,
  val recentlyAdded: List<MediaItemEntity> = emptyList(),
  val playlists: List<PlaylistSummary> = emptyList(),
  val playlistThumbnails: Map<Long, List<PlaylistThumbnailRow>> = emptyMap(),
  val favorites: List<FavoriteWithMedia> = emptyList(),
  val favoriteMediaIds: Set<Long> = emptySet(),
  val history: List<HistoryWithMedia> = emptyList(),
  val continueWatching: List<HistoryWithMedia> = emptyList(),
  val recentlyPlayed: List<HistoryWithMedia> = emptyList(),
  val queue: List<QueueEntryWithMedia> = emptyList(),
  val plannedQueue: List<QueueEntryWithMedia> = emptyList(),
  val playbackState: PlaybackStateEntity = PlaybackStateEntity(),
  val shuffleSeed: Long = PlaybackSessionSnapshot.DEFAULT_SHUFFLE_SEED,
  val isPlaying: Boolean = false,
  val isPlaybackBuffering: Boolean = false,
  val playbackPositionMs: Long = 0L,
  val playbackDurationMs: Long = 0L,
  val playbackErrorMessage: String? = null,
  val statusMessage: String? = null,
) {
  val audioCount: Int
    get() = mediaItems.count { it.mediaType == MediaType.AUDIO }

  val videoCount: Int
    get() = mediaItems.count { it.mediaType == MediaType.VIDEO }

  val currentQueueItem: QueueEntryWithMedia?
    get() = queue.firstOrNull { it.entry.id == playbackState.currentEntryId } ?: queue.firstOrNull()

  val lastActivePlaylist: PlaylistSummary?
    get() =
      playbackState.activePlaylistId?.let { activeId ->
        playlists.firstOrNull { it.playlist.id == activeId }
      }
}

@OptIn(FlowPreview::class)
@AndroidxOptIn(markerClass = [UnstableApi::class])
class MainViewModel(
  private val preferencesRepository: UserPreferencesRepository,
  private val libraryRepository: LibraryRepository,
  private val playlistRepository: PlaylistRepository,
  private val playbackRepository: PlaybackRepository,
  private val playbackController: PlaybackController,
) : ViewModel() {

  private val libraryFilterState = MutableStateFlow(LibraryMediaFilter.ALL)
  private val libraryFolderFilterState = MutableStateFlow<String?>(null)
  private val libraryQueryState = MutableStateFlow("")
  private val librarySortState = MutableStateFlow(LibrarySortOption.DATE_ADDED)
  private val sortAscendingState = MutableStateFlow(false)
  private val shuffleSeedState = MutableStateFlow(PlaybackSessionSnapshot.DEFAULT_SHUFFLE_SEED)
  private val requestedPlaybackEntryId = MutableStateFlow<Long?>(null)
  private val playbackSelectionMutex = Mutex()
  private val statusMessageState = MutableStateFlow<String?>(null)
  private val _bassGainDb = MutableStateFlow(0f)
  private val _midGainDb = MutableStateFlow(0f)
  private val _trebleGainDb = MutableStateFlow(0f)
  val bassGainDb: StateFlow<Float> = _bassGainDb
  val midGainDb: StateFlow<Float> = _midGainDb
  val trebleGainDb: StateFlow<Float> = _trebleGainDb

  private val libraryControlsFlow =
    combine(
      libraryFilterState,
      libraryFolderFilterState,
      libraryQueryState,
      librarySortState,
      sortAscendingState,
    ) { filter, folderTreeUri, query, sort, ascending ->
      LibraryControls(filter, folderTreeUri, query, sort, ascending)
    }

  private val libraryCoreFlow =
    combine(
      libraryRepository.allMedia,
      libraryRepository.recentlyAdded,
      libraryRepository.folders,
      playlistRepository.playlistSummaries,
      playlistRepository.playlistThumbnails,
    ) { media, recent, folders, playlists, thumbs ->
      LibraryCoreBundle(media, recent, folders, playlists, thumbs)
    }

  private val userCollectionsFlow =
    combine(
      libraryRepository.favorites,
      libraryRepository.history,
      libraryRepository.continueWatching,
      libraryRepository.recentlyPlayed,
    ) { favorites, history, continueWatching, recentlyPlayed ->
      UserCollectionsBundle(favorites, history, continueWatching, recentlyPlayed)
    }

  private val playbackBundleFlow =
    combine(
      playbackRepository.queue,
      playbackRepository.playbackState,
      playbackController.session,
      shuffleSeedState,
      requestedPlaybackEntryId,
    ) { queue, playbackState, session, seed, requestedEntryId ->
      val activeEntryId =
        requestedEntryId?.takeIf { requested -> queue.any { it.entry.id == requested } }
          ?: session.currentEntry?.entry?.id?.takeIf { current -> queue.any { it.entry.id == current } }
          ?: playbackState.currentEntryId?.takeIf { persisted -> queue.any { it.entry.id == persisted } }
      val activePosition =
        when {
          requestedEntryId != null && activeEntryId == requestedEntryId -> 0L
          session.currentEntry?.entry?.id == activeEntryId -> session.positionMs
          else -> playbackState.currentPosition
        }
      playbackController.bindQueue(
        queue = queue,
        currentEntryId = activeEntryId,
        positionMs = activePosition,
      )
      playbackController.setRepeatMode(playbackState.repeatMode)
      playbackController.setShuffleEnabled(playbackState.shuffleEnabled, seed)
      PlaybackBundle(
        queue = queue,
        playbackState =
          playbackState.copy(
            currentEntryId = activeEntryId,
            currentPosition = activePosition,
            playbackSpeed = session.playbackSpeed,
          ),
        shuffleSeed = seed,
        isPlaying = session.status == PlaybackStatus.PLAYING,
        isPlaybackBuffering = session.status == PlaybackStatus.BUFFERING,
        playbackPositionMs = session.positionMs,
        playbackDurationMs = session.durationMs,
        playbackErrorMessage = session.errorMessage,
      )
    }

  private val scanProgressFlow =
    libraryRepository.scanProgress ?: MutableStateFlow(ScanProgress())

  init {
    viewModelScope.launch {
      preferencesRepository.userPreferences
        .map { it.defaultPlaybackSpeed }
        .distinctUntilChanged()
        .collect { playbackController.setPlaybackSpeed(it) }
    }
    viewModelScope.launch {
      preferencesRepository.userPreferences
        .map { it.autoPlayNext }
        .distinctUntilChanged()
        .collect { playbackController.setAutoPlayNextEnabled(it) }
    }

    // Count a playback once when a queue entry starts. Pausing/resuming the same
    // entry does not inflate the count; replaying after completion does.
    viewModelScope.launch {
      var lastCountedEntryId: Long? = null
      playbackController.session.collect { snapshot ->
        val current = snapshot.currentEntry
        if (snapshot.status == PlaybackStatus.PLAYING && current != null &&
          current.entry.id != lastCountedEntryId
        ) {
          libraryRepository.recordPlayback(
            mediaId = current.media.id,
            positionMs = snapshot.positionMs,
            incrementPlayCount = true,
          )
          lastCountedEntryId = current.entry.id
        }
        if (snapshot.status == PlaybackStatus.ENDED) {
          current?.let {
            libraryRepository.recordPlayback(it.media.id, 0L, incrementPlayCount = false)
          }
          lastCountedEntryId = null
        }
      }
    }

    // Save real playback position to both the queue state and history. The
    // Resume Playback preference controls whether a position is retained.
    viewModelScope.launch {
      combine(playbackController.session, preferencesRepository.userPreferences) { snapshot, prefs ->
        snapshot to prefs.resumePlayback
      }
        .sample(3_000L)
        .collect { (snapshot, resumeEnabled) ->
          val current = snapshot.currentEntry ?: return@collect
          if (snapshot.status !in setOf(PlaybackStatus.PLAYING, PlaybackStatus.PAUSED, PlaybackStatus.ENDED)) {
            return@collect
          }
          val position = if (resumeEnabled && snapshot.status != PlaybackStatus.ENDED) {
            snapshot.positionMs.coerceAtLeast(0L)
          } else 0L
          playbackRepository.savePlaybackPosition(current.entry.id, position)
          libraryRepository.recordPlayback(
            mediaId = current.media.id,
            positionMs = position,
            incrementPlayCount = false,
          )
        }
    }
  }

  val uiState: StateFlow<MainUiState> =
    combine(
      preferencesRepository.userPreferences,
      libraryCoreFlow,
      libraryControlsFlow,
      userCollectionsFlow,
      combine(playbackBundleFlow, scanProgressFlow, statusMessageState) { playback, scan, status ->
        Triple(playback, scan, status)
      },
    ) { prefs, lib, controls, collections, (playback, scan, statusMsg) ->
      val filtered = applyFilterAndSort(lib.mediaItems, controls)
      val planned =
        QueueOrderPlanner.buildEffectiveOrder(
          canonicalQueue = playback.queue,
          currentEntryId = playback.playbackState.currentEntryId,
          shuffleEnabled = playback.playbackState.shuffleEnabled,
          shuffleSeed = playback.shuffleSeed,
        )
      MainUiState(
        preferences = prefs,
        mediaItems = lib.mediaItems,
        filteredMediaItems = filtered,
        folders = lib.folders,
        libraryFilter = controls.filter,
        libraryFolderFilter = controls.folderTreeUri,
        libraryQuery = controls.query,
        librarySort = controls.sort,
        sortAscending = controls.ascending,
        scanProgress = scan,
        isLibraryLoading = false,
        recentlyAdded = lib.recentlyAdded,
        playlists = lib.playlists,
        playlistThumbnails = lib.playlistThumbnails,
        favorites = collections.favorites,
        favoriteMediaIds = collections.favorites.mapTo(HashSet()) { it.media.id },
        history = collections.history,
        continueWatching = collections.continueWatching,
        recentlyPlayed = collections.recentlyPlayed,
        queue = playback.queue,
        plannedQueue = planned,
        playbackState = playback.playbackState,
        shuffleSeed = playback.shuffleSeed,
        isPlaying = playback.isPlaying,
        isPlaybackBuffering = playback.isPlaybackBuffering,
        playbackPositionMs = playback.playbackPositionMs,
        playbackDurationMs = playback.playbackDurationMs,
        playbackErrorMessage = playback.playbackErrorMessage,
        statusMessage = statusMsg,
      )
    }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
      )

  private fun applyFilterAndSort(
    items: List<MediaItemEntity>,
    controls: LibraryControls,
  ): List<MediaItemEntity> {
    val q = controls.query.trim()
    val filtered =
      items.filter { item ->
        val matchesType =
          when (controls.filter) {
            LibraryMediaFilter.ALL -> true
            LibraryMediaFilter.AUDIO -> item.mediaType == MediaType.AUDIO
            LibraryMediaFilter.VIDEO -> item.mediaType == MediaType.VIDEO
          }
        val matchesQuery =
          q.isEmpty() ||
            item.displayName.contains(q, ignoreCase = true) ||
            item.trackTitle?.contains(q, ignoreCase = true) == true ||
            item.artist?.contains(q, ignoreCase = true) == true ||
            item.album?.contains(q, ignoreCase = true) == true
        val matchesFolder = controls.folderTreeUri == null || item.sourceTreeUri == controls.folderTreeUri
        matchesType && matchesFolder && matchesQuery
      }

    val comparator =
      when (controls.sort) {
        LibrarySortOption.NAME ->
          compareBy<MediaItemEntity> {
            (it.trackTitle?.takeIf { t -> t.isNotBlank() } ?: it.displayName).lowercase()
          }
        LibrarySortOption.DATE_ADDED -> compareBy { it.dateAdded }
        LibrarySortOption.DURATION -> compareBy { it.duration }
        LibrarySortOption.SIZE -> compareBy { it.size }
      }

    return if (controls.ascending) {
      filtered.sortedWith(comparator)
    } else {
      filtered.sortedWith(comparator.reversed())
    }
  }

  fun dismissStatusMessage() {
    statusMessageState.value = null
  }

  fun setLibraryFilter(filter: LibraryMediaFilter) {
    libraryFilterState.value = filter
  }

  fun setLibraryFolderFilter(treeUri: String?) {
    libraryFolderFilterState.value = treeUri
  }

  fun setLibrarySearchQuery(query: String) {
    libraryQueryState.value = query
  }

  fun setLibrarySort(sort: LibrarySortOption) {
    if (librarySortState.value == sort) {
      sortAscendingState.value = !sortAscendingState.value
    } else {
      librarySortState.value = sort
      sortAscendingState.value = sort == LibrarySortOption.NAME
    }
  }

  fun importFolder(treeUri: Uri) {
    libraryRepository.launchFolderImport(viewModelScope, treeUri)
  }

  fun importDocuments(uris: List<Uri>) {
    libraryRepository.launchDocumentsImport(viewModelScope, uris)
  }

  fun importDocumentsIntoPlaylist(playlistId: Long, uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      val scan = libraryRepository.importDocumentsNow(uris)
      val mediaIds =
        uris.mapNotNull { uri -> libraryRepository.getByContentUri(uri.toString()) }
          .filter { it.availabilityStatus == MediaAvailability.AVAILABLE }
          .map { it.id }
      if (mediaIds.isNotEmpty()) {
        playlistRepository.appendMedia(playlistId, mediaIds)
        statusMessageState.value =
          "Added ${mediaIds.size} file${if (mediaIds.size == 1) "" else "s"} to playlist"
      } else {
        statusMessageState.value =
          scan?.errorMessage ?: "No supported audio or video files were imported"
      }
    }
  }

  fun importFolderIntoPlaylist(playlistId: Long, treeUri: Uri) {
    viewModelScope.launch {
      val scan = libraryRepository.importFolderNow(treeUri)
      val mediaIds =
        libraryRepository.getBySourceTreeUri(treeUri.toString())
          .filter { it.availabilityStatus == MediaAvailability.AVAILABLE }
          .map { it.id }
      if (mediaIds.isNotEmpty()) {
        playlistRepository.appendMedia(playlistId, mediaIds)
        statusMessageState.value =
          "Added ${mediaIds.size} file${if (mediaIds.size == 1) "" else "s"} from folder"
      } else {
        statusMessageState.value =
          scan?.errorMessage ?: "No supported audio or video files were found in that folder"
      }
    }
  }

  fun rescanLibrary() {
    libraryRepository.launchRescanAll(viewModelScope)
  }

  fun cancelScan() {
    libraryRepository.cancelScan()
  }

  fun clearIndexedLibrary() {
    libraryFolderFilterState.value = null
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        playbackController.pause()
        requestedPlaybackEntryId.value = null
        playbackRepository.clearQueue()
      }
      libraryRepository.clearIndexedLibrary()
      statusMessageState.value = "Library index cleared. Your original files are untouched."
    }
  }

  fun removeFolderReference(folderId: Long) {
    val folder = uiState.value.folders.firstOrNull { it.id == folderId }
    if (folder?.treeUri == libraryFolderFilterState.value) libraryFolderFilterState.value = null
    viewModelScope.launch { libraryRepository.removeFolderReference(folderId) }
  }

  fun reorderFolderMedia(folderId: Long, orderedMediaIds: List<Long>) {
    val folder = uiState.value.folders.firstOrNull { it.id == folderId } ?: return
    viewModelScope.launch {
      libraryRepository.reorderFolderMedia(folder.treeUri, orderedMediaIds)
    }
  }

  fun toggleFavorite(mediaId: Long) {
    val isCurrentlyFav = uiState.value.favoriteMediaIds.contains(mediaId)
    viewModelScope.launch { libraryRepository.toggleFavorite(mediaId, isCurrentlyFav) }
  }

  suspend fun loadThumbnail(path: String): ImageBitmap? =
    libraryRepository.loadThumbnailBitmap(path)

  // --- M3 Playlist CRUD & Reordering ---

  fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> =
    playlistRepository.observePlaylist(playlistId)

  fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistEntryWithMedia>> =
    playlistRepository.observePlaylistEntries(playlistId)

  suspend fun createPlaylist(
    name: String,
    mediaIds: List<Long> = emptyList(),
  ): PlaylistMutationResult {
    val result = playlistRepository.createPlaylist(rawName = name, mediaIds = mediaIds)
    if (result is PlaylistMutationResult.Success) {
      statusMessageState.value =
        if (mediaIds.isEmpty()) "Playlist created"
        else "Created playlist with ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"}"
    }
    return result
  }

  suspend fun renamePlaylist(playlistId: Long, newName: String): PlaylistMutationResult {
    val result = playlistRepository.renamePlaylist(playlistId = playlistId, newName = newName)
    if (result is PlaylistMutationResult.Success) {
      statusMessageState.value = "Playlist renamed"
    }
    return result
  }

  fun duplicatePlaylist(playlistId: Long) {
    viewModelScope.launch {
      val createdId = playlistRepository.duplicatePlaylist(playlistId)
      if (createdId != null) {
        statusMessageState.value = "Playlist duplicated"
      }
    }
  }

  fun clearPlaylist(playlistId: Long) {
    viewModelScope.launch {
      playlistRepository.clearPlaylist(playlistId)
      statusMessageState.value = "Playlist cleared"
    }
  }

  fun deletePlaylist(playlistId: Long) {
    viewModelScope.launch {
      playlistRepository.deletePlaylist(playlistId)
      statusMessageState.value = "Playlist deleted"
    }
  }

  fun appendMediaToPlaylist(playlistId: Long, mediaIds: List<Long>) {
    if (mediaIds.isEmpty()) return
    viewModelScope.launch {
      playlistRepository.appendMedia(playlistId = playlistId, mediaIds = mediaIds)
      statusMessageState.value =
        "Added ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"} to playlist"
    }
  }

  fun removePlaylistEntries(playlistId: Long, entryIds: Set<Long>) {
    if (entryIds.isEmpty()) return
    viewModelScope.launch {
      playlistRepository.removeEntries(playlistId = playlistId, entryIds = entryIds)
      statusMessageState.value =
        "Removed ${entryIds.size} entr${if (entryIds.size == 1) "y" else "ies"}"
    }
  }

  fun commitPlaylistOrder(playlistId: Long, orderedEntryIds: List<Long>) {
    viewModelScope.launch {
      playlistRepository.reorderEntries(playlistId = playlistId, orderedEntryIds = orderedEntryIds)
    }
  }

  fun updatePlaylistPlaybackPrefs(
    playlistId: Long,
    repeatMode: RepeatMode,
    shufflePreference: Boolean,
  ) {
    viewModelScope.launch {
      playlistRepository.updatePlaylistPlaybackPrefs(
        playlistId = playlistId,
        repeatMode = repeatMode,
        shufflePreference = shufflePreference,
      )
    }
  }

  // --- M3 Separate Playback Queue Operations ---

  /** Play a library item immediately; keep the existing queue but make this item current. */
  fun playMediaNow(mediaId: Long) = startMediaNow(mediaId, resume = false)

  /** Resume from the last saved position when the user has enabled Resume Playback. */
  fun resumeMedia(mediaId: Long) = startMediaNow(mediaId, resume = true)

  private fun startMediaNow(mediaId: Long, resume: Boolean) {
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        val media = libraryRepository.getById(mediaId) ?: return@withLock
        if (media.availabilityStatus != MediaAvailability.AVAILABLE) {
          statusMessageState.value = "This media file is unavailable. Reconnect its folder or import it again."
          return@withLock
        }
        val resumeEnabled = preferencesRepository.userPreferences.first().resumePlayback
        val resumePosition = if (resume && resumeEnabled) libraryRepository.playbackPosition(mediaId) else 0L
        val existing = uiState.value.queue.firstOrNull { it.media.id == mediaId }
        val entryId =
          existing?.entry?.id ?: run {
            val insertedId = playbackRepository.appendMedia(listOf(mediaId)).firstOrNull()
              ?: return@withLock
            uiState.first { state -> state.queue.any { it.entry.id == insertedId } }
            insertedId
          }
        startQueueEntryNow(entryId, resumePosition)
        statusMessageState.value = if (resumePosition > 0L) "Resuming playback" else "Playing selected media"
      }
    }
  }

  private suspend fun startQueueEntryNow(entryId: Long, positionMs: Long = 0L) {
    requestedPlaybackEntryId.value = entryId
    try {
      playbackRepository.setCurrentQueueEntry(entryId, positionMs)

      // Wait on the source-of-truth Room flows, not uiState. uiState also
      // depends on the playback controller session, while the controller
      // itself needs this queue before it can start the selected entry.
      // Waiting for uiState here creates a feedback dependency and can leave
      // playlist taps suspended indefinitely on a cold controller.
      val queue = playbackRepository.queue.first { items ->
        items.any { it.entry.id == entryId }
      }
      val state = playbackRepository.playbackState.first { it.currentEntryId == entryId }

      // Apply the persisted mode directly before binding/starting. The combined UI
      // flow also mirrors these values, but relying on its asynchronous collection
      // here allowed a newly selected playlist to start with the previous mode.
      playbackController.setRepeatMode(state.repeatMode)
      playbackController.setShuffleEnabled(state.shuffleEnabled, shuffleSeedState.value)

      playbackController.bindQueue(
        queue = queue,
        currentEntryId = entryId,
        positionMs = state.currentPosition,
      )
      playbackController.playEntry(entryId)
      if (positionMs > 0L) playbackController.seekTo(positionMs)
    } finally {
      requestedPlaybackEntryId.value = null
    }
  }

  fun appendMediaToQueue(mediaIds: List<Long>) {
    if (mediaIds.isEmpty()) return
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      playbackRepository.appendMedia(mediaIds)
      if (shouldStartPlayback) playbackController.play()
      statusMessageState.value =
        "Added ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"} to queue"
    }
  }

  fun playNextMedia(mediaIds: List<Long>) {
    if (mediaIds.isEmpty()) return
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      playbackRepository.playNextMedia(mediaIds)
      if (shouldStartPlayback) playbackController.play()
      statusMessageState.value =
        "Queued ${mediaIds.size} item${if (mediaIds.size == 1) "" else "s"} to play next"
    }
  }

  fun appendPlaylistToQueue(playlistId: Long) {
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      val entries = playlistRepository.getPlaylistEntriesSync(playlistId)
      if (entries.isNotEmpty()) {
        if (shouldStartPlayback) applyPlaylistPlaybackPreferences(playlistId)
        playbackRepository.appendPlaylistEntries(entries = entries, activePlaylistId = playlistId)
        if (shouldStartPlayback) playbackController.play()
        statusMessageState.value = "Added ${entries.size} playlist entries to queue"
      }
    }
  }

  fun playPlaylistNext(playlistId: Long) {
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      val entries = playlistRepository.getPlaylistEntriesSync(playlistId)
      if (entries.isNotEmpty()) {
        playbackRepository.playNextPlaylistEntries(entries)
        if (shouldStartPlayback) playbackController.play()
        statusMessageState.value = "Queued ${entries.size} playlist entries next"
      }
    }
  }

  fun appendPlaylistEntriesToQueue(entries: List<PlaylistEntryEntity>, activePlaylistId: Long? = null) {
    if (entries.isEmpty()) return
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      playbackRepository.appendPlaylistEntries(entries = entries, activePlaylistId = activePlaylistId)
      if (shouldStartPlayback) playbackController.play()
      statusMessageState.value =
        "Added ${entries.size} entr${if (entries.size == 1) "y" else "ies"} to queue"
    }
  }

  /**
   * Apply a playlist's saved playback modes to the active queue. A fresh seed is
   * used when shuffle is enabled so each explicit playlist start gets a new,
   * stable traversal order for that playback session.
   */
  private suspend fun applyPlaylistPlaybackPreferences(playlistId: Long) {
    val playlist = playlistRepository.getPlaylistById(playlistId) ?: return
    if (playlist.shufflePreference) {
      shuffleSeedState.value = shuffleSeedState.value + 1L
    }
    playbackRepository.setShuffleEnabled(playlist.shufflePreference)
    playbackRepository.setRepeatMode(playlist.repeatMode)
  }

  /**
   * Starts playback from a tapped playlist row and loads the playlist in its
   * existing order, with the selected entry as the active starting point.
   */
  fun playPlaylistEntryNow(
    playlistId: Long,
    entries: List<PlaylistEntryEntity>,
    selectedEntryId: Long,
  ) {
    if (entries.isEmpty()) return
    val startIndex = entries.indexOfFirst { it.id == selectedEntryId }
    if (startIndex < 0) return
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        val selectedMedia = libraryRepository.getById(entries[startIndex].mediaId)
        if (selectedMedia?.availabilityStatus != MediaAvailability.AVAILABLE) {
          statusMessageState.value = "This media file is unavailable. Reconnect its folder or import it again."
          return@withLock
        }
        applyPlaylistPlaybackPreferences(playlistId)
        val queueEntryIds = playbackRepository.replaceWithPlaylistEntries(
          playlistId = playlistId,
          entries = entries,
          startIndex = startIndex,
        )
        val selectedQueueEntryId = queueEntryIds.getOrNull(startIndex) ?: return@withLock
        startQueueEntryNow(selectedQueueEntryId)
        statusMessageState.value = "Playing playlist from selected track"
      }
    }
  }

  fun replaceQueueWithPlaylist(playlistId: Long, entries: List<PlaylistEntryEntity>, startIndex: Int = 0) {
    if (entries.isEmpty()) return
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        val safeStartIndex = startIndex.coerceIn(0, entries.lastIndex)
        applyPlaylistPlaybackPreferences(playlistId)
        val queueEntryIds = playbackRepository.replaceWithPlaylistEntries(
          playlistId = playlistId,
          entries = entries,
          startIndex = safeStartIndex,
        )
        queueEntryIds.getOrNull(safeStartIndex)?.let { startQueueEntryNow(it) }
        statusMessageState.value = "Playing playlist (${entries.size} entries)"
      }
    }
  }

  fun playNextPlaylistEntries(entries: List<PlaylistEntryEntity>) {
    if (entries.isEmpty()) return
    val shouldStartPlayback = uiState.value.queue.isEmpty()
    viewModelScope.launch {
      playbackRepository.playNextPlaylistEntries(entries)
      if (shouldStartPlayback) playbackController.play()
      statusMessageState.value =
        "Queued ${entries.size} entr${if (entries.size == 1) "" else "ies"} next"
    }
  }

  fun removeQueueEntries(queueEntryIds: Set<Long>) {
    if (queueEntryIds.isEmpty()) return
    viewModelScope.launch {
      playbackRepository.removeQueueEntries(queueEntryIds)
      statusMessageState.value = "Removed from queue"
    }
  }

  fun duplicateQueueEntries(queueEntryIds: Set<Long>) {
    if (queueEntryIds.isEmpty()) return
    viewModelScope.launch {
      playbackRepository.duplicateQueueEntries(queueEntryIds)
      statusMessageState.value = "Duplicated queue entr${if (queueEntryIds.size == 1) "y" else "ies"}"
    }
  }

  fun commitQueueOrder(orderedQueueIds: List<Long>) {
    viewModelScope.launch {
      playbackRepository.reorderQueue(orderedQueueIds)
    }
  }

  fun clearQueue() {
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        playbackController.pause()
        requestedPlaybackEntryId.value = null
        playbackRepository.clearQueue()
      }
      statusMessageState.value = "Queue cleared"
    }
  }

  fun selectCurrentQueueEntry(queueEntryId: Long) {
    viewModelScope.launch {
      playbackSelectionMutex.withLock {
        if (uiState.value.queue.none { it.entry.id == queueEntryId }) return@withLock
        startQueueEntryNow(queueEntryId)
      }
    }
  }

  fun closeVideoPlayback() {
    viewModelScope.launch {
      // Serialize close with taps so a just-selected track cannot be cleared by
      // the close coroutine finishing after the selection coroutine starts.
      playbackSelectionMutex.withLock {
        playbackController.pause()
        requestedPlaybackEntryId.value = null
        playbackRepository.clearQueue()
      }
      statusMessageState.value = "Video closed"
    }
  }

  val mediaPlayer: Player?
    get() = (playbackController as? Media3PlaybackController)?.player

  fun togglePlayback() {
    playbackController.togglePlayPause()
  }

  fun setPlaybackVolume(volume: Float) {
    playbackController.setVolume(volume)
  }

  fun setEqualizerGain(band: String, gainDb: Float) {
    val safeGain = gainDb.coerceIn(-10f, 10f)
    when (band) {
      "bass" -> _bassGainDb.value = safeGain
      "mid" -> _midGainDb.value = safeGain
      "treble" -> _trebleGainDb.value = safeGain
      else -> return
    }
    playbackController.setEqualizerGain(band, safeGain)
  }

  fun seekPlayback(positionMs: Long) {
    playbackController.seekTo(positionMs)
  }

  fun setPlaybackSpeed(speed: Float) {
    playbackController.setPlaybackSpeed(speed)
    viewModelScope.launch { preferencesRepository.setDefaultPlaybackSpeed(speed) }
  }

  fun toggleQueueShuffle() {
    val nextEnabled = !uiState.value.playbackState.shuffleEnabled
    if (nextEnabled) {
      shuffleSeedState.value = shuffleSeedState.value + 1L
    }
    viewModelScope.launch {
      playbackRepository.setShuffleEnabled(nextEnabled)
      playbackController.setShuffleEnabled(nextEnabled, shuffleSeedState.value)
    }
  }

  fun cycleQueueRepeatMode() {
    val nextMode =
      when (uiState.value.playbackState.repeatMode) {
        RepeatMode.OFF -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.OFF
      }
    viewModelScope.launch {
      playbackRepository.setRepeatMode(nextMode)
      playbackController.setRepeatMode(nextMode)
    }
  }

  // --- Preferences & M4 Prepared Controls ---

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setDefaultPlaybackSpeed(speed: Float) {
    playbackController.setPlaybackSpeed(speed)
    viewModelScope.launch { preferencesRepository.setDefaultPlaybackSpeed(speed) }
  }

  fun setResumePlayback(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setResumePlayback(enabled)
      if (!enabled) {
        libraryRepository.clearResumePositions()
        uiState.value.currentQueueItem?.entry?.id?.let { entryId ->
          playbackRepository.savePlaybackPosition(entryId, 0L)
        }
      }
    }
  }

  fun setRepeatPreference(mode: RepeatMode) {
    viewModelScope.launch {
      preferencesRepository.setRepeatPreference(mode)
      playbackRepository.setRepeatMode(mode)
    }
  }

  fun setShufflePreference(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setShufflePreference(enabled)
      playbackRepository.setShuffleEnabled(enabled)
    }
  }

  fun setSubtitlesEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setSubtitlesEnabled(enabled) }
  }

  fun setSubtitleFontSizeSp(sizeSp: Int) {
    viewModelScope.launch { preferencesRepository.setSubtitleFontSizeSp(sizeSp) }
  }

  fun setBackgroundAudioEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setBackgroundAudioEnabled(enabled) }
  }

  /** Apply the background-audio preference when the activity leaves the foreground. */
  fun onAppBackgrounded(isInPictureInPicture: Boolean = false) {
    val state = uiState.value
    val current = state.currentQueueItem?.media
    val playbackStatus = playbackController.session.value.status
    // Keep a PiP video alive while it is buffering as well as while frames are actively playing.
    // This avoids a lifecycle race where ON_STOP arrives during initial decoder preparation.
    val keepPlayback = shouldKeepPlaybackInBackground(
      backgroundAudioEnabled = state.preferences.backgroundAudioEnabled,
      mediaType = current?.mediaType,
      isPictureInPicture = isInPictureInPicture,
      isPlaying = state.isPlaying || playbackStatus == PlaybackStatus.PLAYING,
      isBuffering = playbackStatus == PlaybackStatus.BUFFERING,
    )
    if (!keepPlayback) playbackController.pause()
  }

  fun setRememberBrightness(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setRememberBrightness(enabled) }
  }

  fun setPlayerBrightness(brightness: Float) {
    viewModelScope.launch { preferencesRepository.setPlayerBrightness(brightness) }
  }

  fun setAutoPlayNext(enabled: Boolean) {
    playbackController.setAutoPlayNextEnabled(enabled)
    viewModelScope.launch { preferencesRepository.setAutoPlayNext(enabled) }
  }

  fun setComplimentNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setComplimentNotificationsEnabled(enabled) }
  }

  fun skipNextInQueue() {
    playbackController.skipNext()
  }

  fun skipPreviousInQueue() {
    playbackController.skipPrevious()
  }

  override fun onCleared() {
    // PlaybackController is application-scoped by AppContainer, not ViewModel-scoped.
    // Releasing it here permanently disables the singleton if Android recreates the
    // Activity after backgrounding the app. The MediaSessionService owns playback
    // lifetime; keep the controller connected across Activity/ViewModel recreation.
    super.onCleared()
  }

  private data class LibraryControls(
    val filter: LibraryMediaFilter,
    val folderTreeUri: String?,
    val query: String,
    val sort: LibrarySortOption,
    val ascending: Boolean,
  )

  private data class LibraryCoreBundle(
    val mediaItems: List<MediaItemEntity>,
    val recentlyAdded: List<MediaItemEntity>,
    val folders: List<MediaFolderEntity>,
    val playlists: List<PlaylistSummary>,
    val playlistThumbnails: Map<Long, List<PlaylistThumbnailRow>>,
  )

  private data class UserCollectionsBundle(
    val favorites: List<FavoriteWithMedia>,
    val history: List<HistoryWithMedia>,
    val continueWatching: List<HistoryWithMedia>,
    val recentlyPlayed: List<HistoryWithMedia>,
  )

  private data class PlaybackBundle(
    val queue: List<QueueEntryWithMedia>,
    val playbackState: PlaybackStateEntity,
    val shuffleSeed: Long,
    val isPlaying: Boolean,
    val isPlaybackBuffering: Boolean,
    val playbackPositionMs: Long,
    val playbackDurationMs: Long,
    val playbackErrorMessage: String?,
  )

  companion object {
    fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        MainViewModel(
          preferencesRepository = container.userPreferencesRepository,
          libraryRepository = container.libraryRepository,
          playlistRepository = container.playlistRepository,
          playbackRepository = container.playbackRepository,
          playbackController = container.playbackController,
        )
      }
    }
  }
}
