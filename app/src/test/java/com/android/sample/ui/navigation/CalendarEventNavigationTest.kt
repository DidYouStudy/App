// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.navigation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.DidYouStudyApp
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GroupSession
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
import com.android.sample.ui.eventplanning.EventPlanningScreenTestTags as EditTags
import com.android.sample.ui.sharedComponents.ConfirmDeleteEventDialogTestTags as ConfirmTags
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/** Exercises Calendar, Details, and Edit through the production navigation graph. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class CalendarEventNavigationTest {
  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  private val userId = "calendar-navigation-user"
  private val previousMonday =
      LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
  private val otherEvent = event("other-event", previousMonday, "Linear algebra")
  private val selectedEvent =
      event("calendar-event?selected=2", previousMonday.plusDays(1), "Operating systems")
  private val selectedCardTag = CalendarTestTags.eventCard(selectedEvent.id, dayIndex = 1)
  private val otherCardTag = CalendarTestTags.eventCard(otherEvent.id, dayIndex = 0)
  private val events = TestEventsRepository(InMemoryEventsRepository())
  private val groupSessions = InMemoryGroupSessionsRepository()

  /** Seeds two distinguishable cards and opens the week containing them. */
  @Before
  fun openCalendarWeek() {
    val auth = TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null) }
    val preferences = mock<PreferencesRepository>()
    val trackedSubjects = InMemoryTrackedSubjectRepository()
    runBlocking {
      whenever(preferences.getPreferences(userId))
          .thenReturn(Result.success(UserPreferences(userId)))
      events.saveEvents(listOf(otherEvent, selectedEvent)).getOrThrow()
      trackedSubjects
          .saveDecisions(userId, mapOf("Linear algebra" to false, "Operating systems" to false))
          .getOrThrow()
    }
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(preferences)
    ProfileRepositoryProvider.setRepository(mock<ProfileRepository>())
    EventsRepositoryProvider.setRepository(events)
    GroupSessionsRepositoryProvider.setRepository(groupSessions)
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
    TrackedSubjectRepositoryProvider.setRepository(trackedSubjects)
    reportValidatedInternet()

    composeRule.setContent { DidYouStudyApp() }
    composeRule.onNodeWithTag(NavigationTestTags.CALENDAR_TAB).performClick()
    composeRule.onNodeWithTag(CalendarTestTags.PREVIOUS_WEEK).performClick()
    composeRule.onNodeWithTag(otherCardTag).assertIsDisplayed()
    composeRule.onNodeWithTag(selectedCardTag).assertIsDisplayed()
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

  /** Hosted and joined cards appear in the open week; leaving removes only the joined card. */
  @Test
  fun groupSessionsUpdateInTheOpenCalendarWeek() {
    val hosted =
        GroupSession(
            id = "hosted-session",
            createdBy = userId,
            memberIds = listOf(userId),
            details = otherEvent.details,
            createdAt = otherEvent.createdAt,
        )
    val joined =
        hosted.copy(
            id = "joined-session",
            createdBy = "another-student",
            memberIds = listOf("another-student", userId),
            details = selectedEvent.details,
        )
    runBlocking {
      groupSessions.saveSession(userId, hosted).getOrThrow()
      groupSessions.saveSession(joined.createdBy, joined).getOrThrow()
    }

    val hostedCard = composeRule.onNodeWithTag(CalendarTestTags.eventCard(hosted.id, 0))
    val joinedCard = composeRule.onNodeWithTag(CalendarTestTags.eventCard(joined.id, 1))
    hostedCard.assertIsDisplayed().assertHasClickAction()
    joinedCard.assertIsDisplayed().assertHasClickAction()
    composeRule.onNodeWithTag(selectedCardTag).assertIsDisplayed()

    runBlocking { groupSessions.leaveSession(userId, joined.id).getOrThrow() }

    joinedCard.assertDoesNotExist()
    hostedCard.assertIsDisplayed()
    openDetails()
  }

  /** A joined group session card opens its Details as a group session; Back keeps the week. */
  @Test
  fun groupSessionCardOpensDetailsAndBackReturnsToTheSameWeek() {
    val joined =
        GroupSession(
            id = "joined-session",
            createdBy = "another-student",
            memberIds = listOf("another-student", userId),
            details = event("unused", previousMonday.plusDays(2), "Group revision").details,
            createdAt = selectedEvent.createdAt,
        )
    runBlocking { groupSessions.saveSession(joined.createdBy, joined).getOrThrow() }
    val joinedCard = CalendarTestTags.eventCard(joined.id, dayIndex = 2)

    composeRule.onNodeWithTag(joinedCard).performTouchInput { click(center) }

    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Group revision")
    composeRule.onNodeWithTag(DetailsTags.NOT_FOUND).assertDoesNotExist()
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(joinedCard).assertIsDisplayed()
  }

  /** The host opens the group session editor from Details, and Details shows the saved change. */
  @Test
  fun hostEditsGroupSessionFromDetailsAndDetailsRefreshes() {
    val hosted =
        GroupSession(
            id = "hosted-session",
            createdBy = userId,
            memberIds = listOf(userId),
            details = event("unused", previousMonday.plusDays(2), "Hosted revision").details,
            createdAt = selectedEvent.createdAt,
        )
    runBlocking { groupSessions.saveSession(userId, hosted).getOrThrow() }
    composeRule
        .onNodeWithTag(CalendarTestTags.eventCard(hosted.id, dayIndex = 2))
        .performTouchInput { click(center) }
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Hosted revision")
    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).assertDoesNotExist()

    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Hosted revision")
    replaceDescription("Bring past exams")
    composeRule.onNodeWithTag(EditTags.SAVE_BUTTON).performClick()

    composeRule.onNodeWithTag(DetailsTags.DESCRIPTION).assertTextContains("Bring past exams")
    val stored = runBlocking { groupSessions.getSession(hosted.id).getOrThrow() }
    assertEquals("Bring past exams", stored.details.description)
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    assertCalendarWeekIsDisplayed()
  }

  /** The host deletes a group session from its editor and lands back on the same Calendar week. */
  @Test
  fun hostDeletesGroupSessionInEditReturnsDirectlyToCalendar() {
    val hosted =
        GroupSession(
            id = "hosted?kind=PERSONAL&x=1",
            createdBy = userId,
            memberIds = listOf(userId),
            details = event("unused", previousMonday.plusDays(2), "Hosted revision").details,
            createdAt = selectedEvent.createdAt,
        )
    runBlocking { groupSessions.saveSession(userId, hosted).getOrThrow() }
    val card = CalendarTestTags.eventCard(hosted.id, dayIndex = 2)
    composeRule.onNodeWithTag(card).performTouchInput { click(center) }
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Hosted revision")

    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    confirmDelete()

    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(card).assertDoesNotExist()
    // A further Back must not land on a stale Details entry for the deleted session.
    pressSystemBack()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertDoesNotExist()
  }

  /** A member who does not host the session gets no Edit or Delete in Details. */
  @Test
  fun memberSeesNoActionsOnGroupSessionDetails() {
    val joined =
        GroupSession(
            id = "joined-session",
            createdBy = "another-student",
            memberIds = listOf("another-student", userId),
            details = event("unused", previousMonday.plusDays(2), "Group revision").details,
            createdAt = selectedEvent.createdAt,
        )
    runBlocking { groupSessions.saveSession(joined.createdBy, joined).getOrThrow() }

    composeRule
        .onNodeWithTag(CalendarTestTags.eventCard(joined.id, dayIndex = 2))
        .performTouchInput { click(center) }

    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Group revision")
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).assertDoesNotExist()
    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).assertDoesNotExist()
  }

  /** Renders both halves of a joined session that crosses the selected week's boundary. */
  @Test
  fun joinedGroupSessionAppearsInBothWeeksWhenItCrossesSundayMidnight() {
    val sunday = previousMonday.plusDays(6)
    val monday = sunday.plusDays(1)
    val zone = ZoneId.systemDefault()
    val startsAt = sunday.atTime(23, 0).atZone(zone).toInstant()
    val session =
        GroupSession(
            id = "overnight-group-session",
            createdBy = "another-student",
            memberIds = listOf("another-student", userId),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Overnight study",
                    startsAt = startsAt,
                    endsAt = monday.atTime(1, 0).atZone(zone).toInstant(),
                ),
            createdAt = startsAt,
        )
    runBlocking { groupSessions.saveSession(session.createdBy, session).getOrThrow() }

    val sundayCard = composeRule.onNodeWithTag(CalendarTestTags.eventCard(session.id, dayIndex = 6))
    val mondayCard = composeRule.onNodeWithTag(CalendarTestTags.eventCard(session.id, dayIndex = 0))
    val timeline =
        composeRule.onNode(
            hasScrollAction() and hasAnyAncestor(hasTestTag(CalendarTestTags.TIME_GRID))
        )
    val range = timeline.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    composeRule.onNodeWithTag(CalendarTestTags.dayNumber(sunday)).assertIsDisplayed()
    timeline.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
    sundayCard.assertIsDisplayed()
    mondayCard.assertDoesNotExist()

    composeRule.onNodeWithTag(CalendarTestTags.NEXT_WEEK).performClick()

    composeRule.onNodeWithTag(CalendarTestTags.dayNumber(monday)).assertIsDisplayed()
    timeline.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -range.maxValue()) }
    mondayCard.assertIsDisplayed()
    sundayCard.assertDoesNotExist()
  }

  /** Repeated card and Back taps still take a single trip to Details and back. */
  @Test
  fun repeatedCardAndBackTapsReturnToTheSelectedCalendarWeek() {
    composeRule.onNodeWithTag(selectedCardTag).performTouchInput { repeat(3) { click(center) } }
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")

    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performTouchInput {
      repeat(3) { click(center) }
    }

    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(selectedCardTag).assertIsDisplayed()
  }

  /** Edit loads the selected event, and Back discards edits and returns to its Details. */
  @Test
  fun editBackDiscardsChangesAndReturnsToDetails() {
    openEdit()
    replaceDescription("Unsaved description")

    composeRule.onNodeWithTag(EditTags.BACK_BUTTON).performClick()

    composeRule.onNodeWithTag(DetailsTags.DESCRIPTION).assertTextContains("Review the notes")
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    assertCalendarWeekIsDisplayed()
  }

  /** System Back follows the same two steps as the in-app back arrows. */
  @Test
  fun systemBackFromEditReturnsThroughDetailsToCalendar() {
    openEdit()

    pressSystemBack()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
    pressSystemBack()

    assertCalendarWeekIsDisplayed()
  }

  /** Saving updates the same event and displays its persisted values on return to Details. */
  @Test
  fun editSaveReturnsToDetailsWithTheUpdatedEvent() {
    openEdit()
    replaceDescription("Bring the practice exam")

    composeRule.onNodeWithTag(EditTags.SAVE_BUTTON).performTouchInput {
      repeat(3) { click(center) }
    }

    composeRule.onNodeWithTag(DetailsTags.DESCRIPTION).assertTextContains("Bring the practice exam")
    assertEquals(1, events.saveAttempts)
    val savedEvent = runBlocking { events.getEvent(userId, selectedEvent.id).getOrThrow() }
    assertEquals("Bring the practice exam", savedEvent.details.description)
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    assertCalendarWeekIsDisplayed()
  }

  /** Edit stays open until a stored save is acknowledged and Details can reload. */
  @Test
  fun backWaitsForPendingSaveToRefreshDetails() {
    val acknowledgement = CompletableDeferred<Unit>()
    events.saveAcknowledgement = acknowledgement
    openEdit()
    replaceDescription("Saved while Back is pressed")

    composeRule.onNodeWithTag(EditTags.SAVE_BUTTON).performClick()
    composeRule.onNodeWithTag(EditTags.BACK_BUTTON).assertIsNotEnabled()
    val stored = runBlocking { events.getEvent(userId, selectedEvent.id).getOrThrow() }
    assertEquals("Saved while Back is pressed", stored.details.description)
    pressSystemBack()
    composeRule.onNodeWithTag(EditTags.SCREEN_CONTAINER).assertIsDisplayed()

    acknowledgement.complete(Unit)
    composeRule
        .onNodeWithTag(DetailsTags.DESCRIPTION)
        .assertTextContains("Saved while Back is pressed")
  }

  /** Each card opens its own event even when one starts with and contains the other. */
  @Test
  fun bothOverlappingCardsCanBeOpenedByTouch() {
    val shortEvent =
        selectedEvent.copy(
            id = "short-event",
            details =
                selectedEvent.details.copy(
                    subject = "Shorter event",
                    endsAt = selectedEvent.details.endsAt.minus(1, ChronoUnit.HOURS),
                ),
        )
    runBlocking { events.saveEvents(listOf(shortEvent)).getOrThrow() }
    val shortCardTag = CalendarTestTags.eventCard(shortEvent.id, dayIndex = 1)

    composeRule.onNodeWithTag(shortCardTag).performTouchInput { click(center) }
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Shorter event")
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()

    composeRule.onNodeWithTag(selectedCardTag).performTouchInput { click(center) }
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
  }

  /** Deleting in Details returns to Calendar and removes the selected card. */
  @Test
  fun detailsDeleteReturnsToCalendar() {
    openDetails()

    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performTouchInput {
      repeat(3) { click(center) }
    }
    confirmDelete()

    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(selectedCardTag).assertDoesNotExist()
    assertEquals(1, events.deleteAttempts)
  }

  /** Tapping Delete in Details only asks for confirmation: the event is kept until confirmed. */
  @Test
  fun detailsDeleteAsksForConfirmationBeforeDeleting() {
    openDetails()

    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performClick()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertIsDisplayed()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
    assertEquals(0, events.deleteAttempts)
    val stored = runBlocking { events.getEvent(userId, selectedEvent.id).getOrThrow() }
    assertEquals(selectedEvent, stored)
  }

  /** Cancelling the confirmation keeps the event, and Back then returns to its Calendar card. */
  @Test
  fun detailsDeleteCancelKeepsTheEvent() {
    openDetails()
    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performClick()

    cancelDelete()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertDoesNotExist()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
    assertEquals(0, events.deleteAttempts)
    composeRule.onNodeWithTag(DetailsTags.BACK_BUTTON).performClick()
    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(selectedCardTag).assertIsDisplayed()
  }

  /** Back on the confirmation closes only the dialog: Details and the event stay. */
  @Test
  fun systemBackOnDetailsDeleteConfirmationKeepsDetailsOpen() {
    openDetails()
    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertIsDisplayed()

    Espresso.pressBack()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertDoesNotExist()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
    assertEquals(0, events.deleteAttempts)
  }

  /** Deleting in Edit also removes the deleted event's Details entry. */
  @Test
  fun editDeleteReturnsDirectlyToCalendar() {
    openEdit()

    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performTouchInput {
      repeat(3) { click(center) }
    }
    confirmDelete()

    assertCalendarWeekIsDisplayed()
    composeRule.onNodeWithTag(selectedCardTag).assertDoesNotExist()
    assertEquals(1, events.deleteAttempts)
  }

  /** Cancelling the confirmation in Edit keeps the event and the unsaved form edits. */
  @Test
  fun editDeleteCancelKeepsTheEventAndUnsavedEdits() {
    openEdit()
    replaceDescription("Unsaved description")
    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertIsDisplayed()
    assertEquals(0, events.deleteAttempts)

    cancelDelete()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertDoesNotExist()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Operating systems")
    composeRule.onNodeWithTag(EditTags.DESCRIPTION_INPUT).assertTextContains("Unsaved description")
    assertEquals(0, events.deleteAttempts)
    val stored = runBlocking { events.getEvent(userId, selectedEvent.id).getOrThrow() }
    assertEquals(selectedEvent, stored)
  }

  /** Back on the confirmation in Edit closes only the dialog: the editor and its edits stay. */
  @Test
  fun systemBackOnEditDeleteConfirmationKeepsTheEditorOpen() {
    openEdit()
    replaceDescription("Unsaved description")
    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertIsDisplayed()

    Espresso.pressBack()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertDoesNotExist()
    composeRule.onNodeWithTag(EditTags.DESCRIPTION_INPUT).assertTextContains("Unsaved description")
    assertEquals(0, events.deleteAttempts)
  }

  /** A host who cancels the confirmation keeps the group session and stays in its editor. */
  @Test
  fun hostCancelsGroupSessionDeleteInEditAndKeepsTheSession() {
    val hosted =
        GroupSession(
            id = "hosted-session",
            createdBy = userId,
            memberIds = listOf(userId),
            details = event("unused", previousMonday.plusDays(2), "Hosted revision").details,
            createdAt = selectedEvent.createdAt,
        )
    runBlocking { groupSessions.saveSession(userId, hosted).getOrThrow() }
    val card = CalendarTestTags.eventCard(hosted.id, dayIndex = 2)
    composeRule.onNodeWithTag(card).performTouchInput { click(center) }
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Hosted revision")

    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertIsDisplayed()
    cancelDelete()

    composeRule.onNodeWithTag(ConfirmTags.DIALOG).assertDoesNotExist()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Hosted revision")
    val stored = runBlocking { groupSessions.getSession(hosted.id).getOrThrow() }
    assertEquals(hosted, stored)
    composeRule.onNodeWithTag(EditTags.BACK_BUTTON).performClick()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Hosted revision")
  }

  /** A failed write keeps the user on the screen where the action started. */
  @Test
  fun failedWritesKeepTheCurrentScreenAndEvent() {
    events.rejectWrites = true
    openDetails()

    composeRule.onNodeWithTag(DetailsTags.DELETE_BUTTON).performClick()
    confirmDelete()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
    assertEquals(1, events.deleteAttempts)
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    replaceDescription("Unsaved description")

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag(EditTags.SAVE_BUTTON).performClick()
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(EditTags.ERROR_TEXT).assertIsDisplayed()
    assertEquals(1, events.saveAttempts)
    composeRule.onNodeWithTag(EditTags.DELETE_BUTTON).performClick()
    // The clock is paused: advance a frame so that the confirmation dialog is composed.
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    confirmDelete()
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag(EditTags.ERROR_TEXT).assertIsDisplayed()
    assertEquals(2, events.deleteAttempts)

    val storedEvent = runBlocking { events.getEvent(userId, selectedEvent.id).getOrThrow() }
    assertEquals(selectedEvent, storedEvent)
  }

  /** Taps "Delete" in the delete confirmation dialog. */
  private fun confirmDelete() {
    composeRule.onNodeWithTag(ConfirmTags.CONFIRM_BUTTON).performClick()
  }

  /** Taps "Cancel" in the delete confirmation dialog. */
  private fun cancelDelete() {
    composeRule.onNodeWithTag(ConfirmTags.CANCEL_BUTTON).performClick()
  }

  /** Opens the second card and verifies its identity from the rendered subject. */
  private fun openDetails() {
    composeRule.onNodeWithTag(selectedCardTag).performClick()
    composeRule.onNodeWithTag(DetailsTags.SUBJECT).assertTextContains("Operating systems")
  }

  /** Opens Edit and verifies the form was populated for the selected event. */
  private fun openEdit() {
    openDetails()
    composeRule.onNodeWithTag(DetailsTags.EDIT_BUTTON).performClick()
    composeRule.onNodeWithTag(EditTags.SUBJECT_SELECTOR).assertTextContains("Operating systems")
  }

  /** Edits a field whose value is also visible on Details. */
  private fun replaceDescription(value: String) {
    composeRule
        .onNodeWithTag(EditTags.DESCRIPTION_INPUT)
        .performScrollTo()
        .performTextReplacement(value)
  }

  /**
   * Robolectric's default network has no validated internet, so the app would treat the device as
   * offline and block group session writes. Reports a validated connection instead.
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

  /** Confirms Calendar kept its week and its unrelated event. */
  private fun assertCalendarWeekIsDisplayed() {
    composeRule.onNodeWithTag(CalendarTestTags.dayNumber(previousMonday)).assertIsDisplayed()
    composeRule.onNodeWithTag(otherCardTag).assertIsDisplayed()
  }

  /** Sends Back through the activity dispatcher used by the navigation graph. */
  private fun pressSystemBack() {
    composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
  }

  /** Places a two-hour card within the calendar's initial visible time range. */
  private fun event(id: String, day: LocalDate, subject: String): PersonalEvent {
    val start = day.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
    return PersonalEvent(
        id = id,
        ownerId = userId,
        details =
            EventDetails(
                type = EventType.STUDY_SESSION,
                subject = subject,
                startsAt = start,
                endsAt = start.plus(2, ChronoUnit.HOURS),
                description = "Review the notes",
            ),
        createdAt = start,
    )
  }

  /** Uses normal in-memory reads and records writes, which can be made to fail. */
  private class TestEventsRepository(private val delegate: EventsRepository) :
      EventsRepository by delegate {
    var rejectWrites = false
    var saveAcknowledgement: CompletableDeferred<Unit>? = null
    var saveAttempts = 0
      private set

    var deleteAttempts = 0
      private set

    override suspend fun saveEvent(event: PersonalEvent): Result<Unit> {
      saveAttempts++
      if (rejectWrites) return Result.failure(EventsException(EventsError.STORAGE_FAILURE))
      val result = delegate.saveEvent(event)
      saveAcknowledgement?.await()
      return result
    }

    override suspend fun deleteEvent(ownerId: String, eventId: String): Result<Unit> {
      deleteAttempts++
      if (rejectWrites) return Result.failure(EventsException(EventsError.STORAGE_FAILURE))
      return delegate.deleteEvent(ownerId, eventId)
    }
  }
}
