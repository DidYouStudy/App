// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.DidYouStudyApp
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
import com.android.sample.ui.dashboard.DashboardContentTestTags as DashboardTags
import com.android.sample.ui.eventplanning.EventDetailsScreenTestTags as DetailsTags
import com.android.sample.ui.eventplanning.EventPlanningScreenTestTags as EditTags
import com.android.sample.ui.sharedComponents.ConfirmDeleteEventDialogTestTags as ConfirmTags
import com.android.sample.ui.stats.SubjectStatsDetailTestTags as StatsTags
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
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
import org.robolectric.annotation.Config

/**
 * Exercises opening Event details from the subject statistics screen, and from the Dashboard's day
 * card, through the production navigation graph.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class SubjectStatsEventNavigationTest {
  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  private val userId = "stats-navigation-user"
  private val subject = "Operating systems"
  private val previousMonday =
      LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)

  // Last week's sessions have always ended, so both are counted in the statistics.
  private val otherEvent = event("other-event", previousMonday, "First session")
  private val selectedEvent =
      event("stats-event?selected=2", previousMonday.plusDays(1), "Second session")
  private val events = InMemoryEventsRepository()

  /** Signs in, seeds two sessions of one tracked subject, and starts on the Dashboard. */
  @Before
  fun startApp() {
    val auth = TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null) }
    val preferences = mock<PreferencesRepository>()
    val trackedSubjects = InMemoryTrackedSubjectRepository()
    runBlocking {
      whenever(preferences.getPreferences(userId))
          .thenReturn(Result.success(UserPreferences(userId)))
      events.saveEvents(listOf(otherEvent, selectedEvent)).getOrThrow()
      trackedSubjects.saveDecisions(userId, mapOf(subject to true)).getOrThrow()
    }
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    ProfileRepositoryProvider.setRepository(mock<ProfileRepository>())
    EventsRepositoryProvider.setRepository(events)
    GroupSessionsRepositoryProvider.setRepository(InMemoryGroupSessionsRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
    TrackedSubjectRepositoryProvider.setRepository(trackedSubjects)

    composeRule.setContent { DidYouStudyApp() }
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

  /** A card opens the Details of its own event, and Back returns to the same selected week. */
  @Test
  fun sessionCardOpensItsEventDetailsAndBackKeepsTheSelectedWeek() {
    openStatsOfPreviousWeek()

    openFromStats(selectedEvent)
    assertDetailsShow("Second session")
    pressDetailsBack()

    assertStatsOfPreviousWeek()
    openFromStats(otherEvent)
    assertDetailsShow("First session")
  }

  /** Repeated taps open a single Details entry, so one Back is enough to return. */
  @Test
  fun repeatedCardTapsOpenDetailsOnce() {
    openStatsOfPreviousWeek()

    card(selectedEvent).performScrollTo().performTouchInput { repeat(3) { click(center) } }
    assertDetailsShow("Second session")
    pressDetailsBack()

    assertStatsOfPreviousWeek()
  }

  /** Deleting from Details returns to the statistics, which no longer list the event. */
  @Test
  fun deletingFromDetailsReturnsToStatsWithoutTheSession() {
    openStatsOfPreviousWeek()
    openFromStats(selectedEvent)

    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.CONFIRM_BUTTON).performClick()

    assertStatsOfPreviousWeek()
    card(selectedEvent).assertDoesNotExist()
  }

  /** Deleting from the editor skips the deleted event's Details and returns to the statistics. */
  @Test
  fun deletingFromTheEditorReturnsToStatsWithoutTheSession() {
    openStatsOfPreviousWeek()
    openFromStats(selectedEvent)
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()

    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.CONFIRM_BUTTON).performClick()

    assertStatsOfPreviousWeek()
    card(selectedEvent).assertDoesNotExist()
  }

  /** The Dashboard's day card still opens Details through the shared navigation function. */
  @Test
  fun dashboardDayCardOpensEventDetails() {
    // A time that does not cover now, so the event is only listed in "Your day".
    // Read the clock once, so the date and the hour cannot fall on two sides of midnight.
    val now = LocalDateTime.now()
    val hour = if (now.hour < 12) 20 else 2
    val today = event("today-event", now.toLocalDate(), "Today's session", hour)
    runBlocking { events.saveEvent(today).getOrThrow() }

    composeRule
        .onNodeWithTag(DashboardTags.sessionSubject(0), useUnmergedTree = true)
        .performScrollTo()
        .performClick()

    assertDetailsShow("Today's session")
  }

  /** Goes from the Dashboard stats card to the subject's statistics and selects last week. */
  private fun openStatsOfPreviousWeek() {
    composeRule.onNodeWithTag(DashboardTags.STATS_SELECTOR).performScrollTo().performClick()
    composeRule.onNodeWithTag(DashboardTags.statsSubjectOption(0)).performClick()
    composeRule.onNodeWithTag(DashboardTags.STATS_MORE_OPTIONS).performScrollTo().performClick()
    composeRule.onNodeWithTag(StatsTags.weekChip(previousMonday)).performClick()
    assertStatsOfPreviousWeek()
  }

  /** The statistics card of [event]. */
  private fun card(event: PersonalEvent) =
      composeRule.onNodeWithTag(StatsTags.sessionCard(event.id))

  /** Taps the statistics card of [event]. */
  private fun openFromStats(event: PersonalEvent) {
    card(event).performScrollTo().performClick()
  }

  /** Checks that Details are open on the event with [description]. */
  private fun assertDetailsShow(description: String) {
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains(subject)
    composeRule.onNodeWithTag(DetailsTags.DESCRIPTION).assertTextContains(description)
  }

  private fun pressDetailsBack() {
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
  }

  /** Checks that the statistics are shown with last week still selected. */
  private fun assertStatsOfPreviousWeek() {
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertDoesNotExist()
    composeRule.onNodeWithTag(StatsTags.weekChip(previousMonday)).assertIsSelected()
    card(otherEvent).performScrollTo().assertIsDisplayed()
  }

  /** A one-hour study session of [subject] on [day], told apart by its [description]. */
  private fun event(
      id: String,
      day: LocalDate,
      description: String,
      hour: Int = 10,
  ): PersonalEvent {
    val start = day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant()
    return PersonalEvent(
        id = id,
        ownerId = userId,
        details =
            EventDetails(
                type = EventType.STUDY_SESSION,
                subject = subject,
                startsAt = start,
                endsAt = start.plus(1, ChronoUnit.HOURS),
                description = description,
            ),
        createdAt = start,
    )
  }
}
