// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.eventplanning

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
import com.android.sample.ui.sharedComponents.UserAvatarTestTags
import java.util.concurrent.ConcurrentLinkedQueue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * UI tests for the participant pictures of a group session on the Event Details screen. Coil's
 * loader is replaced by a fake that never uses the network, records the requested URLs and fails
 * for [BROKEN_URL].
 */
@OptIn(DelicateCoilApi::class)
@Config(qualifiers = "w411dp-h891dp")
@RunWith(AndroidJUnit4::class)
class EventDetailsPicturesTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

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
                  check(data.toString() != BROKEN_URL) { "The picture cannot be loaded" }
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

  /**
   * A participant row shows the picture, and keeps the initial without one or when it fails. A
   * member whose profile failed to load shows the person icon and requests no image.
   */
  @Test
  fun participantRows_showThePictureTheInitialOrThePersonIcon() {
    val participants =
        listOf(
            participant("Ann", PICTURE_URL),
            participant("Ben", BROKEN_URL),
            participant("Cleo", null),
            EventMember(userId = "dana", username = null, isHost = false, isUnavailable = true),
        )
    composeTestRule.setContent {
      EventDetailsStateless(
          display =
              sampleDisplay(
                  tasks = emptyList(),
                  isGroupSession = true,
                  participants = participants,
              )
      )
    }

    // The picture replaces Ann's initial once it has loaded.
    composeTestRule.waitUntil {
      PICTURE_URL in requested && initial("A").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()

    initial("B").assertCountEquals(1)
    initial("C").assertCountEquals(1)
    // Dana's row says "Unavailable", and only that row's avatar is the person icon.
    composeTestRule
        .onNode(
            hasTestTag(EventDetailsScreenTestTags.participantRow(DANA_INDEX)),
            useUnmergedTree = true,
        )
        .assert(
            hasAnyDescendant(
                hasText(context.getString(R.string.group_session_participants_unavailable))
            )
        )
    composeTestRule
        .onNode(
            hasTestTag(EventDetailsScreenTestTags.PARTICIPANT_AVATAR) and
                hasAnyAncestor(hasTestTag(EventDetailsScreenTestTags.participantRow(DANA_INDEX))),
            useUnmergedTree = true,
        )
        .assert(hasAnyDescendant(hasTestTag(UserAvatarTestTags.PERSON_ICON)))
    composeTestRule
        .onAllNodesWithTag(UserAvatarTestTags.PERSON_ICON, useUnmergedTree = true)
        .assertCountEquals(1)
    // Only the two URLs were requested: none for Cleo or Dana.
    assertEquals(setOf(PICTURE_URL, BROKEN_URL), requested.toSet())
    val avatars = composeTestRule.onAllNodesWithTag(EventDetailsScreenTestTags.PARTICIPANT_AVATAR)
    avatars.assertCountEquals(participants.size)
    repeat(participants.size) {
      avatars[it].assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
    }
  }

  /** The initial [letter] shown inside a participant avatar. */
  private fun initial(letter: String) =
      composeTestRule.onAllNodes(
          hasText(letter) and
              hasAnyAncestor(hasTestTag(EventDetailsScreenTestTags.PARTICIPANT_AVATAR)),
          useUnmergedTree = true,
      )

  /** A member who is not the host, with the picture at [pictureUrl]. */
  private fun participant(name: String, pictureUrl: String?) =
      EventMember(userId = name, username = name, isHost = false, profilePictureUrl = pictureUrl)

  private companion object {
    const val PICTURE_URL = "https://example.com/picture.jpg"
    const val BROKEN_URL = "https://example.com/broken.jpg"
    /** Position of the member whose profile failed to load. */
    const val DANA_INDEX = 3
  }
}
