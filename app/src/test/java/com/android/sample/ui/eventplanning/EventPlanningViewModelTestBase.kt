// Co-authored-by: Copilot
// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.eventplanning

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.connectivity.ConnectivityObserver
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.event.SubjectCatalogFirestoreMapper
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.location.CampusLocationRepository
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.SessionNotificationScheduler
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.SubjectDecision
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.TrackedSubjectRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

/** Shared fixtures and lifecycle setup for the event-planning ViewModel unit tests. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class EventPlanningViewModelTestBase {
  protected val testDispatcher = UnconfinedTestDispatcher()
  protected val currentUserFlow = MutableStateFlow<UserAccount?>(null)
  protected lateinit var authRepository: AuthRepository
  protected lateinit var eventsRepository: EventsRepository
  protected lateinit var groupSessionsRepository: GroupSessionsRepository
  protected val preferencesRepository: PreferencesRepository by lazy {
    mock(PreferencesRepository::class.java).also {
      runBlocking {
        `when`(it.getPreferences(any()))
            .thenReturn(
                Result.success(UserPreferences(userId = "user123", sessionLengthMinutes = 60))
            )
      }
    }
  }

  /** Stubbed to return no locations by default; tests that need specific results re-stub it. */
  protected val campusLocationRepository: CampusLocationRepository by lazy {
    mock(CampusLocationRepository::class.java).also {
      runBlocking { `when`(it.search(any())).thenReturn(Result.success(emptyList())) }
    }
  }

  /**
   * Stubbed with the shared fixture subjects ("Algebra", "CompSec") already decided as untracked so
   * existing save/edit tests complete immediately without triggering the unseen-subject prompt or
   * altering `recommendedSubjects`. Tests that verify the prompt override this repository.
   */
  protected val trackedSubjectRepository: TrackedSubjectRepository by lazy {
    val defaultDecisions =
        SubjectDecisions(
            mapOf(
                SubjectCatalogFirestoreMapper.key("Algebra") to
                    SubjectDecision(spelling = "Algebra", tracked = false),
                SubjectCatalogFirestoreMapper.key("CompSec") to
                    SubjectDecision(spelling = "CompSec", tracked = false),
            )
        )
    mock(TrackedSubjectRepository::class.java).also {
      runBlocking {
        `when`(it.observeDecisions(any())).thenReturn(flowOf(Result.success(defaultDecisions)))
      }
    }
  }

  protected val zone = ZoneId.of("Europe/Berlin")
  protected val now = Instant.parse("2026-10-27T06:00:00Z")
  protected val clock = Clock.fixed(now, zone)
  protected val date = LocalDate.of(2026, 10, 27)
  protected val startTime = LocalTime.of(9, 0)
  protected val endTime = LocalTime.of(11, 0)
  protected val startsAt = Instant.parse("2026-10-27T08:00:00Z")
  protected val endsAt = Instant.parse("2026-10-27T10:00:00Z")
  protected val tasks = listOf(EventTask("Solve exercises 12, 13"))

  /** Installs the test dispatcher used by ViewModel's viewModelScope. */
  @Before
  fun setMainDispatcher() {
    Dispatchers.setMain(testDispatcher)
  }

  /** Restores the process main dispatcher after each test. */
  @After
  fun resetMainDispatcher() {
    Dispatchers.resetMain()
  }

  /**
   * Starts collecting the ViewModel's UI state for the rest of the test, like the screen does.
   * Connectivity is tracked only while the state is observed, so tests that read
   * [EventPlanningUiState.isOffline] must call this first.
   */
  protected fun TestScope.observeState(viewModel: EventPlanningViewModel): Job =
      backgroundScope.launch(testDispatcher) { viewModel.uiState.collect {} }

  /** Creates an account with no optional profile fields. */
  protected fun account(uid: String) =
      UserAccount(uid = uid, email = null, displayName = null, photoUrl = null)

  /** Creates a ViewModel backed by the repositories configured by the test. */
  protected fun createViewModel(
      authRepo: AuthRepository = authRepository,
      eventsRepo: EventsRepository = eventsRepository,
      campusLocationRepo: CampusLocationRepository = campusLocationRepository,
      groupSessionsRepo: GroupSessionsRepository = groupSessionsRepository,
      clk: Clock = clock,
      prefsRepo: PreferencesRepository = preferencesRepository,
      trackedSubjectRepo: TrackedSubjectRepository = trackedSubjectRepository,
      connectivityObserver: ConnectivityObserver? = null,
      notificationScheduler: SessionNotificationScheduler? = null,
      savedSignal: EventSavedSignal = EventSavedSignal(),
  ) =
      EventPlanningViewModel(
          authRepo,
          eventsRepo,
          campusLocationRepo,
          groupSessionsRepo,
          clk,
          prefsRepo,
          trackedSubjectRepo,
          connectivityObserver,
          notificationScheduler,
          savedSignal,
      )

  /** Returns the sessions passed to saveSession after verifying the expected number of saves. */
  protected suspend fun savedSessions(count: Int = 1): List<GroupSession> {
    val captor = argumentCaptor<GroupSession>()
    verify(groupSessionsRepository, times(count)).saveSession(any(), captor.capture())
    return captor.allValues
  }

  /** Fills a valid study-session form using the shared Berlin date and time fixtures. */
  protected fun EventPlanningViewModel.fillValidForm(
      date: LocalDate = this@EventPlanningViewModelTestBase.date,
      start: LocalTime = this@EventPlanningViewModelTestBase.startTime,
      end: LocalTime = this@EventPlanningViewModelTestBase.endTime,
  ) {
    setType(EventType.STUDY_SESSION)
    setSubject("Algebra")
    setDate(date)
    setStartTime(start)
    setEndTime(end)
  }

  /** Returns the events passed to saveEvent after verifying the expected number of saves. */
  protected suspend fun savedEvents(count: Int = 1): List<PersonalEvent> {
    val captor = argumentCaptor<PersonalEvent>()
    verify(eventsRepository, times(count)).saveEvent(captor.capture())
    return captor.allValues
  }

  /** Verifies that no event was passed to saveEvent. */
  protected suspend fun assertNothingSaved() {
    verify(eventsRepository, never()).saveEvent(any())
  }
}
