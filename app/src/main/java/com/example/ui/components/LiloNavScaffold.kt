package com.example.ui.components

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.navigation.MainDestination
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen

@Composable
fun LiloStudioRoot(
  uiState: MainUiState,
  viewModel: MainViewModel,
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentNavDestination = backStackEntry?.destination

  val navigateTo: (MainDestination) -> Unit = { destination ->
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val currentQueueItem = uiState.currentQueueItem
  val currentQueueIndex =
    if (currentQueueItem != null) {
      uiState.queue.indexOfFirst { it.entry.id == currentQueueItem.entry.id }.coerceAtLeast(0)
    } else {
      0
    }
  val progressFraction =
    if (currentQueueItem != null && currentQueueItem.media.duration > 0L) {
      uiState.playbackState.currentPosition.toFloat() / currentQueueItem.media.duration.toFloat()
    } else {
      0f
    }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    if (useNavigationRail) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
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
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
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
              )
            }
            if (currentQueueItem != null) {
              MiniPlayerBar(
                currentItem = currentQueueItem,
                queueIndex = currentQueueIndex,
                queueSize = uiState.queue.size,
                isPlaying = uiState.isPlaying,
                progressFraction = progressFraction,
                onTogglePlayPause = viewModel::toggleMiniPlayerPlayPause,
                onPrevious = viewModel::skipPreviousInQueue,
                onNext = viewModel::skipNextInQueue,
              )
            }
          }
        }
      }
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (currentQueueItem != null) {
              MiniPlayerBar(
                currentItem = currentQueueItem,
                queueIndex = currentQueueIndex,
                queueSize = uiState.queue.size,
                isPlaying = uiState.isPlaying,
                progressFraction = progressFraction,
                onTogglePlayPause = viewModel::toggleMiniPlayerPlayPause,
                onPrevious = viewModel::skipPreviousInQueue,
                onNext = viewModel::skipNextInQueue,
              )
            }
            NavigationBar(
              modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 4.dp,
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
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.primary,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
          )
        }
      }
    }
  }
}

@Composable
private fun LiloNavHost(
  navController: NavHostController,
  uiState: MainUiState,
  viewModel: MainViewModel,
  onNavigate: (MainDestination) -> Unit,
) {
  NavHost(
    navController = navController,
    startDestination = MainDestination.HOME.route,
  ) {
    composable(MainDestination.HOME.route) {
      HomeScreen(
        uiState = uiState,
        onNavigate = onNavigate,
        onLoadThumbnail = viewModel::loadThumbnail,
      )
    }
    composable(MainDestination.LIBRARY.route) {
      LibraryScreen(
        uiState = uiState,
        onFilterSelected = viewModel::setLibraryFilter,
        onSearchQueryChange = viewModel::setLibrarySearchQuery,
        onSortSelected = viewModel::setLibrarySort,
        onImportFolder = viewModel::importFolder,
        onImportDocuments = viewModel::importDocuments,
        onRescan = viewModel::rescanLibrary,
        onCancelScan = viewModel::cancelScan,
        onRemoveFolder = viewModel::removeFolderReference,
        onToggleFavorite = viewModel::toggleFavorite,
        onLoadThumbnail = viewModel::loadThumbnail,
      )
    }
    composable(MainDestination.PLAYLISTS.route) {
      PlaylistsScreen(playlists = uiState.playlists)
    }
    composable(MainDestination.HISTORY.route) {
      HistoryScreen(history = uiState.history)
    }
    composable(MainDestination.FAVORITES.route) {
      FavoritesScreen(favorites = uiState.favorites)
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
      )
    }
  }
}
