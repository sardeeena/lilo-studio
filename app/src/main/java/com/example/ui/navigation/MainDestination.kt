package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

enum class MainDestination(
  val route: String,
  @param:StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  HOME(
    route = "home",
    labelRes = R.string.nav_home,
    selectedIcon = Icons.Filled.Home,
    unselectedIcon = Icons.Outlined.Home,
  ),
  LIBRARY(
    route = "library",
    labelRes = R.string.nav_library,
    selectedIcon = Icons.Filled.VideoLibrary,
    unselectedIcon = Icons.Outlined.VideoLibrary,
  ),
  DOWNLOADER(
    route = "downloader",
    labelRes = R.string.nav_downloader,
    selectedIcon = Icons.Filled.Download,
    unselectedIcon = Icons.Outlined.Download,
  ),
  PLAYLISTS(
    route = "playlists",
    labelRes = R.string.nav_playlists,
    selectedIcon = Icons.AutoMirrored.Filled.QueueMusic,
    unselectedIcon = Icons.AutoMirrored.Outlined.QueueMusic,
  ),
  HISTORY(
    route = "history",
    labelRes = R.string.nav_history,
    selectedIcon = Icons.Filled.History,
    unselectedIcon = Icons.Outlined.History,
  ),
  FAVORITES(
    route = "favorites",
    labelRes = R.string.nav_favorites,
    selectedIcon = Icons.Filled.Favorite,
    unselectedIcon = Icons.Outlined.FavoriteBorder,
  ),
  SETTINGS(
    route = "settings",
    labelRes = R.string.nav_settings,
    selectedIcon = Icons.Filled.Settings,
    unselectedIcon = Icons.Outlined.Settings,
  ),
}
