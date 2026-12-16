package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.db.FavoriteWithMedia
import com.example.data.local.db.HistoryWithMedia
import com.example.data.local.db.LibraryMediaFilter
import com.example.data.local.db.MediaItemEntity
import com.example.data.local.db.MediaType
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.QueueEntryWithMedia
import com.example.data.local.db.RepeatMode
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
  val libraryFilter: LibraryMediaFilter = LibraryMediaFilter.ALL,
  val recentlyAdded: List<MediaItemEntity> = emptyList(),
  val playlists: List<PlaylistSummary> = emptyList(),
  val favorites: List<FavoriteWithMedia> = emptyList(),
  val history: List<HistoryWithMedia> = emptyList(),
  val continueWatching: List<HistoryWithMedia> = emptyList(),
  val recentlyPlayed: List<HistoryWithMedia> = emptyList(),
  val queue: List<QueueEntryWithMedia> = emptyList(),
  val playbackState: PlaybackStateEntity = PlaybackStateEntity(),
  val isPlaying: Boolean = false,
) {
  val filteredMediaItems: List<MediaItemEntity>
    get() =
      when (libraryFilter) {
        LibraryMediaFilter.ALL -> mediaItems
        LibraryMediaFilter.AUDIO -> mediaItems.filter { it.mediaType == MediaType.AUDIO }
        LibraryMediaFilter.VIDEO -> mediaItems.filter { it.mediaType == MediaType.VIDEO }
      }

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

  private val libraryCoreFlow =
    combine(
      libraryRepository.allMedia,
      libraryRepository.recentlyAdded,
      playlistRepository.playlistSummaries,
      libraryRepository.favorites,
      libraryFilterState,
    ) { media, recent, playlists, favorites, filter ->
      LibraryCoreBundle(media, recent, playlists, favorites, filter)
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

  val uiState: StateFlow<MainUiState> =
    combine(
      preferencesRepository.userPreferences,
      libraryCoreFlow,
      historyBundleFlow,
      playbackBundleFlow,
    ) { prefs, lib, hist, playback ->
      MainUiState(
        preferences = prefs,
        mediaItems = lib.mediaItems,
        libraryFilter = lib.filter,
        recentlyAdded = lib.recentlyAdded,
        playlists = lib.playlists,
        favorites = lib.favorites,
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

  fun setLibraryFilter(filter: LibraryMediaFilter) {
    libraryFilterState.value = filter
  }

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

  private data class LibraryCoreBundle(
    val mediaItems: List<MediaItemEntity>,
    val recentlyAdded: List<MediaItemEntity>,
    val playlists: List<PlaylistSummary>,
    val favorites: List<FavoriteWithMedia>,
    val filter: LibraryMediaFilter,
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
