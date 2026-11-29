// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.profile

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import com.android.sample.R
import com.android.sample.ui.theme.Dimens
import java.util.concurrent.ConcurrentLinkedQueue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for [ProfileButton]. Coil's loader is replaced by a fake that never uses the network and
 * records the requested URLs.
 */
@OptIn(DelicateCoilApi::class)
@RunWith(AndroidJUnit4::class)
class ProfileButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private val description = context.getString(R.string.profile_button_description)

  private val requested = ConcurrentLinkedQueue<String>()

  /** Replaces Coil's shared loader with the fake one. */
  @Before
  fun setUp() {
    val fakeSource =
        object : Fetcher.Factory<Uri> {
          override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher =
              object : Fetcher {
                override suspend fun fetch(): FetchResult {
                  requested += data.toString()
                  return ImageFetchResult(
                      image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImage(),
                      isSampled = false,
                      dataSource = DataSource.MEMORY,
                  )
                }
              }
        }
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(context).components { add(fakeSource) }.build()
    )
  }

  /** Puts Coil's shared loader back to its default for the other tests. */
  @After
  fun tearDown() {
    SingletonImageLoader.reset()
  }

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
  fun iconHasProfileContentDescription() {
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

  /** Nobody signed in: the person icon, without an initial. */
  @Test
  fun signedOut_showsThePersonIcon() {
    composeTestRule.setContent { ProfileButton(onClick = {}) }

    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON, useUnmergedTree = true)
        .assert(hasAnyDescendant(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).not())
  }

  /** A user without a picture: their initial, and the button keeps its size and description. */
  @Test
  fun signedInWithoutPicture_showsTheInitial() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(USER_ID, "Ann", null))
    }

    initial("A").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON)
        .assertContentDescriptionEquals(description)
        .assertWidthIsEqualTo(Dimens.profileButtonSize)
        .assertHeightIsEqualTo(Dimens.profileButtonSize)
    assertEquals(emptyList<String>(), requested.toList())
  }

  /** A user with a picture: the picture replaces the initial once loaded. */
  @Test
  fun signedInWithPicture_showsThePicture() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(USER_ID, "Ann", PICTURE_URL))
    }

    composeTestRule.waitUntil {
      PICTURE_URL in requested && initialNodes("A").fetchSemanticsNodes().isEmpty()
    }
    assertEquals(listOf(PICTURE_URL), requested.toList())
    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON)
        .assertContentDescriptionEquals(description)
  }

  /** A signed-in user whose profile has no username yet: the person icon. */
  @Test
  fun signedInWithoutUsername_showsThePersonIcon() {
    composeTestRule.setContent {
      ProfileButton(onClick = {}, state = ProfileButtonUiState(userId = USER_ID))
    }

    composeTestRule
        .onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON, useUnmergedTree = true)
        .assert(hasAnyDescendant(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).not())
  }

  /** The preview renders the profile button. */
  @Test
  fun previewShowsProfileButton() {
    composeTestRule.setContent { ProfileButtonPreview() }

    composeTestRule.onNodeWithTag(ProfileButtonTestTags.PROFILE_BUTTON).assertIsDisplayed()
  }

  /** The light and dark previews show the initial. */
  @Test
  fun initialPreviewsShowTheInitial() {
    composeTestRule.setContent {
      ProfileButtonInitialPreview()
      ProfileButtonInitialDarkPreview()
    }

    initialNodes("A").fetchSemanticsNodes().let { assertEquals(2, it.size) }
  }

  /** The initial [letter] inside the profile button. */
  private fun initialNodes(letter: String) =
      composeTestRule.onAllNodes(
          hasText(letter) and hasAnyAncestor(hasTestTag(ProfileButtonTestTags.PROFILE_BUTTON)),
          useUnmergedTree = true,
      )

  /** The single initial [letter] inside the profile button. */
  private fun initial(letter: String) =
      composeTestRule.onNode(
          hasText(letter) and hasAnyAncestor(hasTestTag(ProfileButtonTestTags.PROFILE_BUTTON)),
          useUnmergedTree = true,
      )

  private companion object {
    const val USER_ID = "ann"
    const val PICTURE_URL = "https://example.com/ann.jpg"
  }
}
