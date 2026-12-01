// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.navigation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.DidYouStudyApp
import com.android.sample.R
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.calendar.CalendarTestTags
import com.android.sample.ui.eventplanning.EventDetailsScreenTestTags as DetailsTags
import com.android.sample.ui.sessioncomment.SessionCommentScreenTestTags as CommentTags
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Exercises the comment flow through the production navigation graph: a past event's Details opens
 * the Session comment screen, and the saved comment appears on Details without a reload.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class SessionCommentFlowTest {
  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  private val userId = "comment-flow-user"
  private val previousMonday =
      LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
  private val pastEvent = pastEvent("past-event", previousMonday)
  private val cardTag = CalendarTestTags.eventCard(pastEvent.id, dayIndex = 0)

  /** Signs in, seeds one event of last week, and opens its Details from the Calendar. */
  @Before
  fun openPastEventDetails() {
    val auth =
        TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null, null) }
    val preferences = mock<PreferencesRepository>()
    val events = InMemoryEventsRepository()
    runBlocking {
      whenever(preferences.getPreferences(userId))
          .thenReturn(Result.success(UserPreferences(userId)))
      events.saveEvent(pastEvent).getOrThrow()
    }
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    ProfileRepositoryProvider.setRepository(mock<ProfileRepository>())
    EventsRepositoryProvider.setRepository(events)
    GroupSessionsRepositoryProvider.setRepository(InMemoryGroupSessionsRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    reportValidatedInternet()

    composeRule.setContent { DidYouStudyApp() }
    composeRule.onNodeWithTag(NavigationTestTags.CALENDAR_TAB).performClick()
    composeRule.onNodeWithTag(CalendarTestTags.PREVIOUS_WEEK).performClick()
    composeRule.onNodeWithTag(cardTag).performTouchInput { click(center) }
    waitForTag(DetailsTags.COMMENT_BUTTON)
  }

  /** Clears the provider overrides so each test starts with a fresh signed-in session. */
  @After
  fun clearProviders() {
    AuthRepositoryProvider.setRepository(null)
    PreferencesRepositoryProvider.setRepository(null)
    ProfileRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    GroupSessionsRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
  }

  /** Add comment → type → Save returns to Details, which now shows the comment and Edit. */
  @Test
  fun addComment_savesAndShowsItOnDetails() {
    composeRule
        .onNodeWithTag(DetailsTags.COMMENT_EMPTY)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_empty))
    composeRule.onNodeWithTag(DetailsTags.COMMENT_BUTTON).performScrollTo().performClick()
    waitForTag(CommentTags.FIELD)

    composeRule.onNodeWithTag(CommentTags.FIELD).performTextInput("Focused well")
    composeRule.onNodeWithTag(CommentTags.SAVE_BUTTON).performClick()

    waitForTag(DetailsTags.COMMENT_TEXT)
    composeRule.onNodeWithTag(DetailsTags.SCREEN).assertIsDisplayed()
    composeRule
        .onNodeWithTag(DetailsTags.COMMENT_TEXT)
        .performScrollTo()
        .assertTextEquals("Focused well")
    composeRule
        .onNodeWithTag(DetailsTags.COMMENT_BUTTON)
        .performScrollTo()
        .assertTextEquals(string(R.string.event_details_comment_edit))
  }

  /** Back from the comment screen without changes returns to the same Details. */
  @Test
  fun backWithoutChanges_returnsToDetails() {
    composeRule.onNodeWithTag(DetailsTags.COMMENT_BUTTON).performScrollTo().performClick()
    waitForTag(CommentTags.FIELD)

    composeRule.onNodeWithTag(CommentTags.BACK_BUTTON).performClick()

    waitForTag(DetailsTags.COMMENT_EMPTY)
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextEquals("Operating systems")
  }

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun waitForTag(tag: String) {
    composeRule.waitUntil(5_000) {
      composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** A two-hour session at 10:00 on [day], within the calendar's initial visible range. */
  private fun pastEvent(id: String, day: LocalDate): PersonalEvent {
    val start = day.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
    return PersonalEvent(
        id = id,
        ownerId = userId,
        details =
            EventDetails(
                type = EventType.STUDY_SESSION,
                subject = "Operating systems",
                startsAt = start,
                endsAt = start.plus(2, ChronoUnit.HOURS),
            ),
        createdAt = start,
    )
  }

  /**
   * Robolectric reports no validated network by default, which the app treats as offline. Reports a
   * validated connection instead.
   */
  private fun reportValidatedInternet() {
    val connectivity =
        ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(ConnectivityManager::class.java)
    val capabilities =
        ShadowNetworkCapabilities.newInstance().also {
          shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, capabilities)
  }
}
