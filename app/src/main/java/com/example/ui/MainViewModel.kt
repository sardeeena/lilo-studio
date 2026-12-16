package com.example.ui

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.LibrarySortOption
import com.example.data.local.db.MediaFolderEntity
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
import com.example.data.media.ScanProgress
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistRepository
import com.example.di.AppContainer
import com.example.playback.PlaybackController
import com.example.playback.PlaybackStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
  val preferences: UserPreferences = UserPreferences(),
  val mediaItems: List<MediaItemEntity> = emptyList(),
  val filteredMediaItems: List<MediaItemEntity> = emptyList(),
  val folders: List<MediaFolderEntity> = emptyList(),
  val libraryFilter: LibraryMediaFilter = LibraryMediaFilter.ALL,
  val libraryQuery: String = "",
  val librarySort: LibrarySortOption = LibrarySortOption.DATE_ADDED,
  val sortAscending: Boolean = false,
  val scanProgress: ScanProgress = ScanProgress(),
  val isLibraryLoading: Boolean = true,
  val recentlyAdded: List<MediaItemEntity> = emptyList(),
  val playlists: List<PlaylistSummary> = emptyList(),
  val favorites: List<FavoriteWithMedia> = emptyList(),
  val favoriteMediaIds: Set<Long> = emptySet(),
  val history: List<HistoryWithMedia> = emptyList(),
  val continueWatching: List<HistoryWithMedia> = emptyList(),
  val recentlyPlayed: List<HistoryWithMedia> = emptyList(),
  val queue: List<QueueEntryWithMedia> = emptyList(),
  val playbackState: PlaybackStateEntity = PlaybackStateEntity(),
  val isPlaying: Boolean = false,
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
      } ?: playlists.firstOrNull()
}

class MainViewModel(
  private val preferencesRepository: UserPreferencesRepository,
  private val libraryRepository: LibraryRepository,
  private val playlistRepository: PlaylistRepository,
  private val playbackRepository: PlaybackRepository,
  private val playbackController: PlaybackController,
) : ViewModel() {

  private val libraryFilterState = MutableStateFlow(LibraryMediaFilter.ALL)
  private val libraryQueryState = MutableStateFlow("")
  private val librarySortState = MutableStateFlow(LibrarySortOption.DATE_ADDED)
  private val sortAscendingState = MutableStateFlow(false)

  private val libraryControlsFlow =
    combine(
      libraryFilterState,
      libraryQueryState,
      librarySortState,
      sortAscendingState,
    ) { filter, query, sort, ascending ->
      LibraryControls(filter, query, sort, ascending)
    }

  private val libraryCoreFlow =
    combine(
      libraryRepository.allMedia,
      libraryRepository.recentlyAdded,
      libraryRepository.folders,
      playlistRepository.playlistSummaries,
      libraryRepository.favorites,
    ) { media, recent, folders, playlists, favorites ->
      LibraryCoreBundle(media, recent, folders, playlists, favorites)
    }

  private val historyBundleFlow =
    combine(
      libraryRepository.history,
      libraryRepository.continueWatching,
      libraryRepository.recentlyPlayed,
    ) { history, continueWatching, recentlyPlayed ->
      HistoryBundle(history, continueWatching, recentlyPlayed)
    }

  private val playbackBundleFlow =
    combine(
      playbackRepository.queue,
      playbackRepository.playbackState,
      playbackController.session,
    ) { queue, playbackState, session ->
      playbackController.bindQueue(
        queue = queue,
        currentEntryId = playbackState.currentEntryId,
        positionMs = playbackState.currentPosition,
      )
      PlaybackBundle(
        queue = queue,
        playbackState = playbackState,
        isPlaying = session.status == PlaybackStatus.PLAYING,
      )
    }

  private val scanProgressFlow =
    libraryRepository.scanProgress ?: MutableStateFlow(ScanProgress())

  val uiState: StateFlow<MainUiState> =
    combine(
      preferencesRepository.userPreferences,
      libraryCoreFlow,
      libraryControlsFlow,
      historyBundleFlow,
      combine(playbackBundleFlow, scanProgressFlow) { playback, scan -> playback to scan },
    ) { prefs, lib, controls, hist, playbackAndScan ->
      val (playback, scan) = playbackAndScan
      val filtered = applyFilterAndSort(lib.mediaItems, controls)
      MainUiState(
        preferences = prefs,
        mediaItems = lib.mediaItems,
        filteredMediaItems = filtered,
        folders = lib.folders,
        libraryFilter = controls.filter,
        libraryQuery = controls.query,
        librarySort = controls.sort,
        sortAscending = controls.ascending,
        scanProgress = scan,
        isLibraryLoading = false,
        recentlyAdded = lib.recentlyAdded,
        playlists = lib.playlists,
        favorites = lib.favorites,
        favoriteMediaIds = lib.favorites.mapTo(HashSet()) { it.media.id },
        history = hist.history,
        continueWatching = hist.continueWatching,
        recentlyPlayed = hist.recentlyPlayed,
        queue = playback.queue,
        playbackState = playback.playbackState,
        isPlaying = playback.isPlaying,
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
        matchesType && matchesQuery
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

  fun setLibraryFilter(filter: LibraryMediaFilter) {
    libraryFilterState.value = filter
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

  fun rescanLibrary() {
    libraryRepository.launchRescanAll(viewModelScope)
  }

  fun cancelScan() {
    libraryRepository.cancelScan()
  }

  fun removeFolderReference(folderId: Long) {
    viewModelScope.launch { libraryRepository.removeFolderReference(folderId) }
  }

  fun toggleFavorite(mediaId: Long) {
    val isCurrentlyFav = uiState.value.favoriteMediaIds.contains(mediaId)
    viewModelScope.launch { libraryRepository.toggleFavorite(mediaId, isCurrentlyFav) }
  }

  suspend fun loadThumbnail(path: String): ImageBitmap? =
    libraryRepository.loadThumbnailBitmap(path)

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setDefaultPlaybackSpeed(speed: Float) {
    viewModelScope.launch { preferencesRepository.setDefaultPlaybackSpeed(speed) }
  }

  fun setResumePlayback(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setResumePlayback(enabled) }
  }

  fun setRepeatPreference(mode: RepeatMode) {
    viewModelScope.launch { preferencesRepository.setRepeatPreference(mode) }
  }

  fun setShufflePreference(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setShufflePreference(enabled) }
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

  fun setRememberBrightness(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setRememberBrightness(enabled) }
  }

  fun setAutoPlayNext(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setAutoPlayNext(enabled) }
  }

  fun toggleMiniPlayerPlayPause() {
    playbackController.togglePlayPause()
  }

  fun skipNextInQueue() {
    playbackController.skipNext()
  }

  fun skipPreviousInQueue() {
    playbackController.skipPrevious()
  }

  private data class LibraryControls(
    val filter: LibraryMediaFilter,
    val query: String,
    val sort: LibrarySortOption,
    val ascending: Boolean,
  )

  private data class LibraryCoreBundle(
    val mediaItems: List<MediaItemEntity>,
    val recentlyAdded: List<MediaItemEntity>,
    val folders: List<MediaFolderEntity>,
    val playlists: List<PlaylistSummary>,
    val favorites: List<FavoriteWithMedia>,
  )

  private data class HistoryBundle(
    val history: List<HistoryWithMedia>,
    val continueWatching: List<HistoryWithMedia>,
    val recentlyPlayed: List<HistoryWithMedia>,
  )

  private data class PlaybackBundle(
    val queue: List<QueueEntryWithMedia>,
    val playbackState: PlaybackStateEntity,
    val isPlaying: Boolean,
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
