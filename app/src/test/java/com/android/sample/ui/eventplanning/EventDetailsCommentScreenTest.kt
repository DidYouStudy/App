// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.eventplanning

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config

/** UI tests for the "Your comment" section of Event Details (plan rows B10–B13). */
@OptIn(ExperimentalCoroutinesApi::class)
@Config(qualifiers = "w411dp-h891dp")
@RunWith(AndroidJUnit4::class)
class EventDetailsCommentScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun string(id: Int) = context.getString(id)

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun assertMissing(tag: String) = node(tag).assertDoesNotExist()

  private fun setStateless(comment: EventCommentState, onEditComment: () -> Unit = {}) {
    composeTestRule.setContent {
      EventDetailsStateless(
          display = sampleDisplay(),
          comment = comment,
          onEditComment = onEditComment,
      )
    }
  }

  // B10
  @Test
  fun savedComment_showsTextAndEditButton() {
    setStateless(EventCommentState.Shown("Good"))

    node(EventDetailsScreenTestTags.COMMENT_LABEL)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_label))
    node(EventDetailsScreenTestTags.COMMENT_TEXT).performScrollTo().assertTextEquals("Good")
    node(EventDetailsScreenTestTags.COMMENT_BUTTON)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_edit))
    assertMissing(EventDetailsScreenTestTags.COMMENT_EMPTY)
  }

  // B11
  @Test
  fun noComment_showsEmptyTextAndAddButton() {
    setStateless(EventCommentState.Shown(null))

    node(EventDetailsScreenTestTags.COMMENT_EMPTY)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_empty))
    node(EventDetailsScreenTestTags.COMMENT_BUTTON)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_add))
    assertMissing(EventDetailsScreenTestTags.COMMENT_TEXT)
  }

  // B12
  @Test
  fun hidden_showsNoSection() {
    setStateless(EventCommentState.Hidden)

    node(EventDetailsScreenTestTags.TASKS_LABEL).assertIsDisplayed()
    assertMissing(EventDetailsScreenTestTags.COMMENT_LABEL)
    assertMissing(EventDetailsScreenTestTags.COMMENT_BUTTON)
  }

  // B12
  @Test
  fun loadFailed_showsTheErrorWithoutButton() {
    setStateless(EventCommentState.LoadFailed)

    node(EventDetailsScreenTestTags.COMMENT_LABEL).performScrollTo().assertIsDisplayed()
    node(EventDetailsScreenTestTags.COMMENT_LOAD_ERROR)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_error))
    assertMissing(EventDetailsScreenTestTags.COMMENT_BUTTON)
  }

  // B26 (cold read): the button is disabled while the screen is busy
  @Test
  fun busy_disablesTheCommentButton() {
    composeTestRule.setContent {
      EventDetailsStateless(
          display = sampleDisplay(),
          isBusy = true,
          comment = EventCommentState.Shown("Good"),
      )
    }

    node(EventDetailsScreenTestTags.COMMENT_BUTTON).performScrollTo().assertIsNotEnabled()
  }

  // B13 (stateless)
  @Test
  fun commentButton_callsOnEditCommentOnce() {
    var calls = 0
    setStateless(EventCommentState.Shown("Good")) { calls++ }

    node(EventDetailsScreenTestTags.COMMENT_BUTTON).performScrollTo().performClick()

    assertEquals(1, calls)
  }

  // B13 (stateful): the screen passes the displayed event's ID
  @Test
  fun stateful_pastEvent_commentButtonOpensTheCommentForThatEvent() {
    val event = samplePersonalEvent()
    val authRepository: AuthRepository = mock()
    whenever(authRepository.currentUser)
        .thenReturn(MutableStateFlow<UserAccount?>(UserAccount(SAMPLE_OWNER_ID, null, null, null)))
    val eventsRepository: EventsRepository = mock()
    runBlocking {
      whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
          .thenReturn(Result.success(event))
    }
    val viewModel =
        EventDetailsViewModel(
            authRepository,
            eventsRepository,
            InMemoryGroupSessionsRepository(),
            FakeProfileRepository(),
            InMemoryStudyLogRepository(),
            Clock.fixed(SAMPLE_END.plusSeconds(60), ZoneId.of("Europe/Berlin")),
        )
    val opened = mutableListOf<String>()
    composeTestRule.setContent {
      EventDetailsScreen(
          eventId = SAMPLE_EVENT_ID,
          onEditComment = { opened += it },
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()

    node(EventDetailsScreenTestTags.COMMENT_BUTTON).performScrollTo().performClick()

    assertEquals(listOf(SAMPLE_EVENT_ID), opened)
  }

  // Light and dark previews of the past event with a comment render the section.
  @Test
  fun commentPreview_rendersTheSection() {
    composeTestRule.setContent { EventDetailsWithCommentPreview() }

    node(EventDetailsScreenTestTags.COMMENT_TEXT).performScrollTo().assertIsDisplayed()
  }
}
