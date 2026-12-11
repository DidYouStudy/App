// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.eventplanning

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.groupsession.InMemoryGroupSessionsRepository
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Tests the "Your comment" state of [EventDetailsViewModel] (plan rows B1–B9): shown only for past
 * personal events of the signed-in user, kept live from the study log, and cleared on reload or
 * delete.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailsViewModelCommentTest {
  private val testDispatcher = UnconfinedTestDispatcher()
  private val now = Instant.parse("2026-11-02T10:00:00Z")
  private val clock = Clock.fixed(now, ZoneId.of("Europe/Berlin"))
  private val currentUser = MutableStateFlow<UserAccount?>(UserAccount(OWNER, null, null, null))
  private lateinit var authRepository: AuthRepository
  private lateinit var eventsRepository: EventsRepository
  private val groupSessions = InMemoryGroupSessionsRepository()
  private val studyLog = CountingStudyLogRepository(InMemoryStudyLogRepository())

  /** Counts log observations per event, so a test can prove a log was never read. */
  private class CountingStudyLogRepository(private val delegate: StudyLogRepository) :
      StudyLogRepository by delegate {
    val observed = mutableListOf<String>()
    var failObserve = false
    var throwObserve = false
    var fixedLog: StudyLog? = null

    override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> {
      if (failObserve) return flowOf(Result.failure(IllegalStateException("denied")))
      if (throwObserve) return flow { throw IllegalStateException("stream broke") }
      fixedLog?.let {
        return flowOf(Result.success(it))
      }
      return delegate.observeLog(ownerId, eventId).onStart { observed += eventId }
    }
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = mock()
    whenever(authRepository.currentUser).thenReturn(currentUser)
    eventsRepository = mock()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
      EventDetailsViewModel(
          authRepository,
          eventsRepository,
          groupSessions,
          FakeProfileRepository(),
          studyLog,
          clock,
      )

  private fun details(endsAt: Instant) =
      EventDetails(
          type = EventType.STUDY_SESSION,
          subject = "Algebra",
          startsAt = endsAt.minusSeconds(3600),
          endsAt = endsAt,
      )

  private suspend fun personalEvent(id: String, endsAt: Instant): PersonalEvent {
    val event =
        PersonalEvent(id = id, ownerId = OWNER, details = details(endsAt), createdAt = endsAt)
    whenever(eventsRepository.getEvent(OWNER, id)).thenReturn(Result.success(event))
    return event
  }

  private suspend fun saveComment(event: PersonalEvent, comment: String?) {
    studyLog
        .saveComment(
            OWNER,
            StudyLogTarget(
                eventId = event.id,
                eventType = event.details.type,
                subject = event.details.subject,
                plannedStart = event.details.startsAt,
                plannedEnd = event.details.endsAt,
            ),
            comment,
        )
        .getOrThrow()
  }

  // B1
  @Test
  fun pastPersonalEvent_withComment_showsIt() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    saveComment(event, "Good")
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(EventCommentState.Shown("Good"), viewModel.uiState.value.comment)
  }

  // B2
  @Test
  fun pastPersonalEvent_withoutLog_showsEmpty() = runTest {
    personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(EventCommentState.Shown(null), viewModel.uiState.value.comment)
  }

  // B3
  @Test
  fun eventEndingExactlyNow_countsAsPast() = runTest {
    personalEvent(PAST_ID, now)
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(EventCommentState.Shown(null), viewModel.uiState.value.comment)
  }

  // B4
  @Test
  fun eventEndingOneSecondLater_hidesTheSection() = runTest {
    personalEvent(UPCOMING_ID, now.plusSeconds(1))
    val viewModel = createViewModel()

    viewModel.loadEvent(UPCOMING_ID)

    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
    assertEquals(emptyList<String>(), studyLog.observed)
  }

  // B5
  @Test
  fun pastGroupSession_hidesTheSectionAndNeverReadsALog() = runTest {
    val session =
        GroupSession(
            id = SESSION_ID,
            createdBy = OWNER,
            memberIds = listOf(OWNER),
            details = details(now.minusSeconds(60)),
            createdAt = now.minusSeconds(7200),
        )
    groupSessions.saveSession(OWNER, session).getOrThrow()
    val viewModel = createViewModel()

    viewModel.loadEvent(SESSION_ID, EventKind.GROUP_SESSION)

    assertEquals(session.id, viewModel.uiState.value.event?.id)
    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
    assertEquals(emptyList<String>(), studyLog.observed)
  }

  // B6
  @Test
  fun logFailure_showsTheCommentErrorAndKeepsTheEvent() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    studyLog.failObserve = true
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(event, viewModel.uiState.value.event)
    assertEquals(EventCommentState.LoadFailed, viewModel.uiState.value.comment)
    assertEquals(null, viewModel.uiState.value.error)
  }

  // B7
  @Test
  fun commentSavedLater_updatesTheSectionWithoutReload() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)

    saveComment(event, "New")

    assertEquals(EventCommentState.Shown("New"), viewModel.uiState.value.comment)
  }

  // B8
  @Test
  fun loadingAnUpcomingEvent_stopsFollowingThePreviousLog() = runTest {
    val past = personalEvent(PAST_ID, now.minusSeconds(60))
    personalEvent(UPCOMING_ID, now.plusSeconds(3600))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)

    viewModel.loadEvent(UPCOMING_ID, refresh = true)
    saveComment(past, "Late write")

    assertEquals(UPCOMING_ID, viewModel.uiState.value.event?.id)
    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // B8 (refresh of the same event keeps one live observation)
  @Test
  fun refreshingThePastEvent_keepsTheCommentLive() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)

    viewModel.loadEvent(PAST_ID, refresh = true)
    saveComment(event, "After refresh")

    assertEquals(EventCommentState.Shown("After refresh"), viewModel.uiState.value.comment)
  }

  // B19 (review F1): Edit event moved the end into the future, then Details refreshes
  @Test
  fun refreshAfterTheEventMovedIntoTheFuture_hidesTheSection() = runTest {
    val past = personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)
    personalEvent(PAST_ID, now.plusSeconds(3600))

    viewModel.loadEvent(PAST_ID, refresh = true)
    saveComment(past, "Late write")

    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // B20 (review F1): signing out while the section is shown hides it for good
  @Test
  fun signingOutWhileShown_hidesTheSection() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)

    currentUser.value = null
    saveComment(event, "After sign-out")

    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // B21 (review F2): refreshing the same past event keeps the comment on screen while it loads
  @Test
  fun refreshingThePastEvent_keepsTheCommentWhileLoading() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    saveComment(event, "Good")
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.getEvent(OWNER, PAST_ID)).doSuspendableAnswer {
      gate.await()
      Result.success(event)
    }

    viewModel.loadEvent(PAST_ID, refresh = true)
    val whileLoading = viewModel.uiState.value.comment
    gate.complete(Unit)

    assertEquals(EventCommentState.Shown("Good"), whileLoading)
    assertEquals(EventCommentState.Shown("Good"), viewModel.uiState.value.comment)
  }

  // B22 (cold read): the log flow throws instead of emitting a failure
  @Test
  fun logFlowThrows_showsTheCommentError() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    studyLog.throwObserve = true
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(event, viewModel.uiState.value.event)
    assertEquals(EventCommentState.LoadFailed, viewModel.uiState.value.comment)
  }

  // B23 (cold read): a failed refresh removes the section and stops following the log
  @Test
  fun failedRefresh_hidesTheSection() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)
    whenever(eventsRepository.getEvent(OWNER, PAST_ID))
        .thenReturn(Result.failure(EventsException(EventsError.STORAGE_FAILURE)))

    viewModel.loadEvent(PAST_ID, refresh = true)
    saveComment(event, "Late write")

    assertEquals(null, viewModel.uiState.value.event)
    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // B24 (cold read): a blank stored comment counts as no comment
  @Test
  fun blankStoredComment_showsEmpty() = runTest {
    val event = personalEvent(PAST_ID, now.minusSeconds(60))
    studyLog.fixedLog =
        StudyLog(
            eventId = event.id,
            eventType = event.details.type,
            subject = event.details.subject,
            plannedStart = event.details.startsAt,
            plannedEnd = event.details.endsAt,
            comment = "   ",
        )
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(EventCommentState.Shown(null), viewModel.uiState.value.comment)
  }

  // B25 (cold read): edited into the future, no state ever pairs the future event with a comment
  @Test
  fun refreshIntoTheFuture_neverShowsTheCommentWithTheFutureEvent() = runTest {
    // A standard Main dispatcher lets the unconfined collector receive every update as it happens.
    // Under the class's unconfined Main, back-to-back updates are merged and only the last is seen.
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val past = personalEvent(PAST_ID, now.minusSeconds(60))
    saveComment(past, "Good")
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)
    advanceUntilIdle()
    assertEquals(EventCommentState.Shown("Good"), viewModel.uiState.value.comment)
    val states = mutableListOf<EventDetailsUiState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.toList(states)
    }
    personalEvent(PAST_ID, now.plusSeconds(3600))

    viewModel.loadEvent(PAST_ID, refresh = true)
    advanceUntilIdle()

    val futureWithComment = states.filter {
      val endsAt = (it.event as? PersonalEvent)?.details?.endsAt
      endsAt != null && endsAt > now && it.comment != EventCommentState.Hidden
    }
    assertTrue(
        "states pairing the future event with a comment: $futureWithComment",
        futureWithComment.isEmpty(),
    )
    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // B9
  @Test
  fun deletingTheEvent_hidesTheSection() = runTest {
    personalEvent(PAST_ID, now.minusSeconds(60))
    whenever(eventsRepository.deleteEvent(OWNER, PAST_ID)).thenReturn(Result.success(Unit))
    val viewModel = createViewModel()
    viewModel.loadEvent(PAST_ID)

    viewModel.deleteEvent()

    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
  }

  // AC2: signed out
  @Test
  fun signedOut_hidesTheSection() = runTest {
    personalEvent(PAST_ID, now.minusSeconds(60))
    currentUser.value = null
    val viewModel = createViewModel()

    viewModel.loadEvent(PAST_ID)

    assertEquals(EventCommentState.Hidden, viewModel.uiState.value.comment)
    assertEquals(emptyList<String>(), studyLog.observed)
  }

  private companion object {
    const val OWNER = "user123"
    const val PAST_ID = "past-event"
    const val UPCOMING_ID = "upcoming-event"
    const val SESSION_ID = "session-1"
  }
}
