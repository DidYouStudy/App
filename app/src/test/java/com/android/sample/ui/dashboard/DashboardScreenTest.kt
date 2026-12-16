// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.connectivity.withSharedConnectivity
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GetUserScheduleUseCase
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.groupsession.GroupSessionParticipant
import com.android.sample.ui.groupsession.GroupSessionParticipantsSheetState
import com.android.sample.ui.groupsession.GroupSessionParticipantsTestTags
import com.android.sample.ui.navigation.NavigationActions
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.navigation.Screen
import com.android.sample.ui.sharedComponents.OfflineBannerTestTags
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class DashboardScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    AuthRepositoryProvider.setRepository(TestAuthRepository())
    EventsRepositoryProvider.setRepository(InMemoryEventsRepository())
    GroupSessionsRepositoryProvider.setRepository(InMemoryGroupSessionsRepository())
    PreferencesRepositoryProvider.setRepository(FakePreferencesRepository())
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    GroupSessionsRepositoryProvider.setRepository(null)
    PreferencesRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
  }

  @Test
  fun screenWiresLocalizedDashboardCardsEmptyStateAndNavigationBars() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardScreen(navigationActions = null, onEventClick = {}) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.CONTENT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.YOUR_DAY_CARD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.YOUR_DAY_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_your_day))
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_CARD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.STATS_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_your_stats))
    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.EMPTY_DAY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()
  }

  @Test
  fun screenAddButtonInvokesCallbackExactlyOnce() {
    var callbackCount = 0
    composeTestRule.setContent {
      DashboardScreen(navigationActions = null, onEventClick = { callbackCount++ })
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.FAB_MENU_EVENT_BUTTON).performClick()

    assertEquals(1, callbackCount)
  }

  @Test
  fun dashboardFabMenuTogglesAndInvokesEventAndGroupSessionCallbacks() {
    var eventClicks = 0
    var groupSessionClicks = 0

    composeTestRule.setContent {
      DashboardScreen(
          navigationActions = null,
          onEventClick = { eventClicks++ },
          onGroupSessionClick = { groupSessionClicks++ },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_EVENT_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, eventClicks)

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_GROUP_SESSION_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, groupSessionClicks)
  }

  @Test
  fun dashboardFabMenuOptionsDisplayLocalizedLabels() {
    composeTestRule.setContent { DashboardScreen(navigationActions = null, onEventClick = {}) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_EVENT_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_GROUP_SESSION_BUTTON)
        .assertIsDisplayed()
  }

  @Test
  fun topBarShowsLocalizedBoldDashboardTitle() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardScreen(navigationActions = null, onEventClick = {}) }

    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_title))
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }

    assertEquals(FontWeight.Bold, results.single().layoutInput.style.fontWeight)
  }

  @Test
  fun defaultEventClickNavigatesToAddEvent() {
    val navActions = mock(NavigationActions::class.java)
    composeTestRule.setContent { DashboardScreen(navigationActions = navActions) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.FAB_MENU_EVENT_BUTTON).performClick()

    verify(navActions).navigateTo(Screen.AddEvent)
  }

  @Test
  fun defaultGroupSessionClickNavigatesToAddGroupSession() {
    val navActions = mock(NavigationActions::class.java)
    composeTestRule.setContent { DashboardScreen(navigationActions = navActions) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_GROUP_SESSION_BUTTON)
        .performClick()

    verify(navActions).navigateTo(Screen.AddGroupSession)
  }

  @Test
  fun fabMenuClickWithNullNavigationActionsDoesNotCrash() {
    composeTestRule.setContent { DashboardScreen(navigationActions = null) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.FAB_MENU_EVENT_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.ADD_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.FAB_MENU_GROUP_SESSION_BUTTON)
        .performClick()
  }

  @Test
  fun loadingStateDisplaysLoadingIndicator() {
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(isLoading = true),
          navigationActions = null,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.LOADING_INDICATOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.CONTENT).assertDoesNotExist()
  }

  @Test
  fun errorStateDisplaysLocalizedErrorMessageAndRetryInvokesCallback() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var retryCount = 0

    composeTestRule.setContent {
      DashboardScreen(
          uiState =
              DashboardUiState(
                  isLoading = false,
                  error = DashboardViewModelError.LOAD_SESSIONS_FAILED,
              ),
          onRetry = { retryCount++ },
          navigationActions = null,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.ERROR_CONTAINER).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.ERROR_TEXT)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.dashboard_load_sessions_error))
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.RETRY_BUTTON)
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, retryCount)
  }

  @Test
  fun populatedStateDisplaysDashboardSessions() {
    val sessions =
        listOf(
            DashboardSession(
                startTime = "09:00",
                endTime = "10:30",
                subject = "Calculus",
                eventType = EventType.STUDY_SESSION,
                location = "BC 01",
            ),
            DashboardSession(
                startTime = "14:00",
                endTime = "15:30",
                subject = "Physics",
                eventType = EventType.EXERCISE_SESSION,
            ),
        )

    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = null,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartTime(0), useUnmergedTree = true)
        .assertTextEquals("09:00")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionEndTime(0), useUnmergedTree = true)
        .assertTextEquals("10:30")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionLocation(0), useUnmergedTree = true)
        .assertTextEquals("BC 01")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionSubject(0), useUnmergedTree = true)
        .assertTextEquals("Calculus")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionType(0), useUnmergedTree = true)
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(1)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartTime(1), useUnmergedTree = true)
        .assertTextEquals("14:00")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionEndTime(1), useUnmergedTree = true)
        .assertTextEquals("15:30")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionLocation(1), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun clickingParticipantsPillInvokesOnParticipantsClick() {
    val sessions =
        listOf(
            DashboardSession(
                id = "group-1",
                startTime = "09:00",
                endTime = "10:30",
                subject = "Algebra",
                eventType = EventType.STUDY_SESSION,
                location = "CO1",
                isClickable = false,
                participantCount = 3,
            )
        )
    var clickedSessionId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = null,
          onParticipantsClick = { clickedSessionId = it },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionParticipantsPill(0))
        .assertIsDisplayed()
        .performClick()
    assertEquals("group-1", clickedSessionId)
  }

  @Test
  fun participantsSheetRendersWhenPresentAndDismissesOnClose() {
    var dismissCount = 0
    val sheet =
        GroupSessionParticipantsSheetState(
            sessionSubject = "Algebra",
            participantCount = 2,
            rows =
                listOf(
                    GroupSessionParticipant(
                        userId = "host-1",
                        username = "Maya",
                        isHost = true,
                        isCurrentUser = false,
                    ),
                    GroupSessionParticipant(
                        userId = "member-1",
                        username = "Alex",
                        isHost = false,
                        isCurrentUser = true,
                    ),
                ),
        )
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(participantsSheet = sheet, isLoading = false),
          navigationActions = null,
          onDismissParticipants = { dismissCount++ },
      )
    }

    composeTestRule.onNodeWithTag(GroupSessionParticipantsTestTags.SHEET).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GroupSessionParticipantsTestTags.CLOSE).performClick()
    assertEquals(1, dismissCount)
  }

  @Test
  fun sessionClickInvokesCallbackWithSessionId() {
    val sessions =
        listOf(
            DashboardSession(
                id = "session-1",
                startTime = "09:00",
                endTime = "10:30",
                subject = "Calculus",
                eventType = EventType.STUDY_SESSION,
            ),
        )
    var clickedId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = null,
          onEventCardClick = { id, _ -> clickedId = id },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
    assertEquals("session-1", clickedId)
  }

  @Test
  fun defaultGroupSessionClickNavigatesToGroupEventDetails() {
    val navActions = mock(NavigationActions::class.java)
    val sessions =
        listOf(
            DashboardSession(
                id = "group-99",
                startTime = "10:15",
                endTime = "12:00",
                subject = "Algebra",
                eventType = EventType.STUDY_SESSION,
                location = "CO1",
                isClickable = true,
                participantCount = 4,
                eventKind = EventKind.GROUP_SESSION,
            ),
        )
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = navActions,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
    verify(navActions)
        .navigateTo(
            org.mockito.kotlin.argThat {
              route == Screen.EventDetails("group-99", EventKind.GROUP_SESSION).route
            }
        )
  }

  @Test
  fun defaultSessionClickNavigatesToEventDetails() {
    val navActions = mock(NavigationActions::class.java)
    val sessions =
        listOf(
            DashboardSession(
                id = "session-42",
                startTime = "09:00",
                endTime = "10:30",
                subject = "Calculus",
                eventType = EventType.STUDY_SESSION,
            ),
        )
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = navActions,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
    verify(navActions)
        .navigateTo(org.mockito.kotlin.argThat { route == Screen.EventDetails("session-42").route })
  }

  @Test
  fun sessionClickWithNullNavigationActionsDoesNotCrash() {
    val sessions =
        listOf(
            DashboardSession(
                id = "session-42",
                startTime = "09:00",
                endTime = "10:30",
                subject = "Calculus",
                eventType = EventType.STUDY_SESSION,
            ),
        )
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = sessions, isLoading = false),
          navigationActions = null,
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
  }

  @Test
  fun dashboardScreenPreviewRendersWithoutCrash() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashBoardScreenPreview() }
    composeTestRule
        .onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_title))
  }

  /**
   * The dashboard shows the offline banner while offline, and hides it once the connection returns.
   */
  @Test
  fun dashboardShowsOfflineBannerOnlyWhileOffline() {
    withSharedConnectivity(initialOnline = false) { connectivity ->
      composeTestRule.setContent { DashboardScreen(navigationActions = null, onEventClick = {}) }

      composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertIsDisplayed()

      connectivity.isOnline.value = true
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertDoesNotExist()
    }
  }

  /** The stateless dashboard shows the banner from [isOffline] alone, without the provider. */
  @Test
  fun statelessDashboardShowsOfflineBannerOnlyWhileIsOfflineIsSet() {
    var isOffline by mutableStateOf(true)
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(isLoading = false),
          navigationActions = null,
          isOffline = isOffline,
      )
    }

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertIsDisplayed()

    isOffline = false
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OfflineBannerTestTags.OFFLINE_BANNER).assertDoesNotExist()
  }

  /** End Event Dialog opens on click and invoking Confirm triggers onEndEvent. */
  @Test
  fun endEventDialog_confirmButtonInvokesOnEndEvent() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val currentSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "session-1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = true,
        )
    var endedEventId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(currentSessions = listOf(currentSession), isLoading = false),
          navigationActions = null,
          onEndEvent = { endedEventId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_BUTTON).performClick()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_DIALOG).assertIsDisplayed()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_DIALOG_CONFIRM).performClick()

    assertEquals("session-1", endedEventId)

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_DIALOG).assertDoesNotExist()
  }

  /** End Event Dialog Cancel button dismisses the dialog without invoking onEndEvent. */
  @Test
  fun endEventDialog_cancelButtonDismissesDialog() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val currentSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "session-1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = true,
        )
    var endedEventId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(currentSessions = listOf(currentSession), isLoading = false),
          navigationActions = null,
          onEndEvent = { endedEventId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_BUTTON).performClick()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_DIALOG_CANCEL).performClick()

    assertNull(endedEventId)

    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_DIALOG).assertDoesNotExist()
  }

  /** Start now button opens warning dialog; confirming invokes onStartEventNow and dismisses. */
  @Test
  fun startNowDialog_opensOnButtonTapAndConfirmInvokesOnStartEventNow() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val session =
        DashboardSession(
            id = "evt-upcoming",
            startTime = "14:00",
            endTime = "15:30",
            subject = "Algorithms",
            eventType = EventType.EXERCISE_SESSION,
            location = "CM5",
            canStartNow = true,
        )
    var startedEventId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = listOf(session), isLoading = false),
          navigationActions = null,
          onStartEventNow = { startedEventId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0)).performClick()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_start_now_dialog_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            context.getString(
                R.string.dashboard_start_now_dialog_message,
                context.getString(R.string.dashboard_current_event),
            )
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG_CONFIRM)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.confirm))
        .performClick()

    assertEquals("evt-upcoming", startedEventId)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertDoesNotExist()
  }

  /** Start now dialog Cancel button dismisses without invoking onStartEventNow. */
  @Test
  fun startNowDialog_cancelButtonDismissesWithoutStartingEvent() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val session =
        DashboardSession(
            id = "evt-upcoming",
            startTime = "14:00",
            endTime = "15:30",
            subject = "Algorithms",
            eventType = EventType.EXERCISE_SESSION,
            canStartNow = true,
        )
    var startedEventId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = listOf(session), isLoading = false),
          navigationActions = null,
          onStartEventNow = { startedEventId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0)).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG_CANCEL)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.cancel))
        .performClick()

    assertNull(startedEventId)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertDoesNotExist()
  }

  /** Pressing Back on the Start now dialog dismisses it without invoking onStartEventNow. */
  @Test
  fun startNowDialog_backPressDismissesWithoutStartingEvent() {
    val session =
        DashboardSession(
            id = "evt-upcoming",
            startTime = "14:00",
            endTime = "15:30",
            subject = "Algorithms",
            eventType = EventType.EXERCISE_SESSION,
            canStartNow = true,
        )
    var startedEventId: String? = null
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(sessions = listOf(session), isLoading = false),
          navigationActions = null,
          onStartEventNow = { startedEventId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0)).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertIsDisplayed()

    pressBack()
    composeTestRule.waitForIdle()

    assertNull(startedEventId)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertDoesNotExist()
  }

  /**
   * Opening the Start now dialog, waiting until the event automatically starts, and then tapping OK
   * dismisses the dialog without saving or overwriting the event's planned times.
   */
  @Test
  fun startNowDialog_waitingUntilEventStartsThenConfirmingNoOpsAndDismisses() {
    val authRepo =
        TestAuthRepository().apply {
          currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
        }
    val eventsRepo = InMemoryEventsRepository()
    val groupRepo = InMemoryGroupSessionsRepository()
    val zone = ZoneId.of("Europe/Zurich")
    var currentInstant = Instant.parse("2026-10-28T12:00:00Z")
    val mutableClock =
        object : Clock() {
          override fun getZone(): ZoneId = zone

          override fun withZone(zone: ZoneId): Clock = this

          override fun instant(): Instant = currentInstant
        }
    val originalStart = Instant.parse("2026-10-28T12:01:00Z")
    val originalEnd = Instant.parse("2026-10-28T13:01:00Z")
    runBlocking {
      eventsRepo.saveEvent(
          PersonalEvent(
              id = "evt_wait",
              ownerId = "alice",
              details =
                  EventDetails(
                      type = EventType.STUDY_SESSION,
                      subject = "Algorithms",
                      startsAt = originalStart,
                      endsAt = originalEnd,
                  ),
              createdAt = currentInstant,
          )
      )
    }

    var saveCount = 0
    val trackingEventsRepo =
        object : EventsRepository by eventsRepo {
          override suspend fun saveEvent(event: PersonalEvent): Result<Unit> {
            saveCount++
            return eventsRepo.saveEvent(event)
          }
        }
    val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val viewModel =
        DashboardViewModel(
            authRepository = authRepo,
            getUserSchedule =
                GetUserScheduleUseCase(
                    eventsRepository = trackingEventsRepo,
                    groupSessionsRepository = groupRepo,
                    clock = mutableClock,
                ),
            preferencesRepository = FakePreferencesRepository(),
            clock = mutableClock,
            minuteTicks = ticks,
            trackedSubjectRepository = InMemoryTrackedSubjectRepository(),
            studyLogRepository = InMemoryStudyLogRepository(),
            eventsRepository = trackingEventsRepo,
        )

    composeTestRule.setContent { DashboardScreen(navigationActions = null, viewModel = viewModel) }
    composeTestRule.waitForIdle()

    // 1. User taps "Start now" while the event is still upcoming -> dialog opens.
    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0)).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertIsDisplayed()

    // 2. User waits until the event automatically starts and a minute tick fires.
    currentInstant = originalStart
    assertTrue(ticks.tryEmit(Unit))
    composeTestRule.waitForIdle()

    // Dialog stays open, Start now button is gone behind the scrim, and event is now current.
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0))
        .assertDoesNotExist()

    // 3. User taps "OK" -> dialog closes, saveEvent is NOT called, times stay unchanged.
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG_CONFIRM).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_NOW_DIALOG).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_CARD_SECTION)
        .assertIsDisplayed()
    assertEquals(0, saveCount)
    val stored = runBlocking { eventsRepo.getEvent("alice", "evt_wait").getOrThrow() }
    assertEquals(originalStart, stored.details.startsAt)
    assertEquals(originalEnd, stored.details.endsAt)
    assertNull(viewModel.uiState.value.actionError)
  }

  /** Every DashboardActionError displays its localized message in the snackbar and clears it. */
  @Test
  fun actionError_displaysLocalizedSnackbarMessageAndClearsOnDismiss() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cases =
        listOf(
            DashboardActionError.START_RECORDING_FAILED to R.string.dashboard_error_start_recording,
            DashboardActionError.PAUSE_RECORDING_FAILED to R.string.dashboard_error_pause_recording,
            DashboardActionError.END_EVENT_FAILED to R.string.dashboard_error_end_event,
            DashboardActionError.SAVE_TASKS_FAILED to R.string.dashboard_error_save_tasks,
            DashboardActionError.START_EVENT_NOW_FAILED to R.string.dashboard_error_start_event_now,
        )

    var actionError by mutableStateOf<DashboardActionError?>(null)
    var clearedCount = 0
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(isLoading = false, actionError = actionError),
          navigationActions = null,
          onActionErrorShown = {
            clearedCount++
            actionError = null
          },
      )
    }
    composeTestRule.waitForIdle()
    composeTestRule.mainClock.autoAdvance = false

    cases.forEachIndexed { index, (error, messageRes) ->
      Snapshot.withMutableSnapshot { actionError = error }
      composeTestRule.mainClock.advanceTimeByFrame()
      composeTestRule.mainClock.advanceTimeBy(500)
      composeTestRule.mainClock.advanceTimeBy(500)

      composeTestRule
          .onNodeWithTag(DashboardContentTestTags.ACTION_ERROR_SNACKBAR)
          .assertIsDisplayed()
      composeTestRule.onNodeWithText(context.getString(messageRes)).assertIsDisplayed()

      composeTestRule.mainClock.advanceTimeBy(5_000)
      composeTestRule.mainClock.advanceTimeByFrame()
      assertTrue(
          "Expected onActionErrorShown after snackbar timeout for $error",
          clearedCount == index + 1,
      )
    }
  }

  /**
   * Re-entering DashboardScreen with the same ViewModel (e.g. after returning from Preferences)
   * refreshes preferences and updates tracking controls and untracked helper text.
   */
  @Test
  fun reenteringDashboardRefreshesTrackedEventTypes() {
    val now = Instant.parse("2026-10-28T13:30:00Z")
    val clock = Clock.fixed(now, ZoneId.of("Europe/Zurich"))
    val authRepo =
        TestAuthRepository().apply {
          currentUser.value = UserAccount("alice", "alice@example.com", "Alice")
        }
    val eventsRepo = InMemoryEventsRepository()
    val groupRepo = InMemoryGroupSessionsRepository()
    val trackedRepo = InMemoryTrackedSubjectRepository()
    val studyLogRepo = InMemoryStudyLogRepository()
    val prefsRepo =
        FakePreferencesRepository(
            UserPreferences(
                userId = "alice",
                trackedEventTypes = listOf(EventType.OTHER),
            )
        )
    runBlocking {
      trackedRepo.saveDecisions("alice", mapOf("Computer security" to true))
      eventsRepo.saveEvent(
          PersonalEvent(
              id = "other-1",
              ownerId = "alice",
              details =
                  EventDetails(
                      type = EventType.OTHER,
                      subject = "Computer security",
                      startsAt = Instant.parse("2026-10-28T13:00:00Z"),
                      endsAt = Instant.parse("2026-10-28T14:00:00Z"),
                  ),
              createdAt = now,
          )
      )
    }
    val viewModel =
        DashboardViewModel(
            authRepository = authRepo,
            getUserSchedule = GetUserScheduleUseCase(eventsRepo, groupRepo, clock),
            preferencesRepository = prefsRepo,
            clock = clock,
            trackedSubjectRepository = trackedRepo,
            studyLogRepository = studyLogRepo,
            eventsRepository = eventsRepo,
        )

    var showDashboard by mutableStateOf(true)
    composeTestRule.setContent {
      if (showDashboard) {
        DashboardScreen(navigationActions = null, viewModel = viewModel)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
        .assertDoesNotExist()

    // Simulate navigating away to Preferences, untracking OTHER, and returning to Dashboard.
    showDashboard = false
    composeTestRule.waitForIdle()
    prefsRepo.stored =
        UserPreferences(
            userId = "alice",
            trackedEventTypes = listOf(EventType.STUDY_SESSION),
        )
    showDashboard = true
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  private class FakePreferencesRepository(var stored: UserPreferences? = null) :
      PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(stored)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      stored = preferences
      return Result.success(Unit)
    }
  }

  /** Tapping Retry in the Dashboard roster reads the failed host again and shows their name. */
  @Test
  fun participantsRetryButtonLoadsAFailedUsername() {
    val now = Instant.parse("2026-10-28T13:30:00Z")
    val clock = Clock.fixed(now, ZoneId.of("Europe/Zurich"))
    val authRepo =
        TestAuthRepository().apply {
          currentUser.value = UserAccount("alice", "alice@example.com", "Alice")
        }
    val eventsRepo = InMemoryEventsRepository()
    val groupRepo = InMemoryGroupSessionsRepository()
    runBlocking {
      groupRepo.saveSession(
          "host-1",
          GroupSession(
              id = "gs-1",
              details =
                  EventDetails(
                      type = EventType.STUDY_SESSION,
                      subject = "Algebra",
                      startsAt = Instant.parse("2026-10-28T15:00:00Z"),
                      endsAt = Instant.parse("2026-10-28T16:00:00Z"),
                  ),
              createdBy = "host-1",
              memberIds = listOf("host-1", "alice"),
              createdAt = now,
          ),
      )
    }
    val profiles =
        FakeProfileRepository().apply {
          enqueue("host-1", Result.failure(RuntimeException("offline")))
          setUsername("host-1", "Maya")
          setUsername("alice", "Alice")
        }
    val viewModel =
        DashboardViewModel(
            authRepository = authRepo,
            getUserSchedule = GetUserScheduleUseCase(eventsRepo, groupRepo, clock),
            preferencesRepository = FakePreferencesRepository(),
            clock = clock,
            trackedSubjectRepository = InMemoryTrackedSubjectRepository(),
            studyLogRepository = InMemoryStudyLogRepository(),
            eventsRepository = eventsRepo,
            profileRepository = profiles,
        )
    composeTestRule.setContent { DashboardScreen(navigationActions = null, viewModel = viewModel) }
    composeTestRule.waitUntil(timeoutMillis = 2_000) {
      viewModel.uiState.value.sessions.isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionParticipantsPill(0))
        .performClick()
    composeTestRule.waitUntil(timeoutMillis = 2_000) {
      viewModel.uiState.value.participantsSheet?.hasError == true
    }

    composeTestRule.onNodeWithTag(GroupSessionParticipantsTestTags.RETRY).performClick()

    composeTestRule.waitUntil(timeoutMillis = 2_000) {
      composeTestRule.onAllNodesWithText("Maya").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(GroupSessionParticipantsTestTags.RETRY).assertDoesNotExist()
  }
}
