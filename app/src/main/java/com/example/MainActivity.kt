package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.ui.MainViewModel
import com.example.ui.components.LiloStudioRoot
import com.example.ui.theme.LiloStudioTheme

@OptIn(markerClass = [UnstableApi::class])
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as LiloApplication).container
    setContent {
      val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.factory(container))
      val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()

      LiloStudioTheme(themeMode = uiState.preferences.themeMode) {
        LiloStudioRoot(
          uiState = uiState,
          viewModel = mainViewModel,
        )
      }
    }
  }
}
