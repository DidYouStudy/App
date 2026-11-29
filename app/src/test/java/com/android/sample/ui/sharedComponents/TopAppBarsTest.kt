// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sharedComponents

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.ui.navigation.NavigationActions
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.navigation.Screen
import com.android.sample.ui.profile.LocalProfileButtonState
import com.android.sample.ui.profile.ProfileButtonTestTags
import com.android.sample.ui.profile.ProfileButtonUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

/** Unit tests for [MainTopAppBar] and [SecondaryMediumTopAppBar]. */
@RunWith(AndroidJUnit4::class)
class TopAppBarsTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun mainTopAppBarDisplaysTitleAndProfileButton() {
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Test Title",
      )
    }

    composeTestRule
        .onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Test Title")
    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun mainTopAppBarProfileButtonClickInvokesCallback() {
    var profileClicked = false
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Dashboard",
          onProfileClick = { profileClicked = true },
      )
    }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).performClick()
    assertEquals(true, profileClicked)
  }

  @Test
  fun mainTopAppBarWithNavigationActionsNavigatesToSettings() {
    val navigationActions = mock<NavigationActions>()
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Group Sessions",
          onProfileClick = { navigationActions.navigateTo(Screen.Settings) },
      )
    }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).performClick()
    verify(navigationActions).navigateTo(Screen.Settings)
  }

  @Test
  fun mainTopAppBarRendersExtraActionsBeforeProfileButton() {
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Calendar",
          actions = { Text("Today", modifier = Modifier.testTag("customAction")) },
      )
    }

    composeTestRule.onNodeWithTag("customAction").assertIsDisplayed().assertTextEquals("Today")
    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).assertIsDisplayed()
  }

  /** The profile button shows the user the app provides, without each screen passing it. */
  @Test
  fun mainTopAppBarProfileButtonShowsTheProvidedUser() {
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalProfileButtonState provides ProfileButtonUiState(userId = "ann", username = "Ann")
      ) {
        MainTopAppBar(title = "Dashboard")
      }
    }

    profileButtonInitial("A").assertIsDisplayed()
  }

  /** A state passed to the bar is shown instead of the provided one. */
  @Test
  fun mainTopAppBarProfileStateParameterOverridesTheProvidedUser() {
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalProfileButtonState provides ProfileButtonUiState(userId = "ann", username = "Ann")
      ) {
        MainTopAppBar(
            title = "Dashboard",
            profileState = ProfileButtonUiState(userId = "ben", username = "Ben"),
        )
      }
    }

    profileButtonInitial("B").assertIsDisplayed()
    profileButtonInitial("A").assertDoesNotExist()
  }

  @Test
  fun secondaryMediumTopAppBarDisplaysTitleAndBackButton() {
    var backClicked = false
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Settings",
          onBackClick = { backClicked = true },
      )
    }

    composeTestRule
        .onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Settings")
    composeTestRule
        .onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(true, backClicked)
  }

  @Test
  fun secondaryMediumTopAppBarHidesBackButtonWhenOnBackClickIsNull() {
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Preferences",
          onBackClick = null,
      )
    }

    composeTestRule.onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON).assertDoesNotExist()
  }

  @Test
  fun secondaryMediumTopAppBarDisablesBackButtonWhenConfigured() {
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Edit Event",
          onBackClick = {},
          backButtonEnabled = false,
      )
    }

    composeTestRule.onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun secondaryMediumTopAppBarUsesCustomTagsAndDescriptionAndActions() {
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Custom Tagged Title",
          onBackClick = {},
          backButtonDescription = "Navigate up",
          backButtonTestTag = "customBackTag",
          titleTestTag = "customTitleTag",
          actions = { Text("Save", modifier = Modifier.testTag("actionSave")) },
      )
    }

    composeTestRule
        .onNodeWithTag("customTitleTag")
        .assertIsDisplayed()
        .assertTextEquals("Custom Tagged Title")
    composeTestRule
        .onNodeWithTag("customBackTag")
        .assertIsDisplayed()
        .assertContentDescriptionEquals("Navigate up")
    composeTestRule.onNodeWithTag("actionSave").assertIsDisplayed().assertTextEquals("Save")
  }

  @Test
  fun mainTopAppBarHidesOfflineBannerByDefault() {
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Test Title",
          isOffline = false,
      )
    }

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertDoesNotExist()
  }

  @Test
  fun mainTopAppBarShowsOfflineBannerWhenOffline() {
    composeTestRule.setContent {
      MainTopAppBar(
          title = "Test Title",
          isOffline = true,
      )
    }

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertIsDisplayed()
  }

  @Test
  fun secondaryMediumTopAppBarHidesOfflineBannerByDefault() {
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Settings",
          isOffline = false,
      )
    }

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertDoesNotExist()
  }

  @Test
  fun secondaryMediumTopAppBarShowsOfflineBannerWhenOffline() {
    composeTestRule.setContent {
      SecondaryMediumTopAppBar(
          title = "Settings",
          isOffline = true,
      )
    }

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertIsDisplayed()
  }

  /** The initial [letter] inside the profile button. */
  private fun profileButtonInitial(letter: String) =
      composeTestRule.onNode(
          hasText(letter) and hasAnyAncestor(hasTestTag(ProfileButtonTestTags.PROFILE_BUTTON)),
          useUnmergedTree = true,
      )
}
