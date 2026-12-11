// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.stats

import androidx.lifecycle.ViewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests of the weekly session data exposed by [SubjectStatsDetailViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubjectStatsDetailViewModelTest {
  private val zone = ZoneId.of("Europe/Zurich")
  /** Wednesday 2026-10-28, in the week starting Monday 2026-10-26. */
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
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to true, "Physics" to true)) }
  }

  @After
  fun tearDown() {
    EventsRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    Dispatchers.resetMain()
  }

  @Test
  fun opensOnTheCurrentWeek() {
    val state = createViewModel().uiState.value

    assertEquals(CURRENT_MONDAY, state.selectedWeek)
    assertEquals("Math", state.subject)
  }

  @Test
  fun offersTheCurrentWeekThenEarlierWeeksAsChips() {
    val weeks = createViewModel().uiState.value.weeks

    assertEquals(SubjectStatsDetailConstants.WEEK_CHIP_COUNT, weeks.size)
    assertEquals(CURRENT_MONDAY, weeks.first())
    assertEquals(
        List(weeks.size) { CURRENT_MONDAY.minusWeeks(it.toLong()) },
        weeks,
    )
  }

  @Test
  fun weekStartsOnMondayInTheInjectedTimeZone() {
    // Sunday 23:30 in UTC is already Monday 00:30 in Zurich, so a new week has started there.
    clock.now = Instant.parse("2026-11-01T23:30:00Z")

    val state = createViewModel().uiState.value

    assertEquals(LocalDate.parse("2026-11-02"), state.selectedWeek)
  }

  @Test
  fun showsOnlyTheSubjectsSessionsOfTheSelectedWeek() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    saveEvent("physics", "Physics", "2026-10-27T08:00:00Z")

    val state = createViewModel().uiState.value

    val session = state.sessions.single()
    assertEquals("math", session.eventId)
    assertEquals(100, session.focusScorePercent)
    assertEquals(SESSION_LENGTH, session.planned)
    assertFalse(state.isLoading)
    assertNull(state.error)
  }

  @Test
  fun showsEveryQualifyingSessionOfTheWeekOrderedByStart() {
    saveEvent("later", "Math", "2026-10-27T08:00:00Z")
    record(saveEvent("earlier", "Math", CURRENT_WEEK_SESSION))

    val sessions = createViewModel().uiState.value.sessions

    assertEquals(listOf("earlier", "later"), sessions.map { it.eventId })
    assertEquals(listOf(100, 0), sessions.map { it.focusScorePercent })
  }

  @Test
  fun subjectIsMatchedIgnoringCase() {
    saveEvent("math", "Math", CURRENT_WEEK_SESSION)

    val sessions = createViewModel(subject = "math").uiState.value.sessions

    assertEquals(listOf("math"), sessions.map { it.eventId })
  }

  @Test
  fun untrackedSubjectHasNoSessions() {
    runBlocking { subjects.saveDecisions(OWNER, mapOf("Math" to false)) }
    saveEvent("math", "Math", CURRENT_WEEK_SESSION)

    val state = createViewModel().uiState.value

    assertTrue(state.sessions.isEmpty())
  }

  @Test
  fun selectingAWeekChipShowsThatWeeksSessions() {
    record(saveEvent("current", "Math", CURRENT_WEEK_SESSION))
    record(saveEvent("previous", "Math", PREVIOUS_WEEK_SESSION))
    val viewModel = createViewModel()
    assertEquals(listOf("current"), viewModel.uiState.value.sessions.map { it.eventId })

    viewModel.selectWeek(PREVIOUS_MONDAY)

    val state = viewModel.uiState.value
    assertEquals(PREVIOUS_MONDAY, state.selectedWeek)
    assertEquals(listOf("previous"), state.sessions.map { it.eventId })
  }

  @Test
  fun selectingAnotherWeekAndBackRestoresTheFirstWeek() {
    record(saveEvent("current", "Math", CURRENT_WEEK_SESSION))
    val viewModel = createViewModel()

    viewModel.selectWeek(PREVIOUS_MONDAY)
    viewModel.selectWeek(CURRENT_MONDAY)

    assertEquals(listOf("current"), viewModel.uiState.value.sessions.map { it.eventId })
  }

  @Test
  fun weekWithoutSessionsIsEmptyRatherThanLoadingOrFailed() {
    record(saveEvent("current", "Math", CURRENT_WEEK_SESSION))
    val viewModel = createViewModel()

    viewModel.selectWeek(PREVIOUS_MONDAY)

    val state = viewModel.uiState.value
    assertTrue(state.sessions.isEmpty())
    assertTrue(state.isEmptyWeek)
  }

  @Test
  fun weekNotOfferedAsAChipIsIgnored() {
    val viewModel = createViewModel()
    val tooOld = CURRENT_MONDAY.minusWeeks(SubjectStatsDetailConstants.WEEK_CHIP_COUNT.toLong())

    viewModel.selectWeek(tooOld)
    viewModel.selectWeek(CURRENT_MONDAY.plusDays(1))

    assertEquals(CURRENT_MONDAY, viewModel.uiState.value.selectedWeek)
  }

  @Test
  fun isLoadingUntilTheWeekFirstArrives() {
    val neverEmits =
        object : EventsRepository by events {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> = MutableSharedFlow()
        }

    val state = createViewModel(eventsRepository = neverEmits).uiState.value

    assertTrue(state.isLoading)
    assertFalse(state.isEmptyWeek)
  }

  @Test
  fun signedOutUserSeesNothingAndIsNotLoading() {
    saveEvent("math", "Math", CURRENT_WEEK_SESSION)
    auth.currentUser.value = null

    val state = createViewModel().uiState.value

    assertTrue(state.isSignedOut)
    assertFalse(state.isLoading)
    assertTrue(state.sessions.isEmpty())
    assertFalse(state.isEmptyWeek)
  }

  @Test
  fun signingOutClearsTheSessions() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.sessions.size)

    auth.currentUser.value = null

    assertTrue(viewModel.uiState.value.isSignedOut)
    assertTrue(viewModel.uiState.value.sessions.isEmpty())
  }

  @Test
  fun failedLoadShowsAnErrorAndRetryRecovers() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    var failing = true
    val flaky =
        object : EventsRepository by events {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> =
              if (failing) flowOf(Result.failure(RuntimeException("offline")))
              else events.observeEvents(ownerId, from, to)
        }
    val viewModel = createViewModel(eventsRepository = flaky)
    assertEquals(SubjectStatsDetailError.LOAD_FAILED, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)

    failing = false
    viewModel.retry()

    val state = viewModel.uiState.value
    assertNull(state.error)
    assertEquals(listOf("math"), state.sessions.map { it.eventId })
  }

  @Test
  fun failedUpdateKeepsTheLastSessionsAndReportsTheError() = runBlocking {
    val event = record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    val updates = MutableSharedFlow<Result<List<PersonalEvent>>>(replay = 1)
    val controlled =
        object : EventsRepository by events {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> = updates
        }
    updates.emit(Result.success(listOf(event)))
    val viewModel = createViewModel(eventsRepository = controlled)
    assertEquals(1, viewModel.uiState.value.sessions.size)

    updates.emit(Result.failure(RuntimeException("offline")))

    val state = viewModel.uiState.value
    assertEquals(1, state.sessions.size)
    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
  }

  @Test
  fun sessionIsCountedOnceItHasEnded() = runBlocking {
    saveEvent("math", "Math", "2026-10-28T11:30:00Z")
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.sessions.isEmpty())

    clock.now = Instant.parse("2026-10-28T12:30:00Z")
    ticks.emit(Unit)

    assertEquals(listOf("math"), viewModel.uiState.value.sessions.map { it.eventId })
  }

  @Test
  fun eventMovedFromAnotherWeekKeepsItsRecordedFocus() = runBlocking {
    val event = saveEvent("math", "Math", CURRENT_WEEK_SESSION)
    // The log keeps the planned start of the previous week, so the week query misses it.
    record(event, plannedStart = Instant.parse(PREVIOUS_WEEK_SESSION))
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

    val session = createViewModel(studyLogs = finiteLogObservation).uiState.value.sessions.single()

    assertEquals(100, session.focusScorePercent)
  }

  @Test
  fun thrownRepositoryErrorShowsTheLoadError() {
    val throwing =
        object : EventsRepository by events {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> = flow { throw IllegalStateException("boom") }
        }

    val state = createViewModel(eventsRepository = throwing).uiState.value

    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
    assertFalse(state.isLoading)
  }

  @Test
  fun thrownAuthErrorShowsTheLoadError() {
    val throwingAuth =
        object : AuthRepository by auth {
          override val currentUser: Flow<UserAccount?> = flow {
            throw IllegalStateException("boom")
          }
        }

    val state = createViewModel(authRepository = throwingAuth).uiState.value

    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
    assertFalse(state.isLoading)
  }

  @Test
  fun throwingPreferencesFallBackToTheDefaults() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    val throwingPreferences =
        object : PreferencesRepository {
          override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
              throw IllegalStateException("boom")

          override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
              Result.success(Unit)
        }

    val state = createViewModel(preferences = throwingPreferences).uiState.value

    assertEquals(listOf("math"), state.sessions.map { it.eventId })
    assertNull(state.error)
  }

  @Test
  fun usesTheSharedRepositoriesWhenNoneAreInjected() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    EventsRepositoryProvider.setRepository(events)
    StudyLogRepositoryProvider.setRepository(logs)
    TrackedSubjectRepositoryProvider.setRepository(subjects)

    val viewModel =
        SubjectStatsDetailViewModel(
            subject = "Math",
            authRepository = auth,
            preferencesRepository = FakePreferencesRepository(),
            clock = clock,
            minuteTicks = ticks,
        )

    assertEquals(listOf("math"), viewModel.uiState.value.sessions.map { it.eventId })
  }

  @Test
  fun emptyWeekIsOnlyReportedOnceLoadedSignedInAndWithoutError() {
    val loaded = SubjectStatsDetailUiState("Math", selectedWeek = CURRENT_MONDAY, isLoading = false)

    assertTrue(loaded.isEmptyWeek)
    assertFalse(loaded.copy(isLoading = true).isEmptyWeek)
    assertFalse(loaded.copy(isSignedOut = true).isEmptyWeek)
    assertFalse(loaded.copy(error = SubjectStatsDetailError.LOAD_FAILED).isEmptyWeek)
  }

  @Test
  fun factoryCreatesTheViewModelForItsSubject() {
    val factory =
        SubjectStatsDetailViewModelFactory(
            subject = "Physics",
            authRepository = auth,
            preferencesRepository = FakePreferencesRepository(),
            trackedSubjectRepository = subjects,
            studyLogRepository = logs,
            eventsRepository = events,
        )

    val viewModel = factory.create(SubjectStatsDetailViewModel::class.java)

    assertEquals("Physics", viewModel.uiState.value.subject)
  }

  @Test
  fun factoryRejectsOtherViewModelClasses() {
    val factory =
        SubjectStatsDetailViewModelFactory(
            subject = "Physics",
            authRepository = auth,
            preferencesRepository = FakePreferencesRepository(),
        )

    assertThrows(IllegalArgumentException::class.java) { factory.create(ViewModel::class.java) }
  }

  @Test
  fun weekWithSessionsIsNotEmpty() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))

    assertFalse(createViewModel().uiState.value.isEmptyWeek)
  }

  @Test
  fun cancelledAuthObservationIsNotReportedAsAnError() {
    val cancelling =
        object : AuthRepository by auth {
          override val currentUser: Flow<UserAccount?> = flow { throw CancellationException("x") }
        }

    assertNull(createViewModel(authRepository = cancelling).uiState.value.error)
  }

  @Test
  fun cancelledPreferencesReadIsNotReportedAsAnError() {
    val cancelling =
        object : PreferencesRepository by FakePreferencesRepository() {
          override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
              throw CancellationException("x")
        }

    assertNull(createViewModel(preferences = cancelling).uiState.value.error)
  }

  @Test
  fun selectingTheAlreadySelectedWeekChangesNothing() {
    val viewModel = createViewModel()
    val before = viewModel.uiState.value

    viewModel.selectWeek(CURRENT_MONDAY)

    assertEquals(before, viewModel.uiState.value)
  }

  @Test
  fun blankUserIdIsTreatedAsSignedOut() {
    auth.currentUser.value = UserAccount("", "alice@epfl.ch", "Alice")

    assertTrue(createViewModel().uiState.value.isSignedOut)
  }

  @Test
  fun failedLogObservationShowsTheLoadError() {
    val failingLogs =
        object : StudyLogRepository by logs {
          override fun observeLogs(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<StudyLog>>> = flowOf(Result.failure(RuntimeException("offline")))
        }

    val state = createViewModel(studyLogs = failingLogs).uiState.value

    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
  }

  @Test
  fun failedDecisionObservationShowsTheLoadErrorAndKeepsTheSessions() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    var failing = false
    val flaky =
        object : TrackedSubjectRepository by subjects {
          override fun observeDecisions(ownerId: String): Flow<Result<SubjectDecisions>> =
              if (failing) flowOf(Result.failure(RuntimeException("offline")))
              else subjects.observeDecisions(ownerId)
        }
    val viewModel = createViewModel(decisions = flaky)
    assertEquals(1, viewModel.uiState.value.sessions.size)

    failing = true
    viewModel.retry()

    val state = viewModel.uiState.value
    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
    assertEquals(1, state.sessions.size)
  }

  @Test
  fun exposesTheTextFeedbackOfEachSession() {
    val commented = record(saveEvent("commented", "Math", CURRENT_WEEK_SESSION))
    record(saveEvent("silent", "Math", "2026-10-27T14:00:00Z"))
    comment(commented, "Hard but fun")

    val state = createViewModel().uiState.value

    assertEquals(2, state.sessions.size)
    assertEquals(mapOf("commented" to "Hard but fun"), state.sessionFeedback)
  }

  @Test
  fun clearsTheTextFeedbackWhenTheWeekChanges() {
    comment(record(saveEvent("commented", "Math", CURRENT_WEEK_SESSION)), "Good")
    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.sessionFeedback.size)

    viewModel.selectWeek(PREVIOUS_MONDAY)

    assertTrue(viewModel.uiState.value.sessionFeedback.isEmpty())
  }

  @Test
  fun switchingWeekWhileLoadingFailsDoesNotShowTheOtherWeeksSessions() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    var failing = false
    val flaky =
        object : EventsRepository by events {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> =
              if (failing) flowOf(Result.failure(RuntimeException("offline")))
              else events.observeEvents(ownerId, from, to)
        }
    val viewModel = createViewModel(eventsRepository = flaky)
    assertEquals(1, viewModel.uiState.value.sessions.size)

    failing = true
    viewModel.selectWeek(PREVIOUS_MONDAY)

    val state = viewModel.uiState.value
    assertEquals(PREVIOUS_MONDAY, state.selectedWeek)
    assertEquals(SubjectStatsDetailError.LOAD_FAILED, state.error)
    assertTrue(state.sessions.isEmpty())
  }

  @Test
  fun minuteTicksDoNotReopenTheMovedLogObservations() = runBlocking {
    val event = saveEvent("math", "Math", CURRENT_WEEK_SESSION)
    record(event, plannedStart = Instant.parse(PREVIOUS_WEEK_SESSION))
    var observations = 0
    val counting =
        object : StudyLogRepository by logs {
          override fun observeLog(
              ownerId: String,
              eventId: String,
          ): Flow<Result<StudyLog?>> {
            observations++
            return logs.observeLog(ownerId, eventId)
          }
        }
    createViewModel(studyLogs = counting)
    assertEquals(1, observations)

    ticks.emit(Unit)
    ticks.emit(Unit)

    assertEquals(1, observations)
  }

  @Test
  fun ticksAfterTheWeekHasEndedAreIgnored() = runBlocking {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    val viewModel = createViewModel()
    assertEquals(1, ticks.subscriptionCount.value)
    clock.now = Instant.parse("2026-11-03T12:00:00Z")

    ticks.emit(Unit)

    // The ViewModel stopped collecting the ticks once the week had ended.
    assertEquals(0, ticks.subscriptionCount.value)
    assertEquals(1, viewModel.uiState.value.sessions.size)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun unloggedEventsWithoutSubjectOrOfAnUntrackedTypeAreIgnored() {
    val start = Instant.parse(CURRENT_WEEK_SESSION)
    val details = EventDetails(EventType.OTHER, null, start, start.plus(SESSION_LENGTH))
    runBlocking {
      events.saveEvent(PersonalEvent("none", OWNER, details, start))
      events.saveEvent(
          PersonalEvent("lab", OWNER, details.copy(type = EventType.LAB, subject = "Math"), start)
      )
    }
    var observedLogs = 0
    val spyingLogs =
        object : StudyLogRepository by logs {
          override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> {
            observedLogs++
            return logs.observeLog(ownerId, eventId)
          }
        }
    saveEvent("physics", "Physics", CURRENT_WEEK_SESSION) // unlogged event of another subject
    val trackingStudyOnly =
        object : PreferencesRepository by FakePreferencesRepository() {
          override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
              Result.success(
                  UserPreferences(
                      userId = userId,
                      trackedEventTypes = listOf(EventType.STUDY_SESSION),
                  )
              )
        }

    val state =
        createViewModel(preferences = trackingStudyOnly, studyLogs = spyingLogs).uiState.value

    assertEquals(0, observedLogs)
    assertTrue(state.sessions.isEmpty())
    assertNull(state.error)
  }

  @Test
  fun failedPreferencesReadFallsBackToTheDefaults() {
    record(saveEvent("math", "Math", CURRENT_WEEK_SESSION))
    val failing =
        object : PreferencesRepository by FakePreferencesRepository() {
          override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
              Result.failure(RuntimeException("offline"))
        }

    val state = createViewModel(preferences = failing).uiState.value

    assertEquals(listOf("math"), state.sessions.map { it.eventId })
  }

  private fun createViewModel(
      subject: String = "Math",
      eventsRepository: EventsRepository = events,
      studyLogs: StudyLogRepository = logs,
      authRepository: AuthRepository = auth,
      preferences: PreferencesRepository = FakePreferencesRepository(),
      decisions: TrackedSubjectRepository = subjects,
  ) =
      SubjectStatsDetailViewModel(
          subject = subject,
          authRepository = authRepository,
          preferencesRepository = preferences,
          trackedSubjectRepository = decisions,
          studyLogRepository = studyLogs,
          eventsRepository = eventsRepository,
          clock = clock,
          minuteTicks = ticks,
      )

  /** Saves a one hour study session of [subject] starting at [start]. */
  private fun saveEvent(id: String, subject: String, start: String): PersonalEvent {
    val startsAt = Instant.parse(start)
    val event =
        PersonalEvent(
            id = id,
            ownerId = OWNER,
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = subject,
                    startsAt = startsAt,
                    endsAt = startsAt.plus(SESSION_LENGTH),
                ),
            createdAt = startsAt,
        )
    runBlocking { events.saveEvent(event) }
    return event
  }

  /** Records focus over the whole of [event] and returns it. */
  private fun record(
      event: PersonalEvent,
      plannedStart: Instant = event.details.startsAt,
  ): PersonalEvent {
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
    return event
  }

  /** Saves [text] as the feedback comment of the logged [event]. */
  private fun comment(event: PersonalEvent, text: String) {
    val target =
        StudyLogTarget(
            eventId = event.id,
            eventType = event.details.type,
            subject = event.details.subject,
            plannedStart = event.details.startsAt,
            plannedEnd = event.details.endsAt,
        )
    runBlocking { logs.saveComment(OWNER, target, text) }
  }

  private class MutableClock(var now: Instant, private val zoneId: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)

    override fun instant(): Instant = now
  }

  /** Returns no saved preferences, so the documented defaults apply. */
  private class FakePreferencesRepository : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(null)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }

  private companion object {
    const val OWNER = "alice"
    const val CURRENT_WEEK_SESSION = "2026-10-26T08:00:00Z"
    const val PREVIOUS_WEEK_SESSION = "2026-10-19T08:00:00Z"
    val CURRENT_MONDAY: LocalDate = LocalDate.parse("2026-10-26")
    val PREVIOUS_MONDAY: LocalDate = LocalDate.parse("2026-10-19")
    val SESSION_LENGTH: Duration = Duration.ofHours(1)
  }
}
