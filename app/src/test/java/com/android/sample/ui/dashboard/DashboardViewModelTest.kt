// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GetUserScheduleUseCase
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.notification.NoOpSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationScheduler
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.UserProfile
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.eventplanning.EventKind
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** Unit tests for [DashboardViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
  private val testDispatcher = UnconfinedTestDispatcher()
  private val zone = ZoneId.of("Europe/Zurich")
  private val clock = Clock.fixed(Instant.parse("2026-10-28T12:00:00Z"), zone)
  private lateinit var authRepository: TestAuthRepository
  private lateinit var eventsRepository: EventsRepository
  private lateinit var groupSessionsRepository: GroupSessionsRepository
  private lateinit var getUserScheduleUseCase: GetUserScheduleUseCase
  private lateinit var preferencesRepository: PreferencesRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = TestAuthRepository()
    eventsRepository = InMemoryEventsRepository()
    groupSessionsRepository = InMemoryGroupSessionsRepository()
    getUserScheduleUseCase =
        GetUserScheduleUseCase(
            eventsRepository = eventsRepository,
            groupSessionsRepository = groupSessionsRepository,
            clock = clock,
        )
    preferencesRepository = FakePreferencesRepository()
    EventsRepositoryProvider.setRepository(eventsRepository)
    TrackedSubjectRepositoryProvider.setRepository(InMemoryTrackedSubjectRepository())
    StudyLogRepositoryProvider.setRepository(InMemoryStudyLogRepository())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    EventsRepositoryProvider.setRepository(null)
    TrackedSubjectRepositoryProvider.setRepository(null)
    StudyLogRepositoryProvider.setRepository(null)
  }

  private fun createViewModel(
      scheduleUseCase: GetUserScheduleUseCase = getUserScheduleUseCase,
      clockToUse: Clock = clock,
      ticks: kotlinx.coroutines.flow.Flow<Unit> = MutableSharedFlow(),
      trackedSubjectRepo: TrackedSubjectRepository? = null,
      studyLogRepo: StudyLogRepository? = null,
      eventsRepo: EventsRepository? = null,
      profileRepo: ProfileRepository? = FakeProfileRepository(),
      scheduler: SessionNotificationScheduler? = null,
  ): DashboardViewModel =
      DashboardViewModel(
          authRepository = authRepository,
          getUserSchedule = scheduleUseCase,
          preferencesRepository = preferencesRepository,
          clock = clockToUse,
          minuteTicks = ticks,
          trackedSubjectRepository = trackedSubjectRepo,
          studyLogRepository = studyLogRepo,
          eventsRepository = eventsRepo,
          profileRepository = profileRepo,
          notificationScheduler = scheduler,
      )

  @Test
  fun signedOutUserHasEmptySessionsAndNotLoading() = runTest {
    authRepository.currentUser.value = null
    val viewModel = createViewModel()

    val state = viewModel.uiState.value
    assertTrue(state.sessions.isEmpty())
    assertFalse(state.isLoading)
    assertNull(state.error)
  }

  @Test
  fun signedInUserLoadsTodayEventsAndMapsToDashboardSessions() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    val start1 = Instant.parse("2026-10-28T08:00:00Z") // 09:00 local in Zurich (UTC+1)
    val end1 = Instant.parse("2026-10-28T09:30:00Z") // 10:30 local in Zurich
    val personalEvent =
        PersonalEvent(
            id = "evt1",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Calculus",
                    startsAt = start1,
                    endsAt = end1,
                    location = "BC 01",
                ),
            createdAt = start1,
        )
    eventsRepository.saveEvent(personalEvent)

    val start2 = Instant.parse("2026-10-28T13:00:00Z") // 14:00 local in Zurich
    val end2 = Instant.parse("2026-10-28T14:30:00Z") // 15:30 local in Zurich
    val groupSession =
        GroupSession(
            id = "grp1",
            createdBy = "alice",
            memberIds = listOf("alice"),
            details =
                EventDetails(
                    type = EventType.EXERCISE_SESSION,
                    subject = "Physics",
                    startsAt = start2,
                    endsAt = end2,
                ),
            createdAt = start2,
        )
    groupSessionsRepository.saveSession("alice", groupSession)

    val viewModel = createViewModel()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertNull(state.error)
    assertEquals(2, state.sessions.size)

    assertEquals("09:00", state.sessions[0].startTime)
    assertEquals("10:30", state.sessions[0].endTime)
    assertEquals("09:00 - 10:30", state.sessions[0].timeRange)
    assertEquals("Calculus", state.sessions[0].subject)
    assertEquals("BC 01", state.sessions[0].location)
    assertEquals(EventType.STUDY_SESSION, state.sessions[0].eventType)
    assertTrue(state.sessions[0].isClickable)
    assertEquals(EventKind.PERSONAL, state.sessions[0].eventKind)

    assertEquals("14:00", state.sessions[1].startTime)
    assertEquals("15:30", state.sessions[1].endTime)
    assertEquals("14:00 - 15:30", state.sessions[1].timeRange)
    assertEquals("Physics", state.sessions[1].subject)
    assertNull(state.sessions[1].location)
    assertEquals(EventType.EXERCISE_SESSION, state.sessions[1].eventType)
    assertTrue(state.sessions[1].isClickable)
    assertEquals(EventKind.GROUP_SESSION, state.sessions[1].eventKind)
  }

  @Test
  fun eventWithNullSubjectKeepsNullSubject() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    val start = Instant.parse("2026-10-28T09:00:00Z")
    val end = Instant.parse("2026-10-28T10:00:00Z")
    val event =
        PersonalEvent(
            id = "evt_other",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.OTHER,
                    subject = null,
                    startsAt = start,
                    endsAt = end,
                ),
            createdAt = start,
        )
    eventsRepository.saveEvent(event)

    val viewModel = createViewModel()

    val session = viewModel.uiState.value.sessions.single()
    assertNull(session.subject)
  }

  @Test
  fun eventsOutsideTodayAreExcluded() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    val yesterday =
        PersonalEvent(
            id = "evt_yesterday",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.COURSE,
                    subject = "Yesterday Event",
                    startsAt = Instant.parse("2026-10-27T08:00:00Z"),
                    endsAt = Instant.parse("2026-10-27T09:00:00Z"),
                ),
            createdAt = Instant.parse("2026-10-27T08:00:00Z"),
        )
    eventsRepository.saveEvent(yesterday)

    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value.sessions.isEmpty())
  }

  @Test
  fun loadFailureSetsErrorState() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    val failingScheduleUseCase = mock<GetUserScheduleUseCase>()
    whenever(failingScheduleUseCase.invoke(any<String>(), any<LocalDate>()))
        .thenReturn(flowOf(Result.failure(RuntimeException("Firestore error"))))

    val viewModel = createViewModel(scheduleUseCase = failingScheduleUseCase)

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, state.error)
    assertTrue(state.sessions.isEmpty())
  }

  @Test
  fun exceptionInScheduleStreamSetsErrorState() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    val throwingScheduleUseCase = mock<GetUserScheduleUseCase>()
    whenever(throwingScheduleUseCase.invoke(any<String>(), any<LocalDate>()))
        .thenReturn(flow { throw RuntimeException("Stream crash") })

    val viewModel = createViewModel(scheduleUseCase = throwingScheduleUseCase)

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, state.error)
  }

  @Test
  fun retryRetriesObservationAfterFailure() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")

    var returnFailure = true
    val scheduleUseCase = mock<GetUserScheduleUseCase>()
    whenever(scheduleUseCase.invoke(any<String>(), any<LocalDate>())).thenAnswer {
      if (returnFailure) {
        flowOf(Result.failure<List<PersonalEvent>>(RuntimeException("Temporary error")))
      } else {
        flowOf(
            Result.success(
                listOf(
                    PersonalEvent(
                        id = "evt1",
                        ownerId = "alice",
                        details =
                            EventDetails(
                                type = EventType.STUDY_SESSION,
                                subject = "Calculus",
                                startsAt = Instant.parse("2026-10-28T08:00:00Z"),
                                endsAt = Instant.parse("2026-10-28T09:00:00Z"),
                            ),
                        createdAt = Instant.parse("2026-10-28T08:00:00Z"),
                    )
                )
            )
        )
      }
    }

    val viewModel = createViewModel(scheduleUseCase = scheduleUseCase)
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, viewModel.uiState.value.error)

    returnFailure = false
    viewModel.retry()

    assertNull(viewModel.uiState.value.error)
    assertEquals(1, viewModel.uiState.value.sessions.size)
    assertEquals("Calculus", viewModel.uiState.value.sessions.first().subject)
  }

  @Test
  fun userSignOutClearsSessions() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val event =
        PersonalEvent(
            id = "evt1",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Calculus",
                    startsAt = Instant.parse("2026-10-28T08:00:00Z"),
                    endsAt = Instant.parse("2026-10-28T09:00:00Z"),
                ),
            createdAt = Instant.parse("2026-10-28T08:00:00Z"),
        )
    eventsRepository.saveEvent(event)

    val viewModel = createViewModel()
    assertEquals(1, viewModel.uiState.value.sessions.size)

    authRepository.signOut()

    val state = viewModel.uiState.value
    assertTrue(state.sessions.isEmpty())
    assertFalse(state.isLoading)
    assertNull(state.error)
  }

  @Test
  fun realTimeUpdatesReflectedInDashboard() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val viewModel = createViewModel()

    assertTrue(viewModel.uiState.value.sessions.isEmpty())

    val newEvent =
        PersonalEvent(
            id = "evt1",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = Instant.parse("2026-10-28T08:00:00Z"),
                    endsAt = Instant.parse("2026-10-28T09:00:00Z"),
                ),
            createdAt = Instant.parse("2026-10-28T08:00:00Z"),
        )
    eventsRepository.saveEvent(newEvent)

    assertEquals(1, viewModel.uiState.value.sessions.size)
    assertEquals("Algebra", viewModel.uiState.value.sessions.first().subject)
  }

  @Test
  fun midnightDelayCalculatesTimeUntilNextMidnight() {
    val viewModel = createViewModel()
    val delay = viewModel.calculateMidnightDelay()
    assertEquals(Duration.ofHours(11).seconds, delay.inWholeSeconds)
  }

  @Test
  fun updateTodayReturnsCurrentDate() {
    val viewModel = createViewModel()
    val today = viewModel.updateToday()
    assertEquals(LocalDate.of(2026, 10, 28), today)
  }

  /** Stream exception in study log repository is caught silently without setting an error. */
  @Test
  fun exceptionInLogsStream_isIgnoredSafely() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val mockStudyLogRepository = mock<StudyLogRepository>()
    whenever(mockStudyLogRepository.observeLogs(any(), any(), any()))
        .thenReturn(flow { throw RuntimeException("Logs stream crash") })

    val viewModel = createViewModel(studyLogRepo = mockStudyLogRepository)
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.error)
  }

  /** Failure result in study log repository stream is handled gracefully. */
  @Test
  fun failureResultInLogsStream_isHandledGracefully() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val mockStudyLogRepository = mock<StudyLogRepository>()
    whenever(mockStudyLogRepository.observeLogs(any(), any(), any()))
        .thenReturn(flowOf(Result.failure(RuntimeException("Logs failure"))))

    val viewModel = createViewModel(studyLogRepo = mockStudyLogRepository)
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.error)
  }

  /** Stream exception in tracked subject decisions stream is caught safely. */
  @Test
  fun exceptionInDecisionsStream_isHandledSafely() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val mockTrackedSubjectRepo = mock<TrackedSubjectRepository>()
    whenever(mockTrackedSubjectRepo.observeDecisions(any()))
        .thenReturn(flow { throw RuntimeException("Decisions stream crash") })

    val viewModel = createViewModel(trackedSubjectRepo = mockTrackedSubjectRepo)
    testScheduler.advanceUntilIdle()
  }

  /** Failure result in tracked subject decisions stream uses default decisions. */
  @Test
  fun failureResultInDecisionsStream_usesDefaultDecisions() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val mockTrackedSubjectRepo = mock<TrackedSubjectRepository>()
    whenever(mockTrackedSubjectRepo.observeDecisions(any()))
        .thenReturn(flowOf(Result.failure(RuntimeException("Decisions failure"))))

    val viewModel = createViewModel(trackedSubjectRepo = mockTrackedSubjectRepo)
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.error)
  }

  /** Exception in loadPreferences falls back to defaults. */
  @Test
  fun preferencesException_handlesRuntimeError() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val mockPreferencesRepo = mock<PreferencesRepository>()
    whenever(mockPreferencesRepo.getPreferences(any()))
        .thenThrow(RuntimeException("Preferences error"))

    val viewModel =
        DashboardViewModel(
            authRepository = authRepository,
            getUserSchedule = getUserScheduleUseCase,
            preferencesRepository = mockPreferencesRepo,
            clock = clock,
            minuteTicks = MutableSharedFlow(),
        )
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.error)
  }

  /** Failed startInterval does not trigger saveTasks. */
  @Test
  fun failedStartInterval_doesNotSaveTasks() = runTest {
    authRepository.currentUser.value = UserAccount("alice", null, null)
    val trackedRepo = TrackedSubjectRepositoryProvider.getRepository()
    trackedRepo.saveDecisions("alice", mapOf("Math" to true))
    eventsRepository.saveEvent(
        PersonalEvent(
            "math-1",
            "alice",
            EventDetails(
                EventType.STUDY_SESSION,
                "Math",
                Instant.parse("2026-10-28T08:00:00Z"),
                Instant.parse("2026-10-28T09:00:00Z"),
            ),
            Instant.parse("2026-10-28T08:00:00Z"),
            tasks = listOf(EventTask("Task A")),
        )
    )
    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.startInterval(any(), any(), any()))
        .thenReturn(Result.failure(RuntimeException("Start failed")))
    whenever(mockStudyLogRepo.observeLog(any(), any())).thenReturn(flowOf(Result.success(null)))

    val viewModel = createViewModel(studyLogRepo = mockStudyLogRepo)
    testScheduler.advanceUntilIdle()

    viewModel.startRecording("math-1")
    testScheduler.advanceUntilIdle()

    verify(mockStudyLogRepo, never()).saveTasks(any(), any(), any())
  }

  /** Exception during StateFlow collection in init calls showLoadError. */
  @Test
  fun exceptionInInitCombine_callsShowLoadError() = runTest {
    val mockAuthRepo = mock<AuthRepository>()
    whenever(mockAuthRepo.currentUser).thenReturn(ThrowingStateFlow())

    val viewModel =
        DashboardViewModel(
            authRepository = mockAuthRepo,
            getUserSchedule = getUserScheduleUseCase,
            preferencesRepository = preferencesRepository,
            clock = clock,
            minuteTicks = MutableSharedFlow(),
            trackedSubjectRepository = TrackedSubjectRepositoryProvider.getRepository(),
            studyLogRepository = StudyLogRepositoryProvider.getRepository(),
            eventsRepository = eventsRepository,
        )
    testScheduler.advanceUntilIdle()
    assertEquals(DashboardViewModelError.LOAD_SESSIONS_FAILED, viewModel.uiState.value.error)
  }

  @Test
  fun groupSessionMapsParticipantCountAndPersonalEventHasNullCount() = runTest {
    authRepository.currentUser.value = UserAccount("test-uid", "alice@epfl.ch", "Alice")
    val startsAt = Instant.parse("2026-10-28T13:00:00Z")
    val endsAt = Instant.parse("2026-10-28T14:00:00Z")
    groupSessionsRepository.saveSession(
        "host-1",
        GroupSession(
            id = "gs-1",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = endsAt,
                ),
            createdBy = "host-1",
            memberIds = listOf("test-uid", "host-1", "member-2"),
            createdAt = startsAt,
        ),
    )
    eventsRepository.saveEvent(
        PersonalEvent(
            id = "pe-1",
            details =
                EventDetails(
                    type = EventType.COURSE,
                    subject = "Physics",
                    startsAt = startsAt,
                    endsAt = endsAt,
                ),
            ownerId = "test-uid",
            createdAt = startsAt,
        )
    )

    val viewModel = createViewModel()
    testScheduler.advanceUntilIdle()

    val sessionsById = viewModel.uiState.value.sessions.associateBy { it.id }
    assertEquals(3, sessionsById["gs-1"]?.participantCount)
    assertNull(sessionsById["pe-1"]?.participantCount)
  }

  @Test
  fun openParticipantsLoadsProfilesWithHostFirstAndDismissClearsSheet() = runTest {
    authRepository.currentUser.value = UserAccount("test-uid", "alice@epfl.ch", "Alice")
    val startsAt = Instant.parse("2026-10-28T13:00:00Z")
    val endsAt = Instant.parse("2026-10-28T14:00:00Z")
    groupSessionsRepository.saveSession(
        "host-1",
        GroupSession(
            id = "gs-1",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = endsAt,
                ),
            createdBy = "host-1",
            memberIds = listOf("test-uid", "host-1"),
            createdAt = startsAt,
        ),
    )
    val fakeProfiles =
        FakeProfileRepository().apply {
          enqueue(
              "host-1",
              Result.success(
                  UserProfile(
                      uid = "host-1",
                      username = "Maya",
                      profilePictureUrl = "https://img/maya",
                  )
              ),
          )
          setUsername("test-uid", "Alice")
        }

    val viewModel = createViewModel(profileRepo = fakeProfiles)
    testScheduler.advanceUntilIdle()

    viewModel.openParticipants("gs-1")
    testScheduler.advanceUntilIdle()

    val sheet = requireNotNull(viewModel.uiState.value.participantsSheet)
    assertEquals("Algebra", sheet.sessionSubject)
    assertEquals(2, sheet.participantCount)
    assertFalse(sheet.isLoading)
    assertEquals(listOf("host-1", "test-uid"), sheet.rows.map { it.userId })
    assertTrue(sheet.rows[0].isHost)
    assertEquals("Maya", sheet.rows[0].username)
    assertEquals("https://img/maya", sheet.rows[0].profilePictureUrl)
    assertTrue(sheet.rows[1].isCurrentUser)
    assertEquals("Alice", sheet.rows[1].username)

    viewModel.dismissParticipants()
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.participantsSheet)
  }

  @Test
  fun openParticipantsMarksFailedProfileAsUnavailable() = runTest {
    authRepository.currentUser.value = UserAccount("test-uid", "alice@epfl.ch", "Alice")
    val startsAt = Instant.parse("2026-10-28T13:00:00Z")
    val endsAt = Instant.parse("2026-10-28T14:00:00Z")
    groupSessionsRepository.saveSession(
        "host-1",
        GroupSession(
            id = "gs-1",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = endsAt,
                ),
            createdBy = "host-1",
            memberIds = listOf("host-1", "test-uid"),
            createdAt = startsAt,
        ),
    )
    val fakeProfiles =
        FakeProfileRepository().apply {
          enqueue("host-1", Result.failure(RuntimeException("offline")))
          setUsername("test-uid", "Alice")
        }

    val viewModel = createViewModel(profileRepo = fakeProfiles)
    testScheduler.advanceUntilIdle()

    viewModel.openParticipants("gs-1")
    testScheduler.advanceUntilIdle()

    val sheet = requireNotNull(viewModel.uiState.value.participantsSheet)
    assertEquals(2, sheet.rows.size)
    assertTrue(sheet.rows[0].isUnavailable)
    assertNull(sheet.rows[0].username)
    assertEquals("Alice", sheet.rows[1].username)
  }

  /** The roster's Retry button reads the failed host again and shows the username. */
  @Test
  fun retryParticipantsLoadsAFailedUsername() = runTest {
    authRepository.currentUser.value = UserAccount("test-uid", "alice@epfl.ch", "Alice")
    val startsAt = Instant.parse("2026-10-28T13:00:00Z")
    groupSessionsRepository.saveSession(
        "host-1",
        GroupSession(
            id = "gs-1",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = Instant.parse("2026-10-28T14:00:00Z"),
                ),
            createdBy = "host-1",
            memberIds = listOf("host-1", "test-uid"),
            createdAt = startsAt,
        ),
    )
    val fakeProfiles =
        FakeProfileRepository().apply {
          enqueue("host-1", Result.failure(RuntimeException("offline")))
          setUsername("host-1", "Maya")
          setUsername("test-uid", "Alice")
        }
    val viewModel = createViewModel(profileRepo = fakeProfiles)
    testScheduler.advanceUntilIdle()
    viewModel.openParticipants("gs-1")
    testScheduler.advanceUntilIdle()
    assertTrue(requireNotNull(viewModel.uiState.value.participantsSheet).hasError)

    viewModel.retryParticipants()
    testScheduler.advanceUntilIdle()

    val sheet = requireNotNull(viewModel.uiState.value.participantsSheet)
    assertFalse(sheet.hasError)
    assertEquals(listOf("Maya", "Alice"), sheet.rows.map { it.username })
  }

  @Test
  fun openParticipantsIgnoresUnknownSessionAndSignOutClearsSheet() = runTest {
    authRepository.currentUser.value = UserAccount("test-uid", "alice@epfl.ch", "Alice")
    val startsAt = Instant.parse("2026-10-28T13:00:00Z")
    val endsAt = Instant.parse("2026-10-28T14:00:00Z")
    groupSessionsRepository.saveSession(
        "host-1",
        GroupSession(
            id = "gs-1",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = startsAt,
                    endsAt = endsAt,
                ),
            createdBy = "host-1",
            memberIds = listOf("host-1", "test-uid"),
            createdAt = startsAt,
        ),
    )
    val fakeProfiles =
        FakeProfileRepository().apply {
          setUsername("host-1", "Maya")
          setUsername("test-uid", "Alice")
        }

    val viewModel = createViewModel(profileRepo = fakeProfiles)
    testScheduler.advanceUntilIdle()

    viewModel.openParticipants("non-existent")
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.participantsSheet)

    viewModel.openParticipants("gs-1")
    testScheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.participantsSheet != null)

    authRepository.currentUser.value = null
    testScheduler.advanceUntilIdle()
    assertNull(viewModel.uiState.value.participantsSheet)
  }

  @Test
  fun canStartNowIsTrueOnlyForUpcomingPersonalEventsOfAnyType() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant() // 2026-10-28T12:00:00Z

    val pastEvent =
        PersonalEvent(
            id = "past",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Past",
                    startsAt = now.minus(Duration.ofHours(2)),
                    endsAt = now.minus(Duration.ofHours(1)),
                ),
            createdAt = now.minus(Duration.ofHours(3)),
        )
    val runningEvent =
        PersonalEvent(
            id = "running",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Running",
                    startsAt = now.minus(Duration.ofMinutes(30)),
                    endsAt = now.plus(Duration.ofMinutes(30)),
                ),
            createdAt = now.minus(Duration.ofHours(1)),
        )
    val exactStartEvent =
        PersonalEvent(
            id = "exact",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Exact",
                    startsAt = now,
                    endsAt = now.plus(Duration.ofHours(1)),
                ),
            createdAt = now.minus(Duration.ofHours(1)),
        )
    eventsRepository.saveEvent(pastEvent)
    eventsRepository.saveEvent(runningEvent)
    eventsRepository.saveEvent(exactStartEvent)

    EventType.entries.forEachIndexed { idx, type ->
      val start = now.plus(Duration.ofMinutes(15L + idx * 10L))
      eventsRepository.saveEvent(
          PersonalEvent(
              id = "upcoming_$idx",
              ownerId = "alice",
              details =
                  EventDetails(
                      type = type,
                      subject = if (type == EventType.OTHER) null else "Sub $idx",
                      startsAt = start,
                      endsAt = start.plus(Duration.ofMinutes(45)),
                  ),
              createdAt = now,
          )
      )
    }

    groupSessionsRepository.saveSession(
        "alice",
        GroupSession(
            id = "grp_upcoming",
            createdBy = "alice",
            memberIds = listOf("alice"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Group",
                    startsAt = now.plus(Duration.ofHours(2)),
                    endsAt = now.plus(Duration.ofHours(3)),
                ),
            createdAt = now,
        ),
    )

    val viewModel = createViewModel()
    val sessionsById = viewModel.uiState.value.sessions.associateBy { it.id }

    assertFalse(sessionsById.getValue("past").canStartNow)
    assertFalse(sessionsById.getValue("running").canStartNow)
    assertFalse(sessionsById.getValue("exact").canStartNow)
    assertFalse(sessionsById.getValue("grp_upcoming").canStartNow)
    EventType.entries.indices.forEach { idx ->
      assertTrue(
          "Expected upcoming personal event #$idx to allow Start now",
          sessionsById.getValue("upcoming_$idx").canStartNow,
      )
    }
  }

  @Test
  fun minuteTickRefreshesCanStartNowWhenUpcomingEventStarts() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    var currentInstant = Instant.parse("2026-10-28T12:00:00Z")
    val mutableClock =
        object : Clock() {
          override fun getZone(): ZoneId = this@DashboardViewModelTest.zone

          override fun withZone(zone: ZoneId): Clock = this

          override fun instant(): Instant = currentInstant
        }
    val ticks = MutableSharedFlow<Unit>()
    val scheduleUseCase =
        GetUserScheduleUseCase(
            eventsRepository = eventsRepository,
            groupSessionsRepository = groupSessionsRepository,
            clock = mutableClock,
        )
    eventsRepository.saveEvent(
        PersonalEvent(
            id = "evt_soon",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algebra",
                    startsAt = Instant.parse("2026-10-28T12:01:00Z"),
                    endsAt = Instant.parse("2026-10-28T13:01:00Z"),
                ),
            createdAt = currentInstant,
        )
    )

    val viewModel =
        createViewModel(
            scheduleUseCase = scheduleUseCase,
            clockToUse = mutableClock,
            ticks = ticks,
        )
    assertTrue(viewModel.uiState.value.sessions.single().canStartNow)

    currentInstant = Instant.parse("2026-10-28T12:01:00Z")
    ticks.emit(Unit)

    assertFalse(viewModel.uiState.value.sessions.single().canStartNow)
  }

  @Test
  fun startEventNowShiftsStartAndEndPreservingDurationFieldsAndDoesNotStartStudyLog() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    val originalStart = now.plus(Duration.ofHours(2))
    val originalEnd = originalStart.plus(Duration.ofMinutes(90))
    val tasks = listOf(EventTask("Read chapter 1"), EventTask("Solve ex 2", completedAt = now))
    val event =
        PersonalEvent(
            id = "evt_shift",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.EXERCISE_SESSION,
                    subject = "Algorithms",
                    startsAt = originalStart,
                    endsAt = originalEnd,
                    location = "BC 01",
                    description = "Bring notes",
                ),
            tasks = tasks,
            importKey = "ics-123",
            createdAt = now.minus(Duration.ofDays(1)),
            updatedAt = now.minus(Duration.ofHours(3)),
        )
    eventsRepository.saveEvent(event)

    val mockStudyLogRepo = mock<StudyLogRepository>()
    whenever(mockStudyLogRepo.observeLogs(any(), any(), any()))
        .thenReturn(flowOf(Result.success(emptyList())))

    val viewModel = createViewModel(studyLogRepo = mockStudyLogRepo)
    assertTrue(viewModel.uiState.value.sessions.single().canStartNow)
    assertTrue(viewModel.uiState.value.currentSessions.isEmpty())

    viewModel.startEventNow("evt_shift")

    val saved = eventsRepository.getEvent("alice", "evt_shift").getOrThrow()
    assertEquals(now, saved.details.startsAt)
    assertEquals(now.plus(Duration.ofMinutes(90)), saved.details.endsAt)
    assertEquals(now, saved.updatedAt)
    assertEquals(event.details.subject, saved.details.subject)
    assertEquals(event.details.type, saved.details.type)
    assertEquals(event.details.location, saved.details.location)
    assertEquals(event.details.description, saved.details.description)
    assertEquals(event.tasks, saved.tasks)
    assertEquals(event.importKey, saved.importKey)
    assertEquals(event.createdAt, saved.createdAt)

    assertFalse(viewModel.uiState.value.sessions.single().canStartNow)
    assertEquals(listOf("evt_shift"), viewModel.uiState.value.currentSessions.map { it.session.id })
    assertNull(viewModel.uiState.value.actionError)
    verify(mockStudyLogRepo, never()).startInterval(any(), any(), any())
  }

  @Test
  fun startEventNowTruncatesShiftedStartToMinutes() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val subSecondNow = Instant.parse("2026-10-28T12:00:47.123Z")
    val expectedStart = Instant.parse("2026-10-28T12:00:00Z")
    val subSecondClock = Clock.fixed(subSecondNow, zone)
    eventsRepository.saveEvent(
        PersonalEvent(
            id = "evt_truncate",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Analysis",
                    startsAt = Instant.parse("2026-10-28T14:00:00Z"),
                    endsAt = Instant.parse("2026-10-28T15:30:00Z"),
                ),
            createdAt = Instant.parse("2026-10-28T09:00:00Z"),
        )
    )
    val scheduleUseCase =
        GetUserScheduleUseCase(
            eventsRepository = eventsRepository,
            groupSessionsRepository = groupSessionsRepository,
            clock = subSecondClock,
        )
    val viewModel = createViewModel(scheduleUseCase = scheduleUseCase, clockToUse = subSecondClock)

    viewModel.startEventNow("evt_truncate")

    val saved = eventsRepository.getEvent("alice", "evt_truncate").getOrThrow()
    assertEquals(expectedStart, saved.details.startsAt)
    assertEquals(expectedStart.plus(Duration.ofMinutes(90)), saved.details.endsAt)
    assertEquals(subSecondNow, saved.updatedAt)
    assertEquals(
        listOf("evt_truncate"),
        viewModel.uiState.value.currentSessions.map { it.session.id },
    )
  }

  @Test
  fun startEventNowReschedulesNotificationsOnlyOnSuccess() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    val event =
        PersonalEvent(
            id = "evt_notif",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algorithms",
                    startsAt = now.plus(Duration.ofHours(2)),
                    endsAt = now.plus(Duration.ofHours(3)),
                ),
            createdAt = now,
        )
    eventsRepository.saveEvent(event)

    val scheduled = mutableListOf<Pair<PersonalEvent, UserPreferences>>()
    val fakeScheduler =
        object : SessionNotificationScheduler by NoOpSessionNotificationScheduler {
          override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) {
            scheduled.add(event to preferences)
          }
        }

    var shouldFail = true
    val controllableEventsRepo =
        object : EventsRepository by eventsRepository {
          override suspend fun saveEvent(event: PersonalEvent): Result<Unit> =
              if (shouldFail) Result.failure(RuntimeException("offline"))
              else eventsRepository.saveEvent(event)
        }

    val viewModel =
        createViewModel(
            eventsRepo = controllableEventsRepo,
            scheduler = fakeScheduler,
        )

    viewModel.startEventNow("evt_notif")
    assertTrue("Failed save must not reschedule notifications", scheduled.isEmpty())

    shouldFail = false
    viewModel.startEventNow("evt_notif")

    assertEquals(1, scheduled.size)
    val (rescheduledEvent, prefs) = scheduled.single()
    assertEquals("evt_notif", rescheduledEvent.id)
    assertEquals(now, rescheduledEvent.details.startsAt)
    assertEquals(now.plus(Duration.ofHours(1)), rescheduledEvent.details.endsAt)
    assertEquals("alice", prefs.userId)
  }

  @Test
  fun startEventNowIgnoresUnknownEvent() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val spyEventsRepo = mock<EventsRepository>()
    whenever(spyEventsRepo.observeEvents(any(), any(), any())).thenAnswer {
      eventsRepository.observeEvents(it.getArgument(0), it.getArgument(1), it.getArgument(2))
    }
    val viewModel = createViewModel(eventsRepo = spyEventsRepo)

    viewModel.startEventNow("unknown")

    verify(spyEventsRepo, never()).saveEvent(any())
    assertNull(viewModel.uiState.value.actionError)
  }

  @Test
  fun startEventNowIgnoresGroupSession() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    groupSessionsRepository.saveSession(
        "alice",
        GroupSession(
            id = "grp_1",
            createdBy = "alice",
            memberIds = listOf("alice"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Group",
                    startsAt = now.plus(Duration.ofHours(1)),
                    endsAt = now.plus(Duration.ofHours(2)),
                ),
            createdAt = now,
        ),
    )
    val spyEventsRepo = mock<EventsRepository>()
    whenever(spyEventsRepo.observeEvents(any(), any(), any())).thenAnswer {
      eventsRepository.observeEvents(it.getArgument(0), it.getArgument(1), it.getArgument(2))
    }
    val viewModel = createViewModel(eventsRepo = spyEventsRepo)

    viewModel.startEventNow("grp_1")

    verify(spyEventsRepo, never()).saveEvent(any())
    assertNull(viewModel.uiState.value.actionError)
  }

  @Test
  fun startEventNowIgnoresAlreadyStartedEvent() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    eventsRepository.saveEvent(
        PersonalEvent(
            id = "started",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Started",
                    startsAt = now.minus(Duration.ofMinutes(10)),
                    endsAt = now.plus(Duration.ofMinutes(50)),
                ),
            createdAt = now.minus(Duration.ofHours(1)),
        )
    )
    val spyEventsRepo = mock<EventsRepository>()
    whenever(spyEventsRepo.observeEvents(any(), any(), any())).thenAnswer {
      eventsRepository.observeEvents(it.getArgument(0), it.getArgument(1), it.getArgument(2))
    }
    val viewModel = createViewModel(eventsRepo = spyEventsRepo)

    viewModel.startEventNow("started")

    verify(spyEventsRepo, never()).saveEvent(any())
    assertNull(viewModel.uiState.value.actionError)
  }

  @Test
  fun startEventNowIgnoresWhenSignedOut() = runTest {
    authRepository.currentUser.value = null
    val spyEventsRepo = mock<EventsRepository>()
    val viewModel = createViewModel(eventsRepo = spyEventsRepo)

    viewModel.startEventNow("any_event")

    verify(spyEventsRepo, never()).saveEvent(any())
    assertNull(viewModel.uiState.value.actionError)
  }

  @Test
  fun startEventNowFailureSetsActionErrorAndAllowsRetry() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    val originalStart = now.plus(Duration.ofHours(1))
    val originalEnd = now.plus(Duration.ofHours(2))
    val event =
        PersonalEvent(
            id = "evt_fail",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.COURSE,
                    subject = "Networks",
                    startsAt = originalStart,
                    endsAt = originalEnd,
                ),
            createdAt = now,
        )
    eventsRepository.saveEvent(event)

    val mockEventsRepo = mock<EventsRepository>()
    whenever(mockEventsRepo.observeEvents(any(), any(), any())).thenAnswer {
      eventsRepository.observeEvents(it.getArgument(0), it.getArgument(1), it.getArgument(2))
    }
    whenever(mockEventsRepo.saveEvent(any()))
        .thenReturn(Result.failure(RuntimeException("save failed")))

    val viewModel = createViewModel(eventsRepo = mockEventsRepo)
    viewModel.startEventNow("evt_fail")

    assertEquals(DashboardActionError.START_EVENT_NOW_FAILED, viewModel.uiState.value.actionError)
    assertEquals(
        originalStart,
        eventsRepository.getEvent("alice", "evt_fail").getOrThrow().details.startsAt,
    )

    viewModel.clearActionError()
    whenever(mockEventsRepo.saveEvent(any())).thenAnswer { invocation ->
      val savedEvent = invocation.getArgument<PersonalEvent>(0)
      kotlinx.coroutines.runBlocking { eventsRepository.saveEvent(savedEvent) }
    }
    viewModel.startEventNow("evt_fail")

    verify(mockEventsRepo, times(2)).saveEvent(any())
    val retried = eventsRepository.getEvent("alice", "evt_fail").getOrThrow()
    assertEquals(now, retried.details.startsAt)
    assertEquals(now.plus(Duration.ofHours(1)), retried.details.endsAt)
    assertEquals(listOf("evt_fail"), viewModel.uiState.value.currentSessions.map { it.session.id })
  }

  @Test
  fun startEventNowIgnoresDoubleTapWhileSaveInFlight() = runTest {
    authRepository.currentUser.value = UserAccount("alice", "alice@epfl.ch", "Alice")
    val now = clock.instant()
    val event =
        PersonalEvent(
            id = "evt_inflight",
            ownerId = "alice",
            details =
                EventDetails(
                    type = EventType.LAB,
                    subject = "SwEnt",
                    startsAt = now.plus(Duration.ofHours(1)),
                    endsAt = now.plus(Duration.ofHours(2)),
                ),
            createdAt = now,
        )
    eventsRepository.saveEvent(event)

    val firstSave = CompletableDeferred<Result<Unit>>()
    var saveCount = 0
    val controlledEventsRepo =
        object : EventsRepository by eventsRepository {
          override suspend fun saveEvent(event: PersonalEvent): Result<Unit> {
            saveCount++
            return if (saveCount == 1) firstSave.await() else eventsRepository.saveEvent(event)
          }
        }

    val viewModel = createViewModel(eventsRepo = controlledEventsRepo)
    viewModel.startEventNow("evt_inflight")
    viewModel.startEventNow("evt_inflight")

    assertEquals(1, saveCount)

    firstSave.complete(Result.failure(RuntimeException("transient")))
    assertEquals(DashboardActionError.START_EVENT_NOW_FAILED, viewModel.uiState.value.actionError)

    viewModel.clearActionError()
    viewModel.startEventNow("evt_inflight")
    assertEquals(2, saveCount)
    assertEquals(
        now,
        eventsRepository.getEvent("alice", "evt_inflight").getOrThrow().details.startsAt,
    )
  }

  @Test
  fun factoryCreatesDashboardViewModel() {
    val factory =
        DashboardViewModelFactory(
            authRepository,
            getUserScheduleUseCase,
            preferencesRepository,
            clock,
            MutableSharedFlow(),
        )
    val vm = factory.create(DashboardViewModel::class.java)
    assertTrue(vm is DashboardViewModel)

    assertThrows(IllegalArgumentException::class.java) {
      factory.create(String::class.java as Any as Class<DashboardViewModel>)
    }
  }

  private class FakePreferencesRepository : PreferencesRepository {
    override suspend fun getPreferences(
        userId: String
    ): Result<com.android.sample.model.preferences.UserPreferences?> = Result.success(null)

    override suspend fun savePreferences(
        preferences: com.android.sample.model.preferences.UserPreferences
    ): Result<Unit> = Result.success(Unit)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private class ThrowingStateFlow : StateFlow<UserAccount?> {
    override val replayCache: List<UserAccount?>
      get() = emptyList()

    override val value: UserAccount?
      get() = null

    override suspend fun collect(collector: FlowCollector<UserAccount?>): Nothing {
      throw RuntimeException("Combine flow crash")
    }
  }
}
