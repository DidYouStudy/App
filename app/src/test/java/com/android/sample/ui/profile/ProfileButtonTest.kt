// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.profile

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.ui.sharedComponents.FakeImageLoaderRule
import com.android.sample.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests for [ProfileButton], with a fake image loader that never uses the network. */
@RunWith(AndroidJUnit4::class)
class ProfileButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  @get:Rule
  val imageLoader =
      FakeImageLoaderRule(failingUrls = setOf(BROKEN_URL), pendingUrls = setOf(PENDING_URL))

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private val description = context.getString(R.string.profile_button_description)

  @Test
  fun isDisplayedAsClickableCircleOfDesignSize() {
    composeTestRule.setContent { ProfileButton(onClick = {}) }

    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON)
        .assertIsDisplayed()
        .assertHasClickAction()
        .assertWidthIsEqualTo(Dimens.profileButtonSize)
        .assertHeightIsEqualTo(Dimens.profileButtonSize)
  }

  @Test
  fun buttonHasProfileContentDescription() {
    composeTestRule.setContent { ProfileButton(onClick = {}) }

    composeTestRule
        .onNodeWithContentDescription(description)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(description)
  }

  @Test
  fun clickInvokesOnClickOnce() {
    var clicks = 0
    composeTestRule.setContent { ProfileButton(onClick = { clicks++ }) }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).performClick()

    assertEquals(1, clicks)
  }

  /** Without a picture: the person icon, and no image request. */
  @Test
  fun withoutPicture_showsThePersonIcon() {
    composeTestRule.setContent { ProfileButton(onClick = {}) }

    assertShowsPersonIcon()
    assertEquals(emptyList<String>(), imageLoader.requestedUrls.toList())
  }

  /** The person icon stands in, at its own size, while the picture loads. */
  @Test
  fun loadingPicture_showsThePersonIcon() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(PENDING_URL))
    }

    composeTestRule.waitUntil { PENDING_URL in imageLoader.requestedUrls }

    assertShowsPersonIcon()
  }

  /** The person icon stays, at its own size, when the picture cannot be loaded. */
  @Test
  fun failedPicture_showsThePersonIcon() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(BROKEN_URL))
    }

    composeTestRule.waitUntil { BROKEN_URL in imageLoader.requestedUrls }
    composeTestRule.waitForIdle()

    assertShowsPersonIcon()
  }

  /** The picture replaces the person icon once loaded, and the button keeps its description. */
  @Test
  fun loadedPicture_replacesThePersonIcon() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(PICTURE_URL))
    }

    composeTestRule.waitUntil {
      PICTURE_URL in imageLoader.requestedUrls && personIcons().fetchSemanticsNodes().isEmpty()
    }

    assertEquals(listOf(PICTURE_URL), imageLoader.requestedUrls.toList())
    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON)
        .assertContentDescriptionEquals(description)
        .assertWidthIsEqualTo(Dimens.profileButtonSize)
        .assertHeightIsEqualTo(Dimens.profileButtonSize)
  }

  /** The preview renders the profile button. */
  @Test
  fun previewShowsProfileButton() {
    composeTestRule.setContent { ProfileButtonPreview() }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).assertIsDisplayed()
  }

  /** The light and dark previews show the person icon. */
  @Test
  fun previewsShowThePersonIcon() {
    composeTestRule.setContent {
      ProfileButtonPreview()
      ProfileButtonDarkPreview()
    }

    personIcons().assertCountEquals(2)
  }

  /** The person icons inside profile buttons. */
  private fun personIcons() =
      composeTestRule.onAllNodesWithTag(ProfileButtonTestTags.PERSON_ICON, useUnmergedTree = true)

  /** Checks that the button shows the person icon at the icon's size, not stretched to its own. */
  private fun assertShowsPersonIcon() {
    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PERSON_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertWidthIsEqualTo(Dimens.profileButtonIconSize)
        .assertHeightIsEqualTo(Dimens.profileButtonIconSize)
  }

  private companion object {
    const val PICTURE_URL = "https://example.com/ann.jpg"
    const val BROKEN_URL = "https://example.com/broken.jpg"
    const val PENDING_URL = "https://example.com/pending.jpg"
  }
}
