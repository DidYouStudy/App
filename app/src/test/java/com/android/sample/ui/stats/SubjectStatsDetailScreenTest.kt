// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.stats

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.stats.SessionFocusStat
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.navigation.NavigationTestTags
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests of [SubjectStatsDetailContent] and of the screen wired to its ViewModel. */
@RunWith(AndroidJUnit4::class)
class SubjectStatsDetailScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val current = LocalDate.parse("2026-10-26")
  private val previous = LocalDate.parse("2026-10-19")
  private val weeks = listOf(current, previous, current.minusWeeks(2))
  private val perfect = session("perfect", 0, actualMinutes = 50, score = 100)
  private val half = session("half", 1, actualMinutes = 25, score = 50)

  @Test
  fun showsTheSubjectInTheTopBar() {
    setContent(state())

    composeTestRule.onNodeWithTag(NavigationTestTags.TOP_BAR_TITLE).assertTextEquals("Algebra")
  }

  @Test
  fun backButtonInvokesTheCallback() {
    var backClicks = 0
    setContent(state(), onBackClick = { backClicks++ })

    composeTestRule.onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON).performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun showsOneChipPerWeekWithTheSelectedOneHighlighted() {
    setContent(state())

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.weekChip(current)).assertIsSelected()
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.weekChip(previous))
        .assertIsNotSelected()
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.weekChip(current.minusWeeks(2)))
        .assertIsDisplayed()
  }

  @Test
  fun weekChipHasAnAccessibleDescription() {
    setContent(state())

    val range = context.getString(R.string.subject_stats_week_range, "26 Oct", "1 Nov")
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.weekChip(current))
        .assertContentDescriptionEquals(
            context.getString(R.string.subject_stats_week_chip_description, range)
        )
  }

  @Test
  fun tappingAWeekChipReportsItsMonday() {
    val selected = mutableListOf<LocalDate>()
    setContent(state(), onSelectWeek = { selected += it })

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.weekChip(previous)).performClick()

    assertEquals(listOf(previous), selected)
  }

  @Test
  fun showsOneRingPerSessionWithItsScoreAndFocus() {
    setContent(state(sessions = listOf(perfect, half)))

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("perfect"))
        .performScrollTo()
        .assertIsDisplayed()
        .assertContentDescriptionEquals(ringDescription(100, "Mon 26 Oct", 50))
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("half"))
        .performScrollTo()
        .assertContentDescriptionEquals(ringDescription(50, "Tue 27 Oct", 25))
  }

  @Test
  fun emptyWeekShowsAMessageAndNoRings() {
    setContent(state(sessions = emptyList()))

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.EMPTY_WEEK)
        .assertTextEquals(context.getString(R.string.subject_stats_empty_week))
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.SESSIONS).assertDoesNotExist()
  }

  @Test
  fun loadingShowsAnIndicatorInsteadOfRingsOrTheEmptyMessage() {
    setContent(state(isLoading = true))

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.OVERVIEW).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.EMPTY_WEEK).assertDoesNotExist()
    // The chips stay, so the user can pick another week while one loads.
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.WEEK_CHIPS).assertIsDisplayed()
  }

  @Test
  fun errorShowsRetryAndKeepsTheLastSessions() {
    var retries = 0
    setContent(
        state(sessions = listOf(perfect), error = SubjectStatsDetailError.LOAD_FAILED),
        onRetry = { retries++ },
    )

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.ERROR).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("perfect"))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.RETRY_BUTTON).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun signedOutShowsAMessageWithoutChips() {
    setContent(state(isSignedOut = true, isLoading = false))

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.SIGNED_OUT)
        .assertTextEquals(context.getString(R.string.subject_stats_signed_out))
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.WEEK_CHIPS).assertDoesNotExist()
  }

  @Test
  fun weeklyOverviewTotalsTheFocusOfTheWeek() {
    setContent(state(sessions = listOf(perfect, half)))

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.OVERVIEW_STUDIED)
        .performScrollTo()
        .assertTextEquals("1 h 15 min studied")
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.OVERVIEW_PLANNED)
        .assertTextEquals("1 h 40 min planned · 2 sessions")
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.OVERVIEW_PERCENT, useUnmergedTree = true)
        .assertTextEquals("75%")
  }

  @Test
  fun weeklyOverviewIsHiddenWithoutSessions() {
    setContent(state(sessions = emptyList()))

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.OVERVIEW).assertDoesNotExist()
  }

  @Test
  fun overviewPercentIsBoundedAndZeroWithoutPlan() {
    assertEquals(0, overviewPercent(Duration.ofMinutes(10), Duration.ZERO))
    assertEquals(50, overviewPercent(Duration.ofMinutes(25), Duration.ofMinutes(50)))
    assertEquals(100, overviewPercent(Duration.ofMinutes(90), Duration.ofMinutes(50)))
  }

  @Test
  fun sessionCardShowsTheStudentsFeedbackInsteadOfThePlaceholder() {
    setContent(
        state(sessions = listOf(perfect, half), feedback = mapOf("perfect" to "Great focus"))
    )

    composeTestRule
        .onNodeWithTag(
            SubjectStatsDetailTestTags.sessionFeedback("perfect"),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertTextEquals("Great focus")
    composeTestRule
        .onNodeWithTag(
            SubjectStatsDetailTestTags.sessionFeedback("half"),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertTextEquals(context.getString(R.string.subject_stats_feedback_placeholder))
  }

  @Test
  fun sessionCardShowsItsEventTypeAndAFeedbackPlaceholder() {
    setContent(state(sessions = listOf(perfect, half)))

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionCard("perfect"))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(
            SubjectStatsDetailTestTags.sessionFeedback("perfect"),
            useUnmergedTree = true,
        )
        .assertTextEquals(context.getString(R.string.subject_stats_feedback_placeholder))
    composeTestRule
        .onNodeWithTag(
            SubjectStatsDetailTestTags.sessionFeedback("half"),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertTextEquals(context.getString(R.string.subject_stats_feedback_placeholder))
    composeTestRule
        .onAllNodesWithText(context.getString(R.string.event_type_study_session))
        .onFirst()
        .assertIsDisplayed()
  }

  /** Each card is clickable and reports the id of its own session, not of another one. */
  @Test
  fun tappingASessionCardReportsItsEventId() {
    val clicked = mutableListOf<String>()
    setContent(state(sessions = listOf(perfect, half)), onEventClick = { clicked += it })

    listOf("half", "perfect").forEach {
      composeTestRule
          .onNodeWithTag(SubjectStatsDetailTestTags.sessionCard(it))
          .performScrollTo()
          .assertHasClickAction()
          .performClick()
    }

    assertEquals(listOf("half", "perfect"), clicked)
  }

  /** Tapping the summary row or the feedback text, not only the card's node, opens the event. */
  @Test
  fun tappingTheSummaryOrTheFeedbackOfACardReportsItsEventId() {
    val clicked = mutableListOf<String>()
    setContent(state(), onEventClick = { clicked += it })

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("perfect"))
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(
            SubjectStatsDetailTestTags.sessionFeedback("perfect"),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .performClick()

    assertEquals(listOf("perfect", "perfect"), clicked)
  }

  /** The stateful screen passes the tapped session on to its caller. */
  @Test
  fun screenForwardsTheTappedSessionToItsCaller() {
    val clock = Clock.fixed(Instant.parse("2026-10-28T12:00:00Z"), ZoneId.of("Europe/Zurich"))
    val auth = TestAuthRepository()
    auth.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val events = InMemoryEventsRepository()
    val logs = InMemoryStudyLogRepository()
    val subjects = InMemoryTrackedSubjectRepository()
    runBlocking {
      subjects.saveDecisions("alice", mapOf("Algebra" to true))
      saveRecorded(events, logs, "now", "2026-10-26T08:00:00Z")
    }
    val viewModel =
        SubjectStatsDetailViewModel(
            subject = "Algebra",
            authRepository = auth,
            preferencesRepository = NoPreferences,
            trackedSubjectRepository = subjects,
            studyLogRepository = logs,
            eventsRepository = events,
            clock = clock,
            minuteTicks = kotlinx.coroutines.flow.emptyFlow(),
        )
    val clicked = mutableListOf<String>()
    composeTestRule.setContent {
      SubjectStatsDetailScreen("Algebra", {}, viewModel, onEventClick = { clicked += it })
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionCard("now"))
        .performScrollTo()
        .performClick()

    assertEquals(listOf("now"), clicked)
  }

  @Test
  fun lightPreviewRenders() {
    composeTestRule.setContent { SubjectStatsDetailLightPreview() }

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.WEEK_CHIPS).assertIsDisplayed()
  }

  @Test
  fun darkPreviewRenders() {
    composeTestRule.setContent { SubjectStatsDetailDarkPreview() }

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.WEEK_CHIPS).assertIsDisplayed()
  }

  @Test
  fun screenLoadsSessionsAndSwitchesWeekThroughItsViewModel() {
    val clock = Clock.fixed(Instant.parse("2026-10-28T12:00:00Z"), ZoneId.of("Europe/Zurich"))
    val auth = TestAuthRepository()
    auth.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val events = InMemoryEventsRepository()
    val logs = InMemoryStudyLogRepository()
    val subjects = InMemoryTrackedSubjectRepository()
    runBlocking {
      subjects.saveDecisions("alice", mapOf("Algebra" to true))
      saveRecorded(events, logs, "now", "2026-10-26T08:00:00Z")
      saveRecorded(events, logs, "before", "2026-10-19T08:00:00Z")
    }
    val viewModel =
        SubjectStatsDetailViewModel(
            subject = "Algebra",
            authRepository = auth,
            preferencesRepository = NoPreferences,
            trackedSubjectRepository = subjects,
            studyLogRepository = logs,
            eventsRepository = events,
            clock = clock,
            minuteTicks = kotlinx.coroutines.flow.emptyFlow(),
        )
    composeTestRule.setContent { SubjectStatsDetailScreen("Algebra", {}, viewModel) }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("now")).assertIsDisplayed()

    composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.weekChip(previous)).performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("before"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(SubjectStatsDetailTestTags.sessionRing("now"))
        .assertDoesNotExist()
  }

  @Test
  fun screenCreatesItsViewModelFromTheSharedRepositories() {
    val auth = TestAuthRepository()
    AuthRepositoryProvider.setRepository(auth)
    PreferencesRepositoryProvider.setRepository(NoPreferences)
    EventsRepositoryProvider.setRepository(InMemoryEventsRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    try {
      composeTestRule.setContent { SubjectStatsDetailScreen(subject = "Algebra", onBackClick = {}) }
      composeTestRule.waitForIdle()

      // Nobody is signed in, so the screen reaches its signed-out state through the real wiring.
      composeTestRule.onNodeWithTag(SubjectStatsDetailTestTags.SIGNED_OUT).assertIsDisplayed()
    } finally {
      AuthRepositoryProvider.setRepository(null)
      PreferencesRepositoryProvider.setRepository(null)
      EventsRepositoryProvider.setRepository(null)
      StudyLogRepositoryProvider.setRepository(null)
      TrackedSubjectRepositoryProvider.setRepository(null)
    }
  }

  private fun setContent(
      state: SubjectStatsDetailUiState,
      onBackClick: () -> Unit = {},
      onSelectWeek: (LocalDate) -> Unit = {},
      onRetry: () -> Unit = {},
      onEventClick: (String) -> Unit = {},
  ) {
    composeTestRule.setContent {
      SubjectStatsDetailContent(
          uiState = state,
          onBackClick = onBackClick,
          onSelectWeek = onSelectWeek,
          onRetry = onRetry,
          zoneId = ZoneId.of("UTC"),
          onEventClick = onEventClick,
      )
    }
  }

  /**
   * The description of a ring with [percent] focus on [day] after [actualMinutes] of 50 minutes.
   */
  private fun ringDescription(percent: Int, day: String, actualMinutes: Int): String {
    val focus =
        context.getString(
            R.string.subject_stats_focus_of_planned,
            context.getString(R.string.dashboard_stat_duration_minutes, actualMinutes),
            context.getString(R.string.dashboard_stat_duration_minutes, 50),
        )
    return context.getString(R.string.subject_stats_ring_description, percent, day, focus)
  }

  private fun state(
      sessions: List<SessionFocusStat> = listOf(perfect),
      isLoading: Boolean = false,
      isSignedOut: Boolean = false,
      error: SubjectStatsDetailError? = null,
      feedback: Map<String, String> = emptyMap(),
  ) =
      SubjectStatsDetailUiState(
          subject = "Algebra",
          weeks = weeks,
          selectedWeek = current,
          sessions = sessions,
          sessionFeedback = feedback,
          isLoading = isLoading,
          isSignedOut = isSignedOut,
          error = error,
      )

  private fun session(id: String, offsetDays: Long, actualMinutes: Long, score: Int) =
      SessionFocusStat(
          eventId = id,
          subject = "Algebra",
          eventType = EventType.STUDY_SESSION,
          startsAt = Instant.parse("2026-10-26T08:00:00Z").plus(Duration.ofDays(offsetDays)),
          planned = Duration.ofHours(1),
          idealFocus = Duration.ofMinutes(50),
          actualFocus = Duration.ofMinutes(actualMinutes),
          focusScorePercent = score,
      )

  /** Saves a one hour Algebra session starting at [start] and records focus over all of it. */
  private suspend fun saveRecorded(
      events: InMemoryEventsRepository,
      logs: InMemoryStudyLogRepository,
      id: String,
      start: String,
  ) {
    val startsAt = Instant.parse(start)
    val event =
        PersonalEvent(
            id = id,
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = startsAt.plus(Duration.ofHours(1)),
                ),
            createdAt = startsAt,
        )
    events.saveEvent(event)
    val target =
        StudyLogTarget(
            eventId = id,
            eventType = event.details.type,
            subject = event.details.subject,
            plannedStart = event.details.startsAt,
            plannedEnd = event.details.endsAt,
        )
    logs.startInterval("alice", target, event.details.startsAt)
    logs.stopInterval("alice", id, event.details.endsAt)
  }

  /** Returns no saved preferences, so the documented defaults apply. */
  private object NoPreferences : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(null)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }
}
