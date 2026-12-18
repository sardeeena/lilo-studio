package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainNavigationUiTest {

  @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `navigates across all seven main destinations, exercises library controls, and updates settings`() {
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
    composeRule.onNodeWithTag("app_background_image").assertIsDisplayed()
    composeRule.onNodeWithTag("app_logo").assertIsDisplayed()
    composeRule.onNodeWithText("Lilo Studio").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_tab_library").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_library").assertIsDisplayed()
    composeRule.onNodeWithTag("library_add_folder_btn").assertIsDisplayed().assertIsEnabled()
    composeRule.onNodeWithText("Browse Folder").assertIsDisplayed()
    composeRule.onNodeWithText("Browse Files").assertIsDisplayed()
    composeRule.onNodeWithTag("library_clear_index_btn").assertDoesNotExist()

    composeRule.onNodeWithTag("library_filter_audio").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("No Audio Files Indexed Yet").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("library_filter_video").performClick()
    composeRule.waitForIdle()
    composeRule.waitUntil(timeoutMillis = 5_000) {
      composeRule.onAllNodesWithText("No Video Files Indexed Yet").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText("No Video Files Indexed Yet").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("library_filter_all").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("No Local Media Indexed Yet").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("library_sort_name").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_search_input").performScrollTo().performTextInput("concert")
    composeRule.waitForIdle()
    composeRule.onNodeWithText("No Matching Media Found").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("library_search_clear_btn").performScrollTo().performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("nav_tab_downloader").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_downloader").assertIsDisplayed()
    composeRule.onNodeWithTag("downloader_url_input").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_tab_playlists").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_playlists").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_tab_history").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_history").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_tab_favorites").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_favorites").assertIsDisplayed()

    composeRule.onNodeWithTag("nav_tab_settings").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()

    composeRule.onNodeWithTag("settings_theme_light").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_speed_1.5x").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("nav_tab_home").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
  }
}
