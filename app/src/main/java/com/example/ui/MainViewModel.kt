package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.db.FavoriteWithVideo
import com.example.data.local.db.HistoryWithVideo
import com.example.data.local.db.PlaybackStateEntity
import com.example.data.local.db.PlaylistSummary
import com.example.data.local.db.QueueEntryWithVideo
import com.example.data.local.db.RepeatMode
import com.example.data.local.db.VideoEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LibraryRepository
import com.example.data.repository.PlaybackRepository
import com.example.data.repository.PlaylistRepository
import com.example.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
  val preferences: UserPreferences = UserPreferences(),
  val videos: List<VideoEntity> = emptyList(),
  val recentlyAdded: List<VideoEntity> = emptyList(),
  val playlists: List<PlaylistSummary> = emptyList(),
  val favorites: List<FavoriteWithVideo> = emptyList(),
  val history: List<HistoryWithVideo> = emptyList(),
  val continueWatching: List<HistoryWithVideo> = emptyList(),
  val recentlyPlayed: List<HistoryWithVideo> = emptyList(),
  val queue: List<QueueEntryWithVideo> = emptyList(),
  val playbackState: PlaybackStateEntity = PlaybackStateEntity(),
  val isPlaying: Boolean = false,
) {
  val currentQueueItem: QueueEntryWithVideo?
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
) : ViewModel() {

  private val isPlayingState = MutableStateFlow(false)

  private val libraryCoreFlow =
    combine(
      libraryRepository.allVideos,
      libraryRepository.recentlyAdded,
      playlistRepository.playlistSummaries,
      libraryRepository.favorites,
    ) { videos, recent, playlists, favorites ->
      LibraryCoreBundle(videos, recent, playlists, favorites)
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
      isPlayingState,
    ) { queue, playbackState, isPlaying ->
      PlaybackBundle(queue, playbackState, isPlaying)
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
        videos = lib.videos,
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
    if (uiState.value.currentQueueItem != null) {
      isPlayingState.value = !isPlayingState.value
    }
  }

  private data class LibraryCoreBundle(
    val videos: List<VideoEntity>,
    val recentlyAdded: List<VideoEntity>,
    val playlists: List<PlaylistSummary>,
    val favorites: List<FavoriteWithVideo>,
  )

  private data class HistoryBundle(
    val history: List<HistoryWithVideo>,
    val continueWatching: List<HistoryWithVideo>,
    val recentlyPlayed: List<HistoryWithVideo>,
  )

  private data class PlaybackBundle(
    val queue: List<QueueEntryWithVideo>,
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
        )
      }
    }
  }
}
