package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.local.db.MediaType
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.navigation.MainDestination
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.StudioMagenta

@OptIn(markerClass = [UnstableApi::class])
@Composable
private fun MiniVideoPlayerOverlay(
  uiState: MainUiState,
  viewModel: MainViewModel,
  onExpand: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var wide by remember { mutableStateOf(false) }
  var dragOffset by remember { mutableStateOf(IntOffset.Zero) }
  Surface(
    modifier = modifier
      .offset { dragOffset }
      .pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          dragOffset = dragOffset + dragAmount.round()
        }
      }
      .width(if (wide) 320.dp else 220.dp),
    shape = MaterialTheme.shapes.large,
    color = androidx.compose.ui.graphics.Color.Black,
    shadowElevation = 12.dp,
  ) {
    Box {
      AndroidView(
        factory = { context ->
          PlayerView(context).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            player = viewModel.mediaPlayer
          }
        },
        update = { it.player = viewModel.mediaPlayer },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
      )
      Row(
        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
      ) {
        IconButton(onClick = { wide = !wide }) {
          Icon(
            Icons.Filled.AspectRatio,
            contentDescription = if (wide) "Use compact mini-player size" else "Expand mini-player size",
            tint = androidx.compose.ui.graphics.Color.White,
          )
        }
        IconButton(onClick = onExpand) {
          Icon(Icons.Filled.OpenInFull, contentDescription = "Open full player", tint = androidx.compose.ui.graphics.Color.White)
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Hide mini player", tint = androidx.compose.ui.graphics.Color.White)
        }
      }
      Row(
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
          .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
      ) {
        IconButton(onClick = viewModel::skipPreviousInQueue) {
          Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous video", tint = Color.White)
        }
        IconButton(onClick = viewModel::togglePlayback) {
          Icon(if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (uiState.isPlaying) "Pause" else "Play", tint = Color.White)
        }
        IconButton(onClick = viewModel::skipNextInQueue) {
          Icon(Icons.Filled.SkipNext, contentDescription = "Next video", tint = Color.White)
        }
      }
    }
  }
}

const val ROUTE_PLAYLIST_DETAIL_ARG = "playlistId"
const val ROUTE_PLAYLIST_DETAIL = "playlist_detail/{$ROUTE_PLAYLIST_DETAIL_ARG}"
const val ROUTE_QUEUE = "queue"
const val ROUTE_PLAYER = "player"

fun playlistDetailRoute(playlistId: Long): String = "playlist_detail/$playlistId"

