// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.ui.eventplanning.SAMPLE_END
import com.android.sample.ui.eventplanning.SAMPLE_EVENT_ID
import com.android.sample.ui.eventplanning.SAMPLE_OWNER_ID
import com.android.sample.ui.eventplanning.SAMPLE_START
import com.android.sample.ui.eventplanning.samplePersonalEvent
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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

/**
 * UI tests for the Session comment screen, on the JVM with Robolectric.
 *
 * Stateless tests pass an explicit [SessionCommentUiState]; stateful tests wire a real
 * [SessionCommentViewModel] to an [InMemoryStudyLogRepository]. Times are shown in Europe/Berlin,
 * where the sample event runs 10:15–12:00.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Config(qualifiers = "w411dp-h891dp")
@RunWith(AndroidJUnit4::class)
class SessionCommentScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val testDispatcher = UnconfinedTestDispatcher()
  private val zone = ZoneId.of("Europe/Berlin")
  private lateinit var authRepository: AuthRepository
  private lateinit var eventsRepository: EventsRepository
  private lateinit var studyLogRepository: InMemoryStudyLogRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = mock()
    whenever(authRepository.currentUser)
        .thenReturn(MutableStateFlow<UserAccount?>(UserAccount(SAMPLE_OWNER_ID, null, null, null)))
    eventsRepository = mock()
    runBlocking {
      whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
          .thenReturn(Result.success(samplePersonalEvent()))
    }
    studyLogRepository = InMemoryStudyLogRepository()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** A loaded state for the sample event with 1h 20m of focus and the comment "Good". */
  private fun loadedState() =
      SessionCommentUiState(
          isLoading = false,
          subject = "Algebra",
          startsAt = SAMPLE_START,
          endsAt = SAMPLE_END,
          focusedSeconds = 4800,
          plannedSeconds = 6300,
          savedComment = "Good",
          draft = "Good",
      )

  /** Shows the stateful screen; navigation callbacks record their names in [events]. */
  private fun setStatefulContent(events: MutableList<String> = mutableListOf()) {
    val viewModel = SessionCommentViewModel(authRepository, eventsRepository, studyLogRepository)
    composeTestRule.setContent {
      SessionCommentScreen(
          eventId = SAMPLE_EVENT_ID,
          onNavigateBack = { events += "back" },
          onSaved = { events += "saved" },
          viewModel = viewModel,
          zone = zone,
      )
    }
    settle()
  }

  private fun settle() {
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  // A24
  @Test
  fun loadedState_showsContextFocusTimeCommentAndCounter() {
    composeTestRule.setContent { SessionCommentStateless(state = loadedState(), zone = zone) }

    node(SessionCommentScreenTestTags.CONTEXT_LINE)
        .assertTextEquals("Algebra · Nov 2, 2026, 10:15 – 12:00")
    node(SessionCommentScreenTestTags.FOCUS_TIME).assertTextEquals("1h 20m focused")
    node(SessionCommentScreenTestTags.PLANNED_TIME).assertTextEquals("of 1h 45m planned")
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("Good")
    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("4 / 500")
  }

  // A26
  @Test
  fun typing_updatesTheCounterLive() {
    setStatefulContent()

    node(SessionCommentScreenTestTags.FIELD).performTextInput("Hello")
    settle()

    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("5 / 500")
  }

  // A33
  @Test
  fun save_storesTheCommentAndNotifiesOnce() {
    val events = mutableListOf<String>()
    setStatefulContent(events)

    node(SessionCommentScreenTestTags.FIELD).performTextInput("New")
    settle()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).performClick()
    settle()

    assertEquals(listOf("saved"), events)
    val stored = runBlocking {
      studyLogRepository.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID).first().getOrThrow()
    }
    assertEquals("New", stored?.comment)
  }
}
