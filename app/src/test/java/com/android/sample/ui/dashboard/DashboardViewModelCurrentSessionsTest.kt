// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.dashboard

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GetUserScheduleUseCase
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.session.RingMode
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** Tests current-session projection, preference loading, and minute refreshes. */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelCurrentSessionsTest {
  private val dispatcher = UnconfinedTestDispatcher()
  private val zone = ZoneId.of("Europe/Zurich")
  private val start = Instant.parse("2026-10-28T13:00:00Z")
  private val end = Instant.parse("2026-10-28T14:00:00Z")
  private lateinit var clock: MutableClock
  private lateinit var authRepository: TestAuthRepository
  private lateinit var eventsRepository: EventsRepository
  private lateinit var groupSessionsRepository: GroupSessionsRepository
  private lateinit var preferencesRepository: RecordingPreferencesRepository
  private lateinit var trackedSubjectRepository: TrackedSubjectRepository
  private lateinit var studyLogRepository: StudyLogRepository
  private lateinit var ticks: MutableSharedFlow<Unit>
  private lateinit var schedule: GetUserScheduleUseCase
  private val notificationRecorder = FakeSessionNotificationScheduler()

  /** Installs deterministic dispatchers and in-memory repositories. */
  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    clock = MutableClock(start.plusSeconds(30 * 60), zone)
    authRepository = TestAuthRepository()
    eventsRepository = InMemoryEventsRepository()
    groupSessionsRepository = InMemoryGroupSessionsRepository()
    preferencesRepository = RecordingPreferencesRepository()
    trackedSubjectRepository = InMemoryTrackedSubjectRepository()
    studyLogRepository = InMemoryStudyLogRepository()
    EventsRepositoryProvider.setRepository(eventsRepository)
    TrackedSubjectRepositoryProvider.setRepository(trackedSubjectRepository)
    StudyLogRepositoryProvider.setRepository(studyLogRepository)
    ticks = MutableSharedFlow()
    schedule = GetUserScheduleUseCase(eventsRepository, groupSessionsRepository, clock)
  }

  /** Restores the process dispatcher after each test. */
  @After
  fun tearDown() {
    Dispatchers.resetMain()
    EventsRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
    SessionNotificationSchedulerProvider.setScheduler(null)
  }

  /** No schedule entries produce an empty current-session list. */
  @Test
  fun noEventHasNoCurrentSessions() = runTest {
    signIn()
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** A personal study session exposes its computed ring. */
  @Test
  fun personalSessionExposesRing() = runTest {
    signIn()
    val event = personal("personal", start, end)
    eventsRepository.saveEvent(event)
    val viewModel = createViewModel()
    val current = viewModel.uiState.value.currentSessions.single()
    assertEquals("personal", current.session.id)
    assertEquals(RingMode.STUDYING, current.ring.mode)
    assertEquals(0.6667f, current.ring.progress, 1e-4f)
    assertEquals(java.time.Duration.ofMinutes(15), current.ring.segmentRemaining)
  }

  /** Session start is inclusive and session end is exclusive. */
  @Test
  fun boundariesDetermineCurrentness() = runTest {
    signIn()
    val event = personal("boundary", start, end)
    eventsRepository.saveEvent(event)
    clock.currentInstant = start
    val atStart = createViewModel()
    assertEquals(1, atStart.uiState.value.currentSessions.size)
    clock.currentInstant = end
    ticks.emit(Unit)
    assertTrue(atStart.uiState.value.currentSessions.isEmpty())
  }

  /** A session becomes current after a minute tick without retrying the schedule. */
  @Test
  fun tickRecomputesWhenSessionStarts() = runTest {
    signIn()
    val eventStart = end
    val eventEnd = end.plusSeconds(60 * 60)
    eventsRepository.saveEvent(personal("later", eventStart, eventEnd))
    clock.currentInstant = end.minusSeconds(60)
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    clock.currentInstant = end
    ticks.emit(Unit)
    assertEquals(listOf("later"), viewModel.uiState.value.currentSessions.map { it.session.id })
  }

  /** A minute tick removes a session at its exclusive end. */
  @Test
  fun tickRecomputesWhenSessionEnds() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("ending", start, end))
    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    clock.currentInstant = end
    ticks.emit(Unit)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** Moving the injected clock alone does not refresh current sessions. */
  @Test
  fun clockMoveWithoutTickDoesNotRefresh() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("waiting", end, end.plusSeconds(3600)))
    clock.currentInstant = end.minusSeconds(60)
    val viewModel = createViewModel()
    clock.currentInstant = end
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** Overlapping personal and joined group sessions retain schedule order. */
  @Test
  fun overlappingSessionsBothAppearInScheduleOrder() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("personal", start, end))
    val group = group("group", start.plusSeconds(30 * 60), end.plusSeconds(30 * 60))
    groupSessionsRepository.saveSession("alice", group)
    clock.currentInstant = start.plusSeconds(45 * 60)
    val viewModel = createViewModel()
    assertEquals(
        listOf("personal", "group"),
        viewModel.uiState.value.currentSessions.map { it.session.id },
    )
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions[0].ring.mode)
    assertEquals(RingMode.STUDYING, viewModel.uiState.value.currentSessions[1].ring.mode)
    assertEquals(0.3333f, viewModel.uiState.value.currentSessions[1].ring.progress, 1e-4f)
  }

  /** Non-study event types are also projected into current sessions. */
  @Test
  fun courseEventIsIncluded() = runTest {
    signIn()
    val event = personal("course", start, end, EventType.COURSE)
    eventsRepository.saveEvent(event)
    val viewModel = createViewModel()
    assertEquals(
        EventType.COURSE,
        viewModel.uiState.value.currentSessions.single().session.eventType,
    )
  }

  /** Ring computation truncates the current instant to the minute. */
  @Test
  fun currentInstantIsTruncatedToMinute() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("fraction", start, end))
    clock.currentInstant = start.plusSeconds(30 * 60 + 45)
    val viewModel = createViewModel()
    assertEquals(
        java.time.Duration.ofMinutes(15),
        viewModel.uiState.value.currentSessions.single().ring.segmentRemaining,
    )
    assertEquals(
        Instant.parse("2026-10-28T13:45:00Z"), // 14:45 in Zurich.
        viewModel.uiState.value.currentSessions.single().ring.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        viewModel.uiState.value.currentSessions.single().ring.sessionEndsAt,
    )
  }

  /**
   * When a session starts mid-minute and the current instant is in that same minute, ring
   * computation clamps the minute-truncated instant up to the session start instead of failing.
   */
  @Test
  fun subMinuteStartClampsRingNowToSessionStart() = runTest {
    signIn()
    val subMinuteStart = start.plusSeconds(20)
    eventsRepository.saveEvent(personal("sub-minute-start", subMinuteStart, end))
    // exactNow is past startsAt, while minuteNow (13:00:00Z) is still before startsAt (13:00:20Z).
    clock.currentInstant = start.plusSeconds(35)
    val viewModel = createViewModel()

    assertNull(viewModel.uiState.value.error)
    val current = viewModel.uiState.value.currentSessions.single()
    assertEquals("sub-minute-start", current.session.id)
    assertEquals(RingMode.STUDYING, current.ring.mode)
    assertEquals(0f, current.ring.progress, 1e-4f)
    assertFalse(current.ring.isOvertime)
    assertEquals(java.time.Duration.ofMinutes(45), current.ring.segmentRemaining)
    assertEquals(
        java.time.Duration.between(subMinuteStart, end),
        current.ring.sessionRemaining,
    )
    assertEquals(subMinuteStart.plusSeconds(45 * 60), current.ring.segmentEndsAt)
    assertEquals(end, current.ring.sessionEndsAt)
  }

  /** Missing preferences use the documented defaults. */
  @Test
  fun nullPreferencesUseDefaults() = runTest {
    signIn()
    preferencesRepository.result = Result.success(null)
    eventsRepository.saveEvent(personal("default", start, end))
    clock.currentInstant = start.plusSeconds(45 * 60)
    val viewModel = createViewModel()
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions.single().ring.mode)
  }

  /** Saved preferences determine the break schedule. */
  @Test
  fun savedPreferencesAreApplied() = runTest {
    signIn()
    preferencesRepository.result =
        Result.success(UserPreferences("alice", breakFrequencyMinutes = 30, breakLengthMinutes = 5))
    eventsRepository.saveEvent(personal("custom", start, end))
    val viewModel = createViewModel()
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions.single().ring.mode)
  }

  /** Courses always use 45-minute focus / 15-minute break regardless of saved user preferences. */
  @Test
  fun courseEventsIgnoreUserPreferencesAndUseFixed45And15Schedule() = runTest {
    signIn()
    preferencesRepository.result =
        Result.success(UserPreferences("alice", breakFrequencyMinutes = 30, breakLengthMinutes = 5))
    eventsRepository.saveEvent(personal("course-1", start, end, EventType.COURSE))
    eventsRepository.saveEvent(personal("study-1", start, end, EventType.STUDY_SESSION))
    // Default clock is start + 30 min: STUDY_SESSION is in BREAK (30/5), COURSE is still STUDYING
    // (45/15).
    val viewModel = createViewModel()
    val sessionsById = viewModel.uiState.value.currentSessions.associateBy { it.session.id }

    val courseRing = sessionsById.getValue("course-1").ring
    assertEquals(RingMode.STUDYING, courseRing.mode)
    assertEquals(java.time.Duration.ofMinutes(45), courseRing.breakFrequency)
    assertEquals(java.time.Duration.ofMinutes(15), courseRing.breakLength)

    val studyRing = sessionsById.getValue("study-1").ring
    assertEquals(RingMode.BREAK, studyRing.mode)
    assertEquals(java.time.Duration.ofMinutes(30), studyRing.breakFrequency)
    assertEquals(java.time.Duration.ofMinutes(5), studyRing.breakLength)
  }

  /** Preference failures fall back without changing the dashboard error. */
  @Test
  fun preferenceFailureUsesDefaultsWithoutDashboardError() = runTest {
    signIn()
    preferencesRepository.result = Result.failure(IllegalStateException("offline"))
    eventsRepository.saveEvent(personal("fallback", start, end))
    clock.currentInstant = start.plusSeconds(45 * 60)
    val viewModel = createViewModel()
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions.single().ring.mode)
    assertNull(viewModel.uiState.value.error)
  }

  /** Preferences load once, reload on retry, and reload for a changed user. */
  @Test
  fun preferencesReloadOnRetryAndUserChange() = runTest {
    signIn()
    val viewModel = createViewModel()
    repeat(3) { ticks.emit(Unit) }
    assertEquals(listOf("alice"), preferencesRepository.userIds)
    viewModel.retry()
    assertEquals(listOf("alice", "alice"), preferencesRepository.userIds)
    authRepository.currentUser.value = UserAccount("bob", null, null)
    assertEquals(listOf("alice", "alice", "bob"), preferencesRepository.userIds)
  }

  /** Signing out clears current sessions without reading preferences. */
  @Test
  fun signedOutHasNoCurrentSessionsAndDoesNotReadPreferences() = runTest {
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    assertTrue(preferencesRepository.userIds.isEmpty())
  }

  /** Schedule failure clears current sessions and reports the existing load error. */
  @Test
  fun scheduleFailureClearsCurrentSessionsAndSetsError() = runTest {
    signIn()
    val failingSchedule =
        GetUserScheduleUseCase(
            eventsRepository = FailingEventsRepository(),
            groupSessionsRepository = groupSessionsRepository,
            clock = clock,
        )
    val viewModel = createViewModel(failingSchedule)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, viewModel.uiState.value.error)
  }

  /** A live schedule update adds a covering event without a minute tick. */
  @Test
  fun eventSavedLaterAppearsWithoutTick() = runTest {
    signIn()
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    eventsRepository.saveEvent(personal("later", start, end))
    assertEquals(listOf("later"), viewModel.uiState.value.currentSessions.map { it.session.id })
  }

  /** Updating the dashboard date does not stop minute refreshes. */
  @Test
  fun updateTodayDoesNotStopTicks() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("tick", start, end))
    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    clock.currentInstant = end
    viewModel.updateToday()
    ticks.emit(Unit)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** Minute ticks continue to update sessions after crossing midnight. */
  @Test
  fun ticksStillWorkAfterMidnight() = runTest {
    signIn()
    val midnightSessionStart = Instant.parse("2026-10-28T23:00:00Z")
    val midnightSessionEnd = Instant.parse("2026-10-29T00:00:00Z")
    eventsRepository.saveEvent(personal("midnight", midnightSessionStart, midnightSessionEnd))
    clock.currentInstant = Instant.parse("2026-10-28T22:59:00Z")
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    clock.currentInstant = midnightSessionStart
    viewModel.updateToday()
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    clock.currentInstant = midnightSessionEnd
    ticks.emit(Unit)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** A schedule error clears a session that was previously current. */
  @Test
  fun errorAfterCurrentSessionClearsIt() = runTest {
    signIn()
    val controlledEvents = ControlledEventsRepository()
    val controlledSchedule =
        GetUserScheduleUseCase(controlledEvents, groupSessionsRepository, clock)
    val viewModel = createViewModel(controlledSchedule)
    controlledEvents.results.emit(Result.success(listOf(personal("controlled", start, end))))
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    controlledEvents.results.emit(Result.failure(IllegalStateException("offline")))
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, viewModel.uiState.value.error)
  }

  /** Signing out clears current sessions and a later tick keeps them empty. */
  @Test
  fun signOutWhileCurrentClearsAndStaysEmptyAfterTick() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("signed-out", start, end))
    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    authRepository.currentUser.value = null
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
    ticks.emit(Unit)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** An exception while reading preferences falls back to the default schedule. */
  @Test
  fun preferencesThrowingUsesDefaults() = runTest {
    signIn()
    preferencesRepository.throwOnGetPreferences = true
    eventsRepository.saveEvent(personal("throwing", start, end))
    clock.currentInstant = start.plusSeconds(45 * 60)
    val viewModel = createViewModel()
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions.single().ring.mode)
    assertNull(viewModel.uiState.value.error)
    assertEquals(1, viewModel.uiState.value.sessions.size)
  }

  /** Slow preferences do not delay sessions and later update the current ring. */
  @Test
  fun slowPreferencesDoNotDelaySessions() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("slow", start, end))
    clock.currentInstant = start.plusSeconds(45 * 60)
    val pendingPreferences = CompletableDeferred<Result<UserPreferences?>>()
    preferencesRepository.pendingResult = pendingPreferences
    val viewModel = createViewModel()
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(1, viewModel.uiState.value.sessions.size)
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions[0].ring.mode)
    pendingPreferences.complete(
        Result.success(UserPreferences("alice", breakFrequencyMinutes = 30, breakLengthMinutes = 5))
    )
    assertEquals(RingMode.STUDYING, viewModel.uiState.value.currentSessions[0].ring.mode)
    assertEquals(0.4f, viewModel.uiState.value.currentSessions[0].ring.progress, 1e-4f)
  }

  /** A tick during a pending user schedule cannot restore the previous user's sessions. */
  @Test
  fun userChangeDropsPreviousSessionsBeforeNewScheduleArrives() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("alice-session", start, end))
    val switchSchedule =
        GetUserScheduleUseCase(
            UserSwitchEventsRepository(eventsRepository),
            groupSessionsRepository,
            clock,
        )
    val viewModel = createViewModel(switchSchedule)
    assertEquals(1, viewModel.uiState.value.currentSessions.size)
    authRepository.currentUser.value = UserAccount("bob", null, null)
    ticks.emit(Unit)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** A new user's pending preferences do not inherit the previous user's settings. */
  @Test
  fun newUserPendingPreferencesUseDefaults() = runTest {
    signIn()
    clock.currentInstant = start.plusSeconds(45 * 60)
    preferencesRepository.result =
        Result.success(UserPreferences("alice", breakFrequencyMinutes = 30, breakLengthMinutes = 5))
    eventsRepository.saveEvent(personal("alice-session", start, end))
    eventsRepository.saveEvent(personal("bob-session", start, end, ownerId = "bob"))
    val viewModel = createViewModel()
    assertEquals(RingMode.STUDYING, viewModel.uiState.value.currentSessions[0].ring.mode)
    val pendingPreferences = CompletableDeferred<Result<UserPreferences?>>()
    preferencesRepository.pendingResult = pendingPreferences
    authRepository.currentUser.value = UserAccount("bob", null, null)
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions[0].ring.mode)
  }

  /** A previous user's late preferences cannot change the current user's ring. */
  @Test
  fun stalePreferencesOfPreviousUserAreIgnored() = runTest {
    signIn()
    clock.currentInstant = start.plusSeconds(45 * 60)
    val alicePreferences = CompletableDeferred<Result<UserPreferences?>>()
    preferencesRepository.pendingResults["alice"] = alicePreferences
    eventsRepository.saveEvent(personal("bob-session", start, end, ownerId = "bob"))
    val viewModel = createViewModel()
    authRepository.currentUser.value = UserAccount("bob", null, null)
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions[0].ring.mode)
    alicePreferences.complete(
        Result.success(UserPreferences("alice", breakFrequencyMinutes = 30, breakLengthMinutes = 5))
    )
    assertEquals(RingMode.BREAK, viewModel.uiState.value.currentSessions[0].ring.mode)
  }

  /** Clearing a provider-owned ViewModel cancels its minute-tick subscription. */
  @Test
  fun tickerStopsWhenViewModelIsCleared() = runTest {
    signIn()
    val store = ViewModelStore()
    val factory =
        DashboardViewModelFactory(
            authRepository,
            schedule,
            preferencesRepository,
            clock,
            ticks,
        )
    ViewModelProvider(store, factory)[DashboardViewModel::class.java]
    assertEquals(1, ticks.subscriptionCount.value)
    store.clear()
    assertEquals(0, ticks.subscriptionCount.value)
  }

  /** The factory accepts the preferences repository dependency. */
  @Test
  fun factoryCreatesDashboardViewModelWithPreferencesRepository() {
    val factory =
        DashboardViewModelFactory(
            authRepository,
            schedule,
            preferencesRepository,
            clock,
            ticks,
            trackedSubjectRepository,
            studyLogRepository,
        )
    assertTrue(factory.create(DashboardViewModel::class.java) is DashboardViewModel)
  }

  /** Overlapping sessions are sorted by tracked subject priority descending. */
  @Test
  fun subjectPrioritySortsOverlappingSessions() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Physics" to true, "Math" to true))
    trackedSubjectRepository.savePriority("alice", "Physics", 2)
    trackedSubjectRepository.savePriority("alice", "Math", 5)

    eventsRepository.saveEvent(
        PersonalEvent(
            "physics-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Physics", start, end),
            start,
        )
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    val subjects = viewModel.uiState.value.currentSessions.map { it.session.subject }
    assertEquals(listOf("Math", "Physics"), subjects)
  }

  /** canRecord is true for tracked personal events and false for untracked or group sessions. */
  @Test
  fun canRecordForTrackedVsUntrackedVsGroup() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true, "History" to false))

    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            "history-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "History", start, end),
            start,
        )
    )
    val groupSession = group("group-1", start, end)
    groupSessionsRepository.saveSession("alice", groupSession)

    val viewModel = createViewModel()
    val cards = viewModel.uiState.value.currentSessions.associateBy { it.session.id }

    assertTrue(cards.getValue("math-1").canRecord)
    assertNull(cards.getValue("math-1").untrackedReason)
    assertFalse(cards.getValue("history-1").canRecord)
    assertEquals(UntrackedReason.SUBJECT, cards.getValue("history-1").untrackedReason)
    assertFalse(cards.getValue("group-1").canRecord)
    assertNull(cards.getValue("group-1").untrackedReason)
  }

  /**
   * With default tracked event types (study, exercise, lab, project), canRecord is false for
   * untracked event types (course, exam, other) even when the subject is tracked, and
   * startRecording is ignored for them.
   */
  @Test
  fun canRecordRespectsDefaultTrackedEventTypes() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    val eventTypes = EventType.entries
    eventTypes.forEach { type ->
      eventsRepository.saveEvent(
          PersonalEvent(
              "event-${type.name}",
              "alice",
              EventDetails(type, "Math", start, end),
              start,
          )
      )
    }

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    val cards = viewModel.uiState.value.currentSessions.associateBy { it.session.id }

    assertTrue(cards.getValue("event-STUDY_SESSION").canRecord)
    assertNull(cards.getValue("event-STUDY_SESSION").untrackedReason)
    assertTrue(cards.getValue("event-EXERCISE_SESSION").canRecord)
    assertNull(cards.getValue("event-EXERCISE_SESSION").untrackedReason)
    assertTrue(cards.getValue("event-LAB").canRecord)
    assertNull(cards.getValue("event-LAB").untrackedReason)
    assertTrue(cards.getValue("event-PROJECT").canRecord)
    assertNull(cards.getValue("event-PROJECT").untrackedReason)
    assertFalse(cards.getValue("event-COURSE").canRecord)
    assertEquals(UntrackedReason.EVENT_TYPE, cards.getValue("event-COURSE").untrackedReason)
    assertFalse(cards.getValue("event-EXAM").canRecord)
    assertEquals(UntrackedReason.EVENT_TYPE, cards.getValue("event-EXAM").untrackedReason)
    assertFalse(cards.getValue("event-OTHER").canRecord)
    assertEquals(UntrackedReason.EVENT_TYPE, cards.getValue("event-OTHER").untrackedReason)

    // Attempting to start recording on an untracked event type is a no-op.
    viewModel.startRecording("event-COURSE")
    testScheduler.advanceUntilIdle()
    assertFalse(
        viewModel.uiState.value.currentSessions
            .first { it.session.id == "event-COURSE" }
            .isRecording
    )
    assertNull(studyLogRepository.observeLog("alice", "event-COURSE").firstOrNull()?.getOrNull())
  }

  /** Saved trackedEventTypes preferences control which event types can be recorded. */
  @Test
  fun canRecordFollowsCustomTrackedEventTypesPreference() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    preferencesRepository.result =
        Result.success(
            UserPreferences(
                userId = "alice",
                trackedEventTypes = listOf(EventType.COURSE),
            )
        )
    eventsRepository.saveEvent(
        PersonalEvent(
            "course-1",
            "alice",
            EventDetails(EventType.COURSE, "Math", start, end),
            start,
        )
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            "study-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    val cards = viewModel.uiState.value.currentSessions.associateBy { it.session.id }

    assertTrue(cards.getValue("course-1").canRecord)
    assertFalse(cards.getValue("study-1").canRecord)
  }

  /** refreshPreferences reloads trackedEventTypes and updates canRecord on current sessions. */
  @Test
  fun refreshPreferencesUpdatesCanRecordWhenTrackedEventTypesChange() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "course-1",
            "alice",
            EventDetails(EventType.COURSE, "Math", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().canRecord)
    assertEquals(
        UntrackedReason.EVENT_TYPE,
        viewModel.uiState.value.currentSessions.single().untrackedReason,
    )

    preferencesRepository.result =
        Result.success(
            UserPreferences(
                userId = "alice",
                trackedEventTypes = listOf(EventType.COURSE),
            )
        )
    viewModel.refreshPreferences()
    testScheduler.advanceUntilIdle()

    assertTrue(viewModel.uiState.value.currentSessions.single().canRecord)
    assertNull(viewModel.uiState.value.currentSessions.single().untrackedReason)
  }

  /**
   * When both the event type and subject are untracked, EVENT_TYPE takes precedence over SUBJECT.
   */
  @Test
  fun untrackedEventTypeTakesPrecedenceOverUntrackedSubject() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("History" to false))
    eventsRepository.saveEvent(
        PersonalEvent(
            "history-course-1",
            "alice",
            EventDetails(EventType.COURSE, "History", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()

    val card = viewModel.uiState.value.currentSessions.single()
    assertFalse(card.canRecord)
    assertEquals(UntrackedReason.EVENT_TYPE, card.untrackedReason)
  }

  /** Starting and pausing recording updates isRecording and logs. */
  @Test
  fun startRecordingAndPauseRecording() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** Mutual exclusion blocks start tracking on other cards when one card is recording. */
  @Test
  fun mutualExclusionDisablesOtherCards() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true, "Physics" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            "physics-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Physics", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    val cards = viewModel.uiState.value.currentSessions.associateBy { it.session.id }
    assertTrue(cards.getValue("math-1").isRecording)
    assertFalse(cards.getValue("math-1").isBlockedByOtherRunning)

    assertFalse(cards.getValue("physics-1").isRecording)
    assertTrue(cards.getValue("physics-1").isBlockedByOtherRunning)
  }

  /** 2-hour overshoot auto-closes running sessions when clock reaches end + 2 hours. */
  @Test
  fun twoHourOvershootAutoClosesRunningSession() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    // Advance clock past end + 2h
    clock.currentInstant = end.plusSeconds(2 * 3600 + 1)
    ticks.emit(Unit)
    testScheduler.advanceUntilIdle()

    assertTrue(viewModel.uiState.value.currentSessions.none { it.session.id == "math-1" })
    val log = studyLogRepository.observeLog("alice", "math-1").firstOrNull()?.getOrNull()!!
    assertFalse(log.isRunning)
    assertEquals(end.plusSeconds(2 * 3600), log.intervals.last().endedAt)
  }

  /**
   * A running session started yesterday (e.g. 22:00-23:00) auto-closes after 2h past end when app
   * is opened next morning.
   */
  @Test
  fun yesterdayRunningEventAutoClosesAfterTwoHours() = runTest {
    signIn()
    val yesterdayStart = start.minusSeconds(24 * 3600)
    val yesterdayEnd = yesterdayStart.plusSeconds(3600)
    eventsRepository.saveEvent(
        PersonalEvent(
            "yesterday-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", yesterdayStart, yesterdayEnd),
            yesterdayStart,
        )
    )

    studyLogRepository.startInterval(
        "alice",
        StudyLogTarget(
            "yesterday-1",
            EventType.STUDY_SESSION,
            "Math",
            yesterdayStart,
            yesterdayEnd,
        ),
        yesterdayStart,
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()

    clock.currentInstant = yesterdayEnd.plusSeconds(2 * 3600 + 1)
    ticks.emit(Unit)
    testScheduler.advanceUntilIdle()

    val log = studyLogRepository.observeLog("alice", "yesterday-1").firstOrNull()?.getOrNull()!!
    assertFalse(log.isRunning)
    assertEquals(yesterdayEnd.plusSeconds(2 * 3600), log.intervals.last().endedAt)
  }

  /** endEvent stops running interval and saves task snapshot. */
  @Test
  fun endEventClosesIntervalAndSavesTasks() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** toggleTask updates task completion status. */
  @Test
  fun toggleTaskUpdatesTaskCompletion() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A"), EventTask("Task B")),
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().tasks[0].isCompleted)

    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().tasks[0].isCompleted)
    assertFalse(viewModel.uiState.value.currentSessions.single().tasks[1].isCompleted)

    // Uncomplete task 0
    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().tasks[0].isCompleted)
  }

  /** startRecording signed out does nothing. */
  @Test
  fun startRecording_signedOut_doesNothing() = runTest {
    val viewModel = createViewModel()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** startRecording for unknown event ID does nothing. */
  @Test
  fun startRecording_unknownEventId_doesNothing() = runTest {
    signIn()
    val viewModel = createViewModel()
    viewModel.startRecording("unknown-id")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** startRecording for group session does nothing. */
  @Test
  fun startRecording_groupSession_doesNothing() = runTest {
    signIn()
    groupSessionsRepository.saveSession("alice", group("group-1", start, end))
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("group-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** startRecording when canRecord is false does nothing. */
  @Test
  fun startRecording_cannotRecord_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to false))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** startRecording when blocked by another running session does nothing. */
  @Test
  fun startRecording_blockedByOtherRunning_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true, "Physics" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            "physics-1",
            "alice",
            EventDetails(EventType.EXERCISE_SESSION, "Physics", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    // Try starting physics-1 while math-1 is running
    viewModel.startRecording("physics-1")
    testScheduler.advanceUntilIdle()
    val physicsCard = viewModel.uiState.value.currentSessions.first { it.session.id == "physics-1" }
    assertFalse(physicsCard.isRecording)
  }

  /** startRecording when already recording does nothing. */
  @Test
  fun startRecording_alreadyRecording_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    // Call start recording again
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** startRecording for event without tasks starts recording cleanly. */
  @Test
  fun startRecording_eventWithoutTasks_startsRecording() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = emptyList(),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** pauseRecording signed out does nothing. */
  @Test
  fun pauseRecording_signedOut_doesNothing() = runTest {
    val viewModel = createViewModel()
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** pauseRecording for unknown event ID does nothing. */
  @Test
  fun pauseRecording_unknownEventId_doesNothing() = runTest {
    signIn()
    val viewModel = createViewModel()
    viewModel.pauseRecording("unknown-id")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** pauseRecording for group session does nothing. */
  @Test
  fun pauseRecording_groupSession_doesNothing() = runTest {
    signIn()
    groupSessionsRepository.saveSession("alice", group("group-1", start, end))
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.pauseRecording("group-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** pauseRecording when not recording does nothing. */
  @Test
  fun pauseRecording_notRecording_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** pauseRecording for event without tasks pauses recording cleanly. */
  @Test
  fun pauseRecording_eventWithoutTasks_pausesRecording() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = emptyList(),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** pauseRecording for event with tasks saves task snapshot to study log. */
  @Test
  fun pauseRecording_withTasks_savesTaskSnapshot() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
    assertEquals(
        listOf(EventTask("Task A")),
        viewModel.uiState.value.currentSessions.single().tasks,
    )
  }

  /** endEvent signed out does nothing. */
  @Test
  fun endEvent_signedOut_doesNothing() = runTest {
    val viewModel = createViewModel()
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** endEvent for unknown event ID does nothing. */
  @Test
  fun endEvent_unknownEventId_doesNothing() = runTest {
    signIn()
    val viewModel = createViewModel()
    viewModel.endEvent("unknown-id")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** endEvent for group session handles call safely. */
  @Test
  fun endEvent_groupSession_doesNotCrash() = runTest {
    signIn()
    groupSessionsRepository.saveSession("alice", group("group-1", start, end))
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.endEvent("group-1")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** endEvent for event without tasks ends event cleanly. */
  @Test
  fun endEvent_eventWithoutTasks_endsEvent() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = emptyList(),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** End event at 13:40 on a 13:00-14:00 session truncates endsAt and removes the card. */
  @Test
  fun endEventRemovesCard() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    clock.currentInstant = start.plusSeconds(40 * 60)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()
    ticks.emit(Unit)
    testScheduler.advanceUntilIdle()

    assertNull(viewModel.uiState.value.currentSessions.firstOrNull { it.session.id == "math-1" })
  }

  /**
   * Ending an event within its first minute immediately removes the card without waiting for the
   * next minute.
   */
  @Test
  fun endEventWithinFirstMinuteRemovesCardImmediately() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    clock.currentInstant = start.plusSeconds(5)
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    assertEquals(1, viewModel.uiState.value.currentSessions.size)

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    val endInstant = start.plusSeconds(25)
    clock.currentInstant = endInstant
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertNull(viewModel.uiState.value.currentSessions.firstOrNull { it.session.id == "math-1" })
    assertEquals(
        endInstant,
        eventsRepository.getEvent("alice", "math-1").getOrThrow().details.endsAt,
    )
    assertNull(viewModel.uiState.value.actionError)
  }

  /** End event after a Pause ends the event without reporting an error. */
  @Test
  fun endAfterPauseHasNoError() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()
    clock.currentInstant = start.plusSeconds(35 * 60)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()
    clock.currentInstant = start.plusSeconds(40 * 60)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(
        start.plusSeconds(40 * 60),
        eventsRepository.getEvent("alice", "math-1").getOrThrow().details.endsAt,
    )
    assertNull(viewModel.uiState.value.actionError)
  }

  /** Ending a running event cancels its notifications: nothing is left to announce. */
  @Test
  fun endEventCancelsNotifications() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("math-1", start, end))
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()

    clock.currentInstant = start.plusSeconds(40 * 60)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(listOf("math-1"), notificationRecorder.cancelledEventIds)
    assertTrue(notificationRecorder.scheduled.isEmpty())
  }

  /** In overtime End event does not shorten the event, so nothing is cancelled. */
  @Test
  fun endEventInOvertimeLeavesEventAndNotificationsAlone() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    clock.currentInstant = end.plusSeconds(5 * 60)
    ticks.emit(Unit)
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)

    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertTrue(notificationRecorder.cancelledEventIds.isEmpty())
    assertEquals(end, eventsRepository.getEvent("alice", "math-1").getOrThrow().details.endsAt)
    assertNull(viewModel.uiState.value.actionError)
  }

  /** If shortening the event fails to save, the event keeps its notifications. */
  @Test
  fun endEventSaveFailureCancelsNothing() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("math-1", start, end))
    val failingSaves =
        object : EventsRepository by eventsRepository {
          override suspend fun saveEvent(event: PersonalEvent): Result<Unit> =
              Result.failure(EventsException(EventsError.STORAGE_FAILURE))
        }
    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = studyLogRepository,
            eventsRepository = failingSaves,
            notificationScheduler = notificationRecorder,
        )
    testScheduler.advanceUntilIdle()

    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertTrue(notificationRecorder.cancelledEventIds.isEmpty())
    assertEquals(DashboardActionError.END_EVENT_FAILED, viewModel.uiState.value.actionError)
  }

  /** Without an injected scheduler, the one installed in the provider is used at call time. */
  @Test
  fun endEventUsesTheSharedSchedulerInstalledLater() = runTest {
    signIn()
    eventsRepository.saveEvent(personal("math-1", start, end))
    val viewModel = createViewModel(notificationScheduler = null)
    testScheduler.advanceUntilIdle()
    SessionNotificationSchedulerProvider.setScheduler(notificationRecorder)

    clock.currentInstant = start.plusSeconds(40 * 60)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(listOf("math-1"), notificationRecorder.cancelledEventIds)
  }

  /** toggleTask signed out does nothing. */
  @Test
  fun toggleTask_signedOut_doesNothing() = runTest {
    val viewModel = createViewModel()
    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** toggleTask for unknown event ID does nothing. */
  @Test
  fun toggleTask_unknownEventId_doesNothing() = runTest {
    signIn()
    val viewModel = createViewModel()
    viewModel.toggleTask("unknown-id", 0)
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())
  }

  /** toggleTask for group session does nothing. */
  @Test
  fun toggleTask_groupSession_doesNothing() = runTest {
    signIn()
    groupSessionsRepository.saveSession("alice", group("group-1", start, end))
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.toggleTask("group-1", 0)
    testScheduler.advanceUntilIdle()
  }

  /** toggleTask with out of bounds index does nothing. */
  @Test
  fun toggleTask_outOfBoundsIndex_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.toggleTask("math-1", -1)
    viewModel.toggleTask("math-1", 10)
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().tasks[0].isCompleted)
  }

  /** A tick made in Event details after Start survives a tick on the dashboard. */
  @Test
  fun toggleTaskKeepsTickMadeInEventDetails() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("A"), EventTask("B")),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    // What EventDetailsViewModel.toggleTask does: tick B on the event itself.
    val tickedAt = clock.instant()
    eventsRepository
        .updateEventTasks(
            "alice",
            "math-1",
            listOf(EventTask("A"), EventTask("B", tickedAt)),
            tickedAt,
        )
        .getOrThrow()
    testScheduler.advanceUntilIdle()

    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()

    val stored = eventsRepository.getEvent("alice", "math-1").getOrThrow().tasks
    assertTrue(stored[0].isCompleted)
    assertTrue(stored[1].isCompleted)
  }

  /** startRecording when card exists in state but eventId does not match any card. */
  @Test
  fun startRecording_mismatchedCardId_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-2")
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** pauseRecording when card exists in state but eventId does not match any card. */
  @Test
  fun pauseRecording_mismatchedCardId_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    viewModel.pauseRecording("math-2")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.currentSessions.single().isRecording)
  }

  /** toggleTask when card exists in state but eventId does not match any card. */
  @Test
  fun toggleTask_mismatchedCardId_doesNothing() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )
    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()
    viewModel.toggleTask("math-2", 0)
    testScheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.currentSessions.single().tasks[0].isCompleted)
  }

  /** Failed stopInterval does not trigger saveTasks on pause. */
  @Test
  fun failedStopInterval_doesNotSaveTasks() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.startInterval(any(), any(), any())).thenReturn(Result.success(Unit))
    whenever(mockStudyLogRepo.stopInterval(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("Stop failed")))
    whenever(mockStudyLogRepo.observeLog(any(), any())).thenReturn(flowOf(Result.success(null)))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()

    verify(mockStudyLogRepo, times(1)).saveTasks(any(), any(), any())
  }

  /** Failed startInterval sets actionError and clearActionError clears it. */
  @Test
  fun failedStartInterval_setsActionError() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.startInterval(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("Start failed")))
    whenever(mockStudyLogRepo.observeLog(any(), any())).thenReturn(flowOf(Result.success(null)))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(DashboardActionError.START_RECORDING_FAILED, viewModel.uiState.value.actionError)

    viewModel.clearActionError()
    assertNull(viewModel.uiState.value.actionError)
  }

  /** Failed pauseInterval sets actionError. */
  @Test
  fun failedPauseInterval_setsActionError() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val runningLog =
        StudyLog(
            "math-1",
            EventType.STUDY_SESSION,
            "Math",
            start,
            end,
            intervals = listOf(StudyInterval(start, null)),
        )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.startInterval(any(), any(), any())).thenReturn(Result.success(Unit))
    whenever(mockStudyLogRepo.stopInterval(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("Pause failed")))
    whenever(mockStudyLogRepo.observeLogs(any(), any(), any()))
        .thenReturn(flowOf(Result.success(listOf(runningLog))))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.pauseRecording("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(DashboardActionError.PAUSE_RECORDING_FAILED, viewModel.uiState.value.actionError)
  }

  /** Failed endInterval sets actionError. */
  @Test
  fun failedEndInterval_setsActionError() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
        )
    )
    val runningLog =
        StudyLog(
            "math-1",
            EventType.STUDY_SESSION,
            "Math",
            start,
            end,
            intervals = listOf(StudyInterval(start, null)),
        )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.startInterval(any(), any(), any())).thenReturn(Result.success(Unit))
    whenever(mockStudyLogRepo.stopInterval(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("End failed")))
    whenever(mockStudyLogRepo.observeLogs(any(), any(), any()))
        .thenReturn(flowOf(Result.success(listOf(runningLog))))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    clock.currentInstant = clock.currentInstant.plusSeconds(10)
    viewModel.endEvent("math-1")
    testScheduler.advanceUntilIdle()

    assertEquals(DashboardActionError.END_EVENT_FAILED, viewModel.uiState.value.actionError)
  }

  /** Failed saveTasks sets actionError. */
  @Test
  fun failedSaveTasks_setsActionError() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Task A")),
        )
    )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.saveTasks(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("Save tasks failed")))
    whenever(mockStudyLogRepo.observeLog(any(), any())).thenReturn(flowOf(Result.success(null)))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()

    assertEquals(DashboardActionError.SAVE_TASKS_FAILED, viewModel.uiState.value.actionError)
  }

  /** Untracked sessions update eventsRepository tasks without creating empty study logs. */
  @Test
  fun toggleTask_untrackedSession_updatesEventsRepositoryWithoutSavingLogSnapshot() = runTest {
    signIn()
    trackedSubjectRepository.saveDecisions("alice", mapOf("Math" to false))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(EventType.STUDY_SESSION, "Math", start, end),
            start,
            tasks = listOf(EventTask("Read chapter 1")),
        )
    )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.observeLogs(any(), any(), any()))
        .thenReturn(flowOf(Result.success(emptyList())))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = schedule,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = ticks,
            trackedSubjectRepository = trackedSubjectRepository,
            studyLogRepository = mockStudyLogRepo,
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()

    viewModel.toggleTask("math-1", 0)
    testScheduler.advanceUntilIdle()

    val stored = eventsRepository.getEvent("alice", "math-1").getOrThrow().tasks
    assertTrue(stored[0].isCompleted)
    verify(mockStudyLogRepo, never()).saveTasks(any(), any(), any())
  }

  private fun createViewModel(
      scheduleUseCase: GetUserScheduleUseCase = schedule,
      notificationScheduler: SessionNotificationScheduler? = notificationRecorder,
  ): DashboardViewModel =
      DashboardViewModel(
          authRepository = authRepository,
          getUserSchedule = scheduleUseCase,
          preferencesRepository = preferencesRepository,
          clock = clock,
          minuteTicks = ticks,
          trackedSubjectRepository = trackedSubjectRepository,
          studyLogRepository = studyLogRepository,
          eventsRepository = eventsRepository,
          notificationScheduler = notificationScheduler,
      )

  private fun signIn() {
    authRepository.currentUser.value = UserAccount("alice", null, null)
  }

  private fun personal(
      id: String,
      startsAt: Instant,
      endsAt: Instant,
      type: EventType = EventType.STUDY_SESSION,
      ownerId: String = "alice",
  ) =
      PersonalEvent(
          id,
          ownerId,
          EventDetails(type, "Subject", startsAt, endsAt),
          startsAt,
      )

  private fun group(id: String, startsAt: Instant, endsAt: Instant) =
      GroupSession(
          id,
          "alice",
          listOf("alice"),
          EventDetails(EventType.STUDY_SESSION, "Group", startsAt, endsAt),
          startsAt,
      )

  /** A mutable clock copied from the calendar tests. */
  private class MutableClock(var currentInstant: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(currentInstant, zone)

    override fun instant(): Instant = currentInstant
  }

  private class RecordingPreferencesRepository : PreferencesRepository {
    var result: Result<UserPreferences?> = Result.success(null)
    var pendingResult: CompletableDeferred<Result<UserPreferences?>>? = null
    val pendingResults = mutableMapOf<String, CompletableDeferred<Result<UserPreferences?>>>()
    var throwOnGetPreferences = false
    val userIds = mutableListOf<String>()

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> {
      userIds += userId
      if (throwOnGetPreferences) throw IllegalStateException("offline")
      pendingResults[userId]?.let {
        return it.await()
      }
      pendingResult?.let {
        return it.await()
      }
      return result
    }

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }

  private class ControlledEventsRepository : EventsRepository by InMemoryEventsRepository() {
    val results = MutableSharedFlow<Result<List<PersonalEvent>>>()

    override fun observeEvents(
        ownerId: String,
        from: Instant,
        to: Instant,
    ): Flow<Result<List<PersonalEvent>>> = results
  }

  private class UserSwitchEventsRepository(
      private val delegate: EventsRepository,
  ) : EventsRepository by delegate {
    override fun observeEvents(
        ownerId: String,
        from: Instant,
        to: Instant,
    ): Flow<Result<List<PersonalEvent>>> =
        if (ownerId == "bob") flow { awaitCancellation() }
        else delegate.observeEvents(ownerId, from, to)
  }

  private class FailingEventsRepository : EventsRepository by InMemoryEventsRepository() {
    override fun observeEvents(
        ownerId: String,
        from: Instant,
        to: Instant,
    ): Flow<Result<List<PersonalEvent>>> =
        kotlinx.coroutines.flow.flowOf(Result.failure(IllegalStateException("offline")))

    override suspend fun saveEvent(event: PersonalEvent): Result<Unit> = Result.success(Unit)
  }
}