@OptIn(markerClass = [UnstableApi::class])
@Composable
fun LiloStudioRoot(
  uiState: MainUiState,
  viewModel: MainViewModel,
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
  onRequestNotificationPermission: () -> Unit = {},
) {
  var dismissedMiniVideoEntryId by remember { mutableStateOf<Long?>(null) }
  var showWelcome by remember { mutableStateOf(true) }
  LaunchedEffect(Unit) { delay(3_000); showWelcome = false }
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentNavDestination = backStackEntry?.destination
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissStatusMessage()
    }
  }

  val navigateTo: (MainDestination) -> Unit = { destination ->
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val openPlaylist: (Long) -> Unit = { playlistId ->
    navController.navigate(playlistDetailRoute(playlistId)) {
      launchSingleTop = true
    }
  }

  val openQueue: () -> Unit = {
    navController.navigate(ROUTE_QUEUE) {
      launchSingleTop = true
    }
  }

  val openPlayer: () -> Unit = {
    navController.navigate(ROUTE_PLAYER) {
      launchSingleTop = true
    }
  }

  // Open the full player for every selected track so audio users can reach lyrics and playback controls immediately.
  val playMediaNow: (Long) -> Unit = { mediaId ->
    viewModel.playMediaNow(mediaId)
    openPlayer()
  }

  val playPlaylistEntryNow: (Long, List<com.example.data.local.db.PlaylistEntryEntity>, Long) -> Unit =
    { playlistId, entries, selectedEntryId ->
      viewModel.playPlaylistEntryNow(playlistId, entries, selectedEntryId)
      openPlayer()
    }

  val currentQueueItem = uiState.currentQueueItem
  val showMiniVideo = currentQueueItem?.media?.mediaType == MediaType.VIDEO && currentQueueItem?.entry?.id != dismissedMiniVideoEntryId && currentNavDestination?.route != ROUTE_PLAYER
  val currentQueueIndex =
    if (currentQueueItem != null) {
      uiState.queue.indexOfFirst { it.entry.id == currentQueueItem.entry.id }.coerceAtLeast(0)
    } else {
      0
    }
  val totalDuration =
    uiState.playbackDurationMs.takeIf { it > 0L } ?: currentQueueItem?.media?.duration ?: 0L
  val progressFraction =
    if (currentQueueItem != null && totalDuration > 0L) {
      (uiState.playbackPositionMs.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    } else {
      0f
    }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    // Restore the supplied studio artwork as the app-wide backdrop. The MP3 player keeps its own dedicated background.
    Image(
      painter = painterResource(R.drawable.lilo_background),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize().blur(2.dp).testTag("app_background_image"),
    )
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
    val useNavigationRail = maxWidth >= 600.dp

    if (useNavigationRail && currentNavDestination?.route != ROUTE_PLAYER) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = Color.Black.copy(alpha = 0.34f),
            contentColor = MaterialTheme.colorScheme.onSurface,
          ) {
            Spacer(modifier = Modifier.height(12.dp))
            MainDestination.entries.forEach { destination ->
              val selected =
                currentNavDestination?.hierarchy?.any { it.route == destination.route } == true
              val label = stringResource(destination.labelRes)
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(destination) },
                modifier = Modifier.testTag("nav_tab_${destination.route}"),
                icon = {
                  Icon(
                    imageVector =
                      if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = {
                  Text(
                    text = label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = StudioMagenta,
                    selectedTextColor = StudioMagenta,
                    indicatorColor = StudioMagenta.copy(alpha = 0.18f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                     unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
          VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              LiloNavHost(
                navController = navController,
                uiState = uiState,
                viewModel = viewModel,
                onNavigate = navigateTo,
                onOpenPlaylist = openPlaylist,
                onOpenQueue = openQueue,
                playMediaNow = playMediaNow,
                resumeMedia = viewModel::resumeMedia,
                playPlaylistEntryNow = playPlaylistEntryNow,
                onRequestNotificationPermission = onRequestNotificationPermission,
              )
              if (showMiniVideo) {
                MiniVideoPlayerOverlay(
                  uiState = uiState,
                  viewModel = viewModel,
                  onExpand = openPlayer,
                  onDismiss = { dismissedMiniVideoEntryId = currentQueueItem?.entry?.id; viewModel.closeVideoPlayback() },
                  modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(16.dp),
                )
              }
            }
            if (currentQueueItem != null && currentQueueItem.media.mediaType != MediaType.VIDEO && currentNavDestination?.route != ROUTE_QUEUE) {
              MiniPlayerBar(
                currentItem = currentQueueItem,
                queueIndex = currentQueueIndex,
                queueSize = uiState.queue.size,
                progressFraction = progressFraction,
                onOpenQueue = openPlayer,
                onPrevious = viewModel::skipPreviousInQueue,
                onNext = viewModel::skipNextInQueue,
                isPlaying = uiState.isPlaying,
                onTogglePlayPause = viewModel::togglePlayback,
              )
            }
          }
        }
      }
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (currentNavDestination?.route != ROUTE_PLAYER) Column(modifier = Modifier.fillMaxWidth()) {
            if (currentQueueItem != null && currentQueueItem.media.mediaType != MediaType.VIDEO && currentNavDestination?.route != ROUTE_QUEUE) {
              MiniPlayerBar(
                currentItem = currentQueueItem,
                queueIndex = currentQueueIndex,
                queueSize = uiState.queue.size,
                progressFraction = progressFraction,
                onOpenQueue = openPlayer,
                onPrevious = viewModel::skipPreviousInQueue,
                onNext = viewModel::skipNextInQueue,
                isPlaying = uiState.isPlaying,
                onTogglePlayPause = viewModel::togglePlayback,
              )
            }
            NavigationBar(
              modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
              containerColor = Color.Black.copy(alpha = 0.58f),
              tonalElevation = 0.dp,
            ) {
              MainDestination.entries.forEach { destination ->
                val selected =
                  currentNavDestination?.hierarchy?.any { it.route == destination.route } == true
                val label = stringResource(destination.labelRes)
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTo(destination) },
                  modifier = Modifier.testTag("nav_tab_${destination.route}"),
                  icon = {
                    Icon(
                      imageVector =
                        if (selected) destination.selectedIcon else destination.unselectedIcon,
                      contentDescription = label,
                    )
                  },
                  label = {
                    Text(
                      text = label,
                      fontSize = 10.sp,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  alwaysShowLabel = true,
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = StudioMagenta,
                       selectedTextColor = StudioMagenta,
                       indicatorColor = StudioMagenta.copy(alpha = 0.18f),
                      unselectedIconColor = Color.White.copy(alpha = 0.78f),
                     unselectedTextColor = Color.White.copy(alpha = 0.78f),
                    ),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          LiloNavHost(
            navController = navController,
            uiState = uiState,
            viewModel = viewModel,
            onNavigate = navigateTo,
            onOpenPlaylist = openPlaylist,
            onOpenQueue = openQueue,
            playMediaNow = playMediaNow,
            resumeMedia = viewModel::resumeMedia,
            playPlaylistEntryNow = playPlaylistEntryNow,
            onRequestNotificationPermission = onRequestNotificationPermission,
          )
          if (showMiniVideo) {
            MiniVideoPlayerOverlay(
              uiState = uiState,
              viewModel = viewModel,
              onExpand = openPlayer,
              onDismiss = { dismissedMiniVideoEntryId = currentQueueItem?.entry?.id; viewModel.closeVideoPlayback() },
              modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(12.dp),
            )
          }
        }
      }
    }
    AnimatedVisibility(
      visible = showWelcome,
      enter = fadeIn(animationSpec = tween(450)) + scaleIn(initialScale = 0.82f, animationSpec = tween(450)),
      exit = fadeOut(animationSpec = tween(350)) + scaleOut(targetScale = 0.94f, animationSpec = tween(350)),
      modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
    ) {
      Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color(0xF0181820),
        shadowElevation = 28.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioMagenta.copy(alpha = 0.75f)),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 30.dp, vertical = 26.dp),
          horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
          verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
          Text("✦", color = StudioMagenta, style = MaterialTheme.typography.headlineLarge)
          Text("Reminder:", color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.titleMedium)
          Text("You are the superstar", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        }
      }
    }

  }
}

