// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.dashboard

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GetUserScheduleUseCase
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.auth.TestAuthRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/** Tests of the weekly and per-subject statistics exposed by [DashboardViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelStatsTest {
  private val zone = ZoneId.of("Europe/Zurich")
  /** Wednesday, so three days of the week have started. */
  private val clock = MutableClock(Instant.parse("2026-10-28T12:00:00Z"), zone)
  private val auth = TestAuthRepository()
  private val events = InMemoryEventsRepository()
  private val logs = InMemoryStudyLogRepository()
  private val subjects = InMemoryTrackedSubjectRepository()
  private val ticks = MutableSharedFlow<Unit>()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    auth.currentUser.value = UserAccount(OWNER, "alice@epfl.ch", "Alice")
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun emptyWeekHasNoValuesAndNoSubjects() {
    val state = createViewModel().uiState.value

    assertEquals(DashboardStatsValues(), state.stats)
    assertTrue(state.subjectStats.isEmpty())
  }

  @Test
  fun weekStatsCountRecordedAndNeverStartedSessions() {
    seedTwoSubjects()

    val stats = createViewModel().uiState.value.stats

    assertEquals(
        DashboardStatsValues(
            averageDailyStudyTime = Duration.ofMinutes(20),
            totalSessions = 2,
            averageFocusDuration = Duration.ofMinutes(30),
            focusScorePercent = 50,
        ),
        stats,
    )
  }

  @Test
  fun eachTrackedSubjectGetsItsOwnFiguresAndPriority() {
    seedTwoSubjects()
    runBlocking { subjects.savePriority(OWNER, "Math", SubjectPriority.MAX) }

    val (math, physics) = createViewModel().uiState.value.subjectStats

    assertEquals("Math", math.subject)
    assertEquals(SubjectPriority(SubjectPriority.MAX), math.priority)
    assertEquals(
        DashboardStatsValues(Duration.ofMinutes(20), 1, SESSION_LENGTH, 100),
        math.stats,
    )
    assertEquals("Physics", physics.subject)
    assertNull(physics.priority)
    assertEquals(DashboardStatsValues(Duration.ZERO, 1, Duration.ZERO, 0), physics.stats)
  }

  @Test
  fun trackedSubjectWithoutSessionsHasNoValues() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Biology" to true)) }

    val subject = createViewModel().uiState.value.subjectStats.single()

    assertEquals(DashboardStatsValues(), subject.stats)
  }

  @Test
  fun savingPriorityUpdatesTheSubject() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true)) }
    val viewModel = createViewModel()

    runBlocking { subjects.savePriority(OWNER, "Math", SubjectPriority.MAX) }

    assertEquals(
        SubjectPriority(SubjectPriority.MAX),
        viewModel.uiState.value.subjectStats.single().priority,
    )
  }

  @Test
  fun newStudyLogUpdatesTheStatistics() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true)) }
    val event = saveEvent("math", "Math", MONDAY_SESSION)
    val viewModel = createViewModel()
    assertEquals(Duration.ZERO, viewModel.uiState.value.stats.averageFocusDuration)

    record(event)

    assertEquals(SESSION_LENGTH, viewModel.uiState.value.stats.averageFocusDuration)
  }

  @Test
  fun sessionIsCountedOnceItHasEnded() = runBlocking {
    subjects.saveDecisions(OWNER, mapOf("Math" to true))
    saveEvent("math", "Math", "2026-10-28T11:30:00Z")
    val viewModel = createViewModel()
    assertNull(viewModel.uiState.value.stats.totalSessions)

    clock.now = Instant.parse("2026-10-28T12:30:00Z")
    ticks.emit(Unit)

    assertEquals(1, viewModel.uiState.value.stats.totalSessions)
  }

  @Test
  fun eventMovedFromAnotherWeekKeepsItsRecordedFocus() = runBlocking {
    subjects.saveDecisions(OWNER, mapOf("Math" to true))
    val event = saveEvent("math", "Math", MONDAY_SESSION)
    // The log keeps the planned start of the previous week, so the week query misses it.
    record(event, plannedStart = Instant.parse("2026-10-19T08:00:00Z"))
    val movedLog =
        logs.observeLog(OWNER, event.id).first().getOrNull()
            ?: error("Expected the moved event's study log to be saved")
    val finiteLogObservation =
        object : StudyLogRepository by logs {
          override fun observeLog(
              ownerId: String,
              eventId: String,
          ): Flow<Result<StudyLog?>> = flowOf(Result.success(movedLog))
        }

    val stats = createViewModel(studyLogs = finiteLogObservation).uiState.value.stats

    assertEquals(SESSION_LENGTH, stats.averageFocusDuration)
  }

  @Test
  fun onlyEventsThatCanCountOpenAnExtraLogListener() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true, "Chemistry" to false)) }
    saveEvent("math", "Math", MONDAY_SESSION)
    saveEvent("chemistry", "Chemistry", MONDAY_SESSION)
    saveEvent("course", "Math", MONDAY_SESSION, EventType.COURSE)
    val observed = mutableSetOf<String>()
    val recording =
        object : StudyLogRepository by logs {
          override fun observeLog(
              ownerId: String,
              eventId: String,
          ): Flow<Result<StudyLog?>> {
            observed += eventId
            return logs.observeLog(ownerId, eventId)
          }
        }

    createViewModel(studyLogs = recording)

    // Not the untracked subject, nor the course, which preferences exclude by default.
    assertEquals(setOf("math"), observed)
  }

  @Test
  fun statsAreShownWhileAnExtraLogIsStillLoading() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true)) }
    saveEvent("math", "Math", MONDAY_SESSION)
    val neverEmits =
        object : StudyLogRepository by logs {
          override fun observeLog(
              ownerId: String,
              eventId: String,
          ): Flow<Result<StudyLog?>> = MutableSharedFlow()
        }

    val stats = createViewModel(studyLogs = neverEmits).uiState.value.stats

    assertEquals(1, stats.totalSessions)
  }

  @Test
  fun failedLogUpdateKeepsTheLastStatistics() = runBlocking {
    subjects.saveDecisions(OWNER, mapOf("Math" to true))
    val event = saveEvent("math", "Math", MONDAY_SESSION)
    record(event)
    val weekLogs = MutableSharedFlow<Result<List<StudyLog>>>(replay = 1)
    val controlled =
        object : StudyLogRepository by logs {
          override fun observeLogs(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<StudyLog>>> = weekLogs
        }
    weekLogs.emit(Result.success(emptyList()))
    val viewModel = createViewModel(studyLogs = controlled)
    val before = viewModel.uiState.value.stats
    assertEquals(1, before.totalSessions)

    weekLogs.emit(Result.failure(RuntimeException("offline")))

    assertEquals(before, viewModel.uiState.value.stats)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun courseIsNotCountedByDefault() {
    seedStudyAndCourse()

    val stats = createViewModel().uiState.value.stats

    assertEquals(1, stats.totalSessions)
    assertEquals(SESSION_LENGTH, stats.averageFocusDuration)
  }

  @Test
  fun savedTrackedEventTypesDecideWhichSessionsAreCounted() {
    seedStudyAndCourse()
    val preferences = UserPreferences(userId = OWNER, trackedEventTypes = listOf(EventType.COURSE))

    val stats = createViewModel(preferences = preferences).uiState.value.stats

    // Only the course, which was never started, is counted now.
    assertEquals(1, stats.totalSessions)
    assertEquals(Duration.ZERO, stats.averageFocusDuration)
  }

  @Test
  fun savedBreakSettingsAreUsedForTheFocusScore() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true)) }
    val event = saveEvent("math", "Math", MONDAY_SESSION)
    runBlocking {
      val target =
          StudyLogTarget(
              eventId = event.id,
              eventType = event.details.type,
              subject = event.details.subject,
              plannedStart = event.details.startsAt,
              plannedEnd = event.details.endsAt,
          )
      logs.startInterval(OWNER, target, event.details.startsAt)
      logs.stopInterval(OWNER, event.id, event.details.startsAt.plus(HALF_SESSION))
    }
    val withoutBreaks = UserPreferences(userId = OWNER, breakFrequencyMinutes = 0)

    val defaultScore = createViewModel().uiState.value.stats.focusScorePercent
    val customScore =
        createViewModel(preferences = withoutBreaks).uiState.value.stats.focusScorePercent

    // 30 minutes of focus against an ideal of 50 minutes (default breaks) or 60 (no breaks).
    assertEquals(60, defaultScore)
    assertEquals(50, customScore)
  }

  @Test
  fun signingOutClearsTheStatistics() {
    seedTwoSubjects()
    val viewModel = createViewModel()

    auth.currentUser.value = null

    assertEquals(DashboardStatsValues(), viewModel.uiState.value.stats)
    assertTrue(viewModel.uiState.value.subjectStats.isEmpty())
  }

  @Test
  fun scheduleLoadErrorClearsTheStatistics() = runBlocking {
    seedTwoSubjects()
    val schedule = MutableSharedFlow<Result<List<PersonalEvent>>>()
    val useCase = mock<GetUserScheduleUseCase>()
    whenever(useCase.invoke(any<String>(), any<LocalDate>())).thenReturn(schedule)
    val viewModel = createViewModel(schedule = useCase)
    assertEquals(2, viewModel.uiState.value.stats.totalSessions)

    schedule.emit(Result.failure(RuntimeException("load failed")))

    assertEquals(DashboardStatsValues(), viewModel.uiState.value.stats)
    assertTrue(viewModel.uiState.value.subjectStats.isEmpty())
  }

  private fun createViewModel(
      preferences: UserPreferences? = null,
      studyLogs: StudyLogRepository = logs,
      schedule: GetUserScheduleUseCase =
          GetUserScheduleUseCase(
              eventsRepository = events,
              groupSessionsRepository = InMemoryGroupSessionsRepository(),
              clock = clock,
          ),
  ) =
      DashboardViewModel(
          authRepository = auth,
          getUserSchedule = schedule,
          preferencesRepository = FakePreferencesRepository(preferences),
          clock = clock,
          minuteTicks = ticks,
          trackedSubjectRepository = subjects,
          studyLogRepository = studyLogs,
          eventsRepository = events,
      )

  /** A fully recorded Math session on Monday and a never started Physics session on Tuesday. */
  private fun seedTwoSubjects() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true, "Physics" to true)) }
    record(saveEvent("math", "Math", MONDAY_SESSION))
    saveEvent("physics", "Physics", "2026-10-27T08:00:00Z")
  }

  /** A recorded Math study session on Monday and a never started Math course on Tuesday. */
  private fun seedStudyAndCourse() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true)) }
    record(saveEvent("study", "Math", MONDAY_SESSION))
    saveEvent("course", "Math", "2026-10-27T08:00:00Z", EventType.COURSE)
  }

  /** Saves a one hour event of [type] starting at [start]. */
  private fun saveEvent(
      id: String,
      subject: String,
      start: String,
      type: EventType = EventType.STUDY_SESSION,
  ): PersonalEvent {
    val startsAt = Instant.parse(start)
    val event =
        PersonalEvent(
            id = id,
            ownerId = OWNER,
            details =
                EventDetails(
                    type = type,
                    subject = subject,
                    startsAt = startsAt,
                    endsAt = startsAt.plus(SESSION_LENGTH),
                ),
            createdAt = startsAt,
        )
    runBlocking { events.saveEvent(event) }
    return event
  }

  /** Records focus over the whole of [event]. */
  private fun record(event: PersonalEvent, plannedStart: Instant = event.details.startsAt) {
    val target =
        StudyLogTarget(
            eventId = event.id,
            eventType = event.details.type,
            subject = event.details.subject,
            plannedStart = plannedStart,
            plannedEnd = plannedStart.plus(SESSION_LENGTH),
        )
    runBlocking {
      logs.startInterval(OWNER, target, event.details.startsAt)
      logs.stopInterval(OWNER, event.id, event.details.endsAt)
    }
  }

  private class MutableClock(var now: Instant, private val zoneId: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)

    override fun instant(): Instant = now
  }

  /** Returns [preferences], or no saved preferences when it is null. */
  private class FakePreferencesRepository(private val preferences: UserPreferences?) :
      PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(preferences)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }

  private companion object {
    const val OWNER = "alice"
    const val MONDAY_SESSION = "2026-10-26T08:00:00Z"
    val SESSION_LENGTH: Duration = Duration.ofHours(1)
    val HALF_SESSION: Duration = SESSION_LENGTH.dividedBy(2)
  }
}
