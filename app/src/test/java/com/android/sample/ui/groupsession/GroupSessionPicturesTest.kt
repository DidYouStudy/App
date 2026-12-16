// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.groupsession

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import com.android.sample.model.profile.UsernamePolicy
import com.android.sample.ui.sharedComponents.FakeImageLoaderRule
import com.android.sample.ui.sharedComponents.UserAvatarTestTags
import com.android.sample.ui.theme.Dimens
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * UI tests for the profile pictures of group sessions. Coil's loader is replaced by a fake that
 * never uses the network, records the requested URLs and fails for [BROKEN_URL].
 */
@RunWith(AndroidJUnit4::class)
class GroupSessionPicturesTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Replaces Coil's shared loader with the fake one for each test. */
  @get:Rule val imageLoader = FakeImageLoaderRule(failingUrls = setOf(BROKEN_URL))

  private val context = ApplicationProvider.getApplicationContext<Context>()

  /** A roster row shows the picture, and keeps the initial when it has none or it fails to load. */
  @Test
  fun participantRows_showThePictureOrTheInitial() {
    val rows =
        listOf(
            participant("Ann", PICTURE_URL),
            participant("Ben", BROKEN_URL),
            participant("Cleo", null),
        )
    composeTestRule.setContent {
      GroupSessionParticipantsSheet(
          state =
              GroupSessionParticipantsSheetState(
                  sessionSubject = "Physics",
                  participantCount = rows.size,
                  rows = rows,
              ),
          onDismiss = {},
      )
    }

    waitForPicture("A", GroupSessionParticipantsTestTags.AVATAR)

    initial("B", GroupSessionParticipantsTestTags.AVATAR).assertCountEquals(1)
    initial("C", GroupSessionParticipantsTestTags.AVATAR).assertCountEquals(1)
    assertEquals(setOf(PICTURE_URL, BROKEN_URL), imageLoader.requestedUrls.toSet())
    val avatars = composeTestRule.onAllNodesWithTag(GroupSessionParticipantsTestTags.AVATAR)
    avatars.assertCountEquals(3)
    repeat(3) {
      avatars[it].assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
    }
  }

  /** The caller's modifier reaches the participants sheet. */
  @Test
  fun participantsSheet_appliesTheCallerModifier() {
    composeTestRule.setContent {
      GroupSessionParticipantsSheet(
          state =
              GroupSessionParticipantsSheetState(
                  sessionSubject = "Physics",
                  participantCount = 0,
                  rows = emptyList(),
              ),
          onDismiss = {},
          modifier = Modifier.testTag(CALLER_TAG),
      )
    }

    composeTestRule.onNodeWithTag(CALLER_TAG).assertExists()
  }

  /**
   * Every session card (other host or own) shows the host's picture in the large leading slot, else
   * their initial, also when it fails to load, instead of the subject initial.
   */
  @Test
  fun hostAvatar_showsThePictureOrTheInitialForOtherAndOwnSessions() {
    showCards(
        card("1", hostName = "Dana", pictureUrl = PICTURE_URL),
        card("2", hostName = "Eve", pictureUrl = BROKEN_URL),
        card("3", hostName = "Finn", pictureUrl = null),
        card("4", hostName = "Gabe", pictureUrl = OWN_PICTURE_URL, isCreator = true),
        card("5", hostName = "Hana", pictureUrl = null, isCreator = true),
    )

    waitForPicture("D", GroupSessionScreenTestTags.HOST_AVATAR, PICTURE_URL)
    waitForPicture("G", GroupSessionScreenTestTags.HOST_AVATAR, OWN_PICTURE_URL)

    initial("E", GroupSessionScreenTestTags.HOST_AVATAR).assertCountEquals(1)
    initial("F", GroupSessionScreenTestTags.HOST_AVATAR).assertCountEquals(1)
    initial("H", GroupSessionScreenTestTags.HOST_AVATAR).assertCountEquals(1)
    val subjectInitial = CARD_SUBJECT.take(1).uppercase()
    composeTestRule
        .onAllNodes(
            hasText(subjectInitial) and
                !hasAnyAncestor(hasTestTag(GroupSessionScreenTestTags.HOST_AVATAR)),
            useUnmergedTree = true,
        )
        .assertCountEquals(0)
    assertEquals(
        setOf(PICTURE_URL, OWN_PICTURE_URL, BROKEN_URL),
        imageLoader.requestedUrls.toSet(),
    )
    val avatars = composeTestRule.onAllNodesWithTag(GroupSessionScreenTestTags.HOST_AVATAR)
    avatars.assertCountEquals(5)
    repeat(5) {
      avatars[it]
          .assertWidthIsEqualTo(Dimens.avatarSizeLarge)
          .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
    }
    composeTestRule
        .onNodeWithText(context.getString(R.string.group_session_hosted_by, "Dana"))
        .assertExists()
    composeTestRule
        .onAllNodes(hasText(context.getString(R.string.group_session_host_self)))
        .assertCountEquals(2)
  }

  /** Both unknown-host cards and own-session cards without a username show the person icon. */
  @Test
  fun hostAvatar_showsPersonIconWhenHostNameIsMissingForOtherAndOwnSessions() {
    showCards(
        card("1", hostName = null, pictureUrl = null),
        card("2", hostName = null, pictureUrl = null, isCreator = true),
    )

    val avatars = composeTestRule.onAllNodesWithTag(GroupSessionScreenTestTags.HOST_AVATAR)
    avatars.assertCountEquals(2)
    repeat(2) { avatars[it].assertWidthIsEqualTo(Dimens.avatarSizeLarge) }
    composeTestRule
        .onAllNodes(
            hasAnyAncestor(hasTestTag(GroupSessionScreenTestTags.HOST_AVATAR)) and
                hasTestTag(UserAvatarTestTags.PERSON_ICON),
            useUnmergedTree = true,
        )
        .assertCountEquals(2)
    composeTestRule
        .onAllNodes(
            hasAnyAncestor(hasTestTag(GroupSessionScreenTestTags.HOST_AVATAR)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true,
        )
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithText(context.getString(R.string.group_session_host_unknown))
        .assertExists()
    composeTestRule
        .onNodeWithText(context.getString(R.string.group_session_host_self))
        .assertExists()
    assertEquals(emptyList<String>(), imageLoader.requestedUrls.toList())
  }

  /**
   * The leading host avatar sits to the left of both the session title and the host line, and the
   * longest host name stays on one line cut off with an ellipsis.
   */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures text as a device does.
  fun hostAvatar_sitsLeftOfTitleAndHostLineAndTruncatesLongName() {
    val name = "W".repeat(UsernamePolicy.MAX_LENGTH)
    composeTestRule.setContent {
      GroupSessionCard(
          item = card("1", hostName = name, pictureUrl = null),
          now = NOW,
          onJoin = {},
          onLeave = {},
          onEdit = {},
          modifier = Modifier.width(NARROW_CARD_WIDTH),
      )
    }
    val title = composeTestRule.onNodeWithText(CARD_SUBJECT)
    val hostLine =
        composeTestRule.onNodeWithText(context.getString(R.string.group_session_hosted_by, name))

    val layouts = mutableListOf<TextLayoutResult>()
    hostLine.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    assertEquals(1, layouts.single().lineCount)
    assertTrue(layouts.single().isLineEllipsized(0))

    val avatar = composeTestRule.onNodeWithTag(GroupSessionScreenTestTags.HOST_AVATAR)
    avatar.assertWidthIsEqualTo(Dimens.avatarSizeLarge)
    val avatarBounds = avatar.getUnclippedBoundsInRoot()
    val titleBounds = title.getUnclippedBoundsInRoot()
    val textBounds = hostLine.getUnclippedBoundsInRoot()
    assertTrue(avatarBounds.right <= titleBounds.left)
    assertTrue(avatarBounds.right <= textBounds.left)
    assertTrue(textBounds.right <= NARROW_CARD_WIDTH)
  }

  /** Shows [items] as session cards, all composed so that off-screen ones can be asserted. */
  private fun showCards(vararg items: GroupSessionItem) {
    composeTestRule.setContent {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        items.forEach {
          GroupSessionCard(item = it, now = NOW, onJoin = {}, onLeave = {}, onEdit = {})
        }
      }
    }
  }

  /** A card of a session you have not joined, or of your own session when [isCreator]. */
  private fun card(
      id: String,
      hostName: String?,
      pictureUrl: String?,
      isCreator: Boolean = false,
  ) =
      GroupSessionItem(
          session =
              GroupSession(
                  id = id,
                  createdBy = "host-$id",
                  memberIds = listOf("host-$id"),
                  details =
                      EventDetails(
                          type = EventType.STUDY_SESSION,
                          subject = CARD_SUBJECT,
                          startsAt = NOW.plusSeconds(3600),
                          endsAt = NOW.plusSeconds(7200),
                      ),
                  createdAt = NOW,
              ),
          isMember = isCreator,
          isCreator = isCreator,
          hostName = hostName,
          hostPictureUrl = pictureUrl,
      )

  /** The initial [letter] shown inside an avatar tagged [avatarTag]. */
  private fun initial(letter: String, avatarTag: String) =
      composeTestRule.onAllNodes(
          hasText(letter) and hasAnyAncestor(hasTestTag(avatarTag)),
          useUnmergedTree = true,
      )

  /** Waits until the working picture [url] was requested and has replaced the initial [letter]. */
  private fun waitForPicture(letter: String, avatarTag: String, url: String = PICTURE_URL) {
    composeTestRule.waitUntil {
      url in imageLoader.requestedUrls && initial(letter, avatarTag).fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()
  }

  /** A roster member who is not the host. */
  private fun participant(name: String, pictureUrl: String?) =
      GroupSessionParticipant(
          userId = name,
          username = name,
          isHost = false,
          isCurrentUser = false,
          profilePictureUrl = pictureUrl,
      )

  private companion object {
    val NOW: Instant = Instant.parse("2026-01-05T12:00:00Z")
    const val CARD_SUBJECT = "Physics"
    const val PICTURE_URL = "https://example.com/picture.jpg"
    const val OWN_PICTURE_URL = "https://example.com/own-picture.jpg"
    const val BROKEN_URL = "https://example.com/broken.jpg"
    const val CALLER_TAG = "callerTag"
    /** The width of a card on a 320 dp phone, inside the list's padding. */
    val NARROW_CARD_WIDTH = 288.dp
  }
}