@OptIn(markerClass = [UnstableApi::class])
@Composable
private fun LiloNavHost(
  navController: NavHostController,
  uiState: MainUiState,
  viewModel: MainViewModel,
  onNavigate: (MainDestination) -> Unit,
  onOpenPlaylist: (Long) -> Unit,
  onOpenQueue: () -> Unit,
  playMediaNow: (Long) -> Unit,
  resumeMedia: (Long) -> Unit,
  playPlaylistEntryNow: (Long, List<com.example.data.local.db.PlaylistEntryEntity>, Long) -> Unit,
  onRequestNotificationPermission: () -> Unit,
) {
  NavHost(
    navController = navController,
    startDestination = MainDestination.HOME.route,
  ) {
    composable(MainDestination.HOME.route) {
      HomeScreen(
        uiState = uiState,
        onNavigate = onNavigate,
        onOpenPlaylist = onOpenPlaylist,
        onOpenQueue = onOpenQueue,
        onCreatePlaylist = viewModel::createPlaylist,
        onAppendMediaToPlaylist = viewModel::appendMediaToPlaylist,
        onAddToQueue = viewModel::appendMediaToQueue,
        onPlayMediaNow = playMediaNow,
        onResumeMedia = resumeMedia,
        onPlayNext = viewModel::playNextMedia,
        onAddPlaylistToQueue = viewModel::appendPlaylistToQueue,
        onLoadThumbnail = viewModel::loadThumbnail,
      )
    }
    composable(MainDestination.LIBRARY.route) {
      LibraryScreen(
        uiState = uiState,
        onFilterSelected = viewModel::setLibraryFilter,
        onFolderFilterSelected = viewModel::setLibraryFolderFilter,
        onSearchQueryChange = viewModel::setLibrarySearchQuery,
        onSortSelected = viewModel::setLibrarySort,
        onImportFolder = viewModel::importFolder,
        onImportDocuments = viewModel::importDocuments,
        onRescan = viewModel::rescanLibrary,
        onCancelScan = viewModel::cancelScan,
        onRemoveFolder = viewModel::removeFolderReference,
        onToggleFavorite = viewModel::toggleFavorite,
        onLoadThumbnail = viewModel::loadThumbnail,
        onAppendMediaToPlaylist = viewModel::appendMediaToPlaylist,
        onCreatePlaylistAndAdd = viewModel::createPlaylist,
        onAddToQueue = viewModel::appendMediaToQueue,
        onPlayMediaNow = playMediaNow,
        onReorderFolderMedia = viewModel::reorderFolderMedia,
        onPlayNext = viewModel::playNextMedia,
        onOpenQueue = onOpenQueue,
        onClearLibrary = viewModel::clearIndexedLibrary,
      )
    }
    composable(MainDestination.DOWNLOADER.route) {
      DownloaderScreen()
    }
    composable(MainDestination.PLAYLISTS.route) {
      PlaylistsScreen(
        playlists = uiState.playlists,
        thumbnailsByPlaylist = uiState.playlistThumbnails,
        queueCount = uiState.queue.size,
        onLoadThumbnail = viewModel::loadThumbnail,
        onOpenPlaylist = onOpenPlaylist,
        onOpenQueue = onOpenQueue,
        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
        onRenamePlaylist = viewModel::renamePlaylist,
        onDuplicatePlaylist = viewModel::duplicatePlaylist,
        onClearPlaylist = viewModel::clearPlaylist,
        onDeletePlaylist = viewModel::deletePlaylist,
        onAddPlaylistToQueue = viewModel::appendPlaylistToQueue,
        onPlayPlaylistNext = viewModel::playPlaylistNext,
      )
    }
    composable(
      route = ROUTE_PLAYLIST_DETAIL,
      arguments = listOf(navArgument(ROUTE_PLAYLIST_DETAIL_ARG) { type = NavType.LongType }),
    ) { entry ->
      val playlistId = entry.arguments?.getLong(ROUTE_PLAYLIST_DETAIL_ARG) ?: -1L
      val playlistFlow = remember(playlistId) { viewModel.observePlaylist(playlistId) }
      val entriesFlow = remember(playlistId) { viewModel.observePlaylistEntries(playlistId) }
      val playlist by playlistFlow.collectAsStateWithLifecycle(initialValue = null)
      val entries by entriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

      PlaylistDetailScreen(
        playlist = playlist,
        entries = entries,
        allPlaylists = uiState.playlists,
        thumbnailsByPlaylist = uiState.playlistThumbnails,
        allLibraryMedia = uiState.mediaItems,
        favoriteMediaIds = uiState.favoriteMediaIds,
        queueCount = uiState.queue.size,
        onBack = { navController.popBackStack() },
        onOpenQueue = onOpenQueue,
        onLoadThumbnail = viewModel::loadThumbnail,
        onRenamePlaylist = viewModel::renamePlaylist,
        onDuplicatePlaylist = viewModel::duplicatePlaylist,
        onClearPlaylist = viewModel::clearPlaylist,
        onDeletePlaylist = viewModel::deletePlaylist,
        onAppendMediaToPlaylist = viewModel::appendMediaToPlaylist,
        onImportDocumentsToPlaylist = viewModel::importDocumentsIntoPlaylist,
        onImportFolderToPlaylist = viewModel::importFolderIntoPlaylist,
        onCreatePlaylistAndAdd = viewModel::createPlaylist,
        onRemoveEntries = viewModel::removePlaylistEntries,
        onReorderEntries = viewModel::commitPlaylistOrder,
        onUpdatePlaylistPrefs = viewModel::updatePlaylistPlaybackPrefs,
        onReplaceQueueWithPlaylist = { id, list ->
          viewModel.replaceQueueWithPlaylist(id, list)
        },
        onAddEntriesToQueue = viewModel::appendPlaylistEntriesToQueue,
        onPlayEntriesNext = viewModel::playNextPlaylistEntries,
        onPlayPlaylistEntryNow = playPlaylistEntryNow,
      )
    }
    composable(ROUTE_PLAYER) {
      PlayerScreen(
        uiState = uiState,
        viewModel = viewModel,
        onBack = { navController.popBackStack() },
        onOpenQueue = onOpenQueue,
      )
    }
    composable(ROUTE_QUEUE) {
      QueueScreen(
        queue = uiState.queue,
        plannedQueue = uiState.plannedQueue,
        playbackState = uiState.playbackState,
        playlists = uiState.playlists,
        thumbnailsByPlaylist = uiState.playlistThumbnails,
        onBack = { navController.popBackStack() },
        onLoadThumbnail = viewModel::loadThumbnail,
        onSelectCurrentEntry = viewModel::selectCurrentQueueEntry,
        onToggleShuffle = viewModel::toggleQueueShuffle,
        onCycleRepeatMode = viewModel::cycleQueueRepeatMode,
        onReorderQueue = viewModel::commitQueueOrder,
        onDuplicateQueueEntries = viewModel::duplicateQueueEntries,
        onRemoveQueueEntries = viewModel::removeQueueEntries,
        onClearQueue = viewModel::clearQueue,
        onAppendMediaToPlaylist = viewModel::appendMediaToPlaylist,
        onCreatePlaylistAndAdd = viewModel::createPlaylist,
      )
    }
    composable(MainDestination.HISTORY.route) {
      HistoryScreen(history = uiState.history, onPlayMediaNow = resumeMedia)
    }
    composable(MainDestination.FAVORITES.route) {
      FavoritesScreen(
        favorites = uiState.favorites,
        playlists = uiState.playlists,
        thumbnailsByPlaylist = uiState.playlistThumbnails,
        onLoadThumbnail = viewModel::loadThumbnail,
        onToggleFavorite = viewModel::toggleFavorite,
        onAppendMediaToPlaylist = viewModel::appendMediaToPlaylist,
        onCreatePlaylistAndAdd = viewModel::createPlaylist,
        onAddToQueue = viewModel::appendMediaToQueue,
        onPlayMediaNow = playMediaNow,
        onPlayNext = viewModel::playNextMedia,
      )
    }
    composable(MainDestination.SETTINGS.route) {
      SettingsScreen(
        preferences = uiState.preferences,
        onThemeChange = viewModel::setThemeMode,
        onSpeedChange = viewModel::setDefaultPlaybackSpeed,
        onResumeChange = viewModel::setResumePlayback,
        onAutoPlayNextChange = viewModel::setAutoPlayNext,
        onRepeatChange = viewModel::setRepeatPreference,
        onShuffleChange = viewModel::setShufflePreference,
        onSubtitlesChange = viewModel::setSubtitlesEnabled,
        onSubtitleSizeChange = viewModel::setSubtitleFontSizeSp,
        onBackgroundAudioChange = viewModel::setBackgroundAudioEnabled,
        onRememberBrightnessChange = viewModel::setRememberBrightness,
        onComplimentNotificationsChange = { enabled ->
          viewModel.setComplimentNotificationsEnabled(enabled)
          if (enabled) onRequestNotificationPermission()
        },
        audioTracks = uiState.mediaItems.filter { it.mediaType == MediaType.AUDIO },
        onOpenSongLibrary = { onNavigate(MainDestination.LIBRARY) },
      )
    }
  }
}
