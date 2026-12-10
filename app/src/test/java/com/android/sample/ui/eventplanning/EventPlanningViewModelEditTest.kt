// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.eventplanning

import com.android.sample.model.connectivity.ConnectionLostException
import com.android.sample.model.connectivity.FakeConnectivityObserver
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.studylog.StudyLogLimits
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * Tests of loading, editing, deleting and the next-day rule for end times. Adding (without the
 * next-day rule), the form, tasks and subject suggestions are covered by
 * [EventPlanningViewModelTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventPlanningViewModelEditTest : EventPlanningViewModelTestBase() {

  private val subjectFlows = mutableMapOf<String, MutableStateFlow<Result<List<String>>>>()
  private var idCounter = 0

  private val createdAt = Instant.parse("2026-10-20T09:00:00Z")

  @Before
  fun setUp() {
    authRepository = mock()
    eventsRepository = mock()
    groupSessionsRepository = mock()
    whenever(authRepository.currentUser).thenReturn(currentUserFlow)
    whenever(eventsRepository.observeSubjects(any())).thenAnswer {
      subjectsOf(it.getArgument<String>(0))
    }
    whenever(eventsRepository.newEventId()).thenAnswer { "new-event-${++idCounter}" }
    whenever(groupSessionsRepository.newSessionId()).thenAnswer { "new-session-${++idCounter}" }
    runBlocking {
      whenever(eventsRepository.saveEvent(any())).thenReturn(Result.success(Unit))
      whenever(eventsRepository.getEvent(any(), any()))
          .thenReturn(Result.failure(EventsException(EventsError.NOT_FOUND)))
      whenever(eventsRepository.deleteEvent(any(), any())).thenReturn(Result.success(Unit))
      whenever(groupSessionsRepository.saveSession(any(), any())).thenReturn(Result.success(Unit))
      whenever(groupSessionsRepository.getSession(any()))
          .thenReturn(Result.failure(EventsException(EventsError.NOT_FOUND)))
      whenever(groupSessionsRepository.deleteSession(any(), any())).thenReturn(Result.success(Unit))
    }
    currentUserFlow.value = account("user123")
  }

  /** The subject suggestions the mocked repository emits for [ownerId]; tests can change them. */
  private fun subjectsOf(ownerId: String) =
      subjectFlows.getOrPut(ownerId) { MutableStateFlow(Result.success(emptyList())) }

  private fun storedEvent(
      id: String = "stored-1",
      type: EventType = EventType.LAB,
      subject: String? = "CompSec",
      location: String? = "INF 1",
      description: String? = "Bring laptop",
      startsAt: Instant = this.startsAt,
      endsAt: Instant = this.endsAt,
      tasks: List<EventTask> = this.tasks,
  ) =
      PersonalEvent(
          id = id,
          ownerId = "user123",
          details =
              EventDetails(
                  type = type,
                  subject = subject,
                  startsAt = startsAt,
                  endsAt = endsAt,
                  location = location,
                  description = description,
              ),
          createdAt = createdAt,
          updatedAt = createdAt,
          tasks = tasks,
      )

  /** A view model with the stored event already loaded into its form. */
  private suspend fun loadedViewModel(
      event: PersonalEvent = storedEvent()
  ): EventPlanningViewModel {
    whenever(eventsRepository.getEvent("user123", event.id)).thenReturn(Result.success(event))
    val viewModel = createViewModel()
    viewModel.loadEvent(event.id)
    return viewModel
  }

  // ---------------------------------------------------------------- loadEvent

  @Test
  fun loadEvent_fillsFormFromStoredEventInLocalTime() = runTest {
    val viewModel = loadedViewModel()

    val state = viewModel.uiState.value
    assertEquals(EventType.LAB, state.type)
    assertEquals("CompSec", state.subject)
    assertEquals(LocalDate.of(2026, 10, 27), state.date)
    assertEquals(LocalTime.of(9, 0), state.startTime)
    assertEquals(LocalTime.of(11, 0), state.endTime)
    assertEquals("INF 1", state.location)
    assertEquals("Bring laptop", state.description)
    assertEquals(tasks, state.tasks)
    assertTrue(state.isEditing)
    assertFalse(state.isLoading)
    assertNull(state.error)
  }

  /** Loading an over-limit description through the edit path keeps all 600 characters. */
  @Test
  fun loadEvent_keeps600CharacterDescription() = runTest {
    val description = "a".repeat(600)
    val viewModel = loadedViewModel(storedEvent(description = description))

    assertEquals(description, viewModel.uiState.value.description)
  }

  /** Loading an over-limit subject through the edit path keeps all 150 characters. */
  @Test
  fun loadEvent_keeps150CharacterSubject() = runTest {
    val subject = "a".repeat(150)
    val viewModel = loadedViewModel(storedEvent(subject = subject))

    assertEquals(subject, viewModel.uiState.value.subject)
  }

  /**
   * Loading an event with more than [StudyLogLimits.MAX_TASKS] tasks preserves all existing tasks,
   * reports [EventPlanningUiState.isTaskLimitReached], and ignores further [addTask] calls.
   */
  @Test
  fun loadEvent_keepsOverLimitTasksAndIgnoresAddTask() = runTest {
    val overLimitTasks = List(StudyLogLimits.MAX_TASKS + 3) { EventTask("Task $it") }
    val viewModel = loadedViewModel(storedEvent(tasks = overLimitTasks))

    assertTrue(viewModel.uiState.value.isTaskLimitReached)
    assertEquals(overLimitTasks, viewModel.uiState.value.tasks)

    viewModel.addTask("Extra task")

    assertEquals(overLimitTasks, viewModel.uiState.value.tasks)
    assertTrue(viewModel.uiState.value.isTaskLimitReached)
  }

  @Test
  fun loadEvent_eventWithoutOptionalFields_fillsEmptyStrings() = runTest {
    val viewModel =
        loadedViewModel(
            storedEvent(type = EventType.OTHER, subject = null, location = null, description = null)
        )

    val state = viewModel.uiState.value
    assertEquals("", state.subject)
    assertEquals("", state.location)
    assertEquals("", state.description)
    assertTrue(state.isEditing)
  }

  @Test
  fun loadEvent_withoutSignedInUser_reportsErrorAndDoesNotLoad() = runTest {
    currentUserFlow.value = null
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")

    assertEquals(EventPlanningError.NO_SIGNED_IN_USER, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
    verify(eventsRepository, never()).getEvent(any(), any())
  }

  @Test
  fun loadEvent_unknownId_reportsEventNotFound() = runTest {
    val viewModel = createViewModel()

    viewModel.loadEvent("missing")

    val state = viewModel.uiState.value
    assertEquals(EventPlanningError.EVENT_NOT_FOUND, state.error)
    assertFalse(state.isEditing)
    assertFalse(state.isLoading)
  }

  @Test
  fun loadEvent_otherFailure_setsFailedToLoadEventError() = runTest {
    whenever(eventsRepository.getEvent(any(), any()))
        .thenReturn(Result.failure(RuntimeException(null as String?)))
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")

    assertEquals(EventPlanningError.FAILED_TO_LOAD_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun loadEvent_repositoryThrows_setsFailedToLoadEventError() = runTest {
    whenever(eventsRepository.getEvent(any(), any())).thenThrow(IllegalStateException("boom"))
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")

    assertEquals(EventPlanningError.FAILED_TO_LOAD_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun loadEvent_cancelled_isNotReportedAsErrorAndStopsLoading() = runTest {
    whenever(eventsRepository.getEvent(any(), any())).thenThrow(CancellationException("cancelled"))
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun loadEvent_isLoadingUntilTheEventArrives() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.getEvent(any(), any())).doSuspendableAnswer {
      gate.await()
      Result.success(storedEvent())
    }
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")
    assertTrue(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.isBusy)

    gate.complete(Unit)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.isEditing)
  }

  @Test
  fun loadEvent_whenAlreadyLoaded_doesNotReloadOrOverwriteEdits() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setSubject("User Edits")

    // Call loadEvent again with the same event ID
    viewModel.loadEvent("stored-1")

    // Edits are preserved and repository is not re-queried
    assertEquals("User Edits", viewModel.uiState.value.subject)
    verify(eventsRepository, times(1)).getEvent(any(), any())
  }

  @Test
  fun loadEvent_withDifferentIdWhenAlreadyLoaded_loadsTheNewEvent() = runTest {
    val secondEvent = storedEvent(id = "stored-2", subject = "Different Subject")
    whenever(eventsRepository.getEvent(any(), eq("stored-2")))
        .thenReturn(Result.success(secondEvent))

    val viewModel = loadedViewModel()
    assertEquals("CompSec", viewModel.uiState.value.subject)

    viewModel.loadEvent("stored-2")
    assertEquals("Different Subject", viewModel.uiState.value.subject)
    verify(eventsRepository, times(1)).getEvent(any(), eq("stored-2"))
  }

  @Test
  fun loadEvent_whileLoadingIsActive_ignoresConcurrentLoadRequest() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.getEvent(any(), eq("stored-1"))).doSuspendableAnswer {
      gate.await()
      Result.success(storedEvent(id = "stored-1"))
    }
    val viewModel = createViewModel()

    viewModel.loadEvent("stored-1")
    assertTrue(viewModel.uiState.value.isLoading)

    // Second call while loading is in progress
    viewModel.loadEvent("stored-2")

    gate.complete(Unit)
    advanceUntilIdle()

    // Second call was ignored, only stored-1 was fetched
    verify(eventsRepository, times(1)).getEvent(any(), any())
    verify(eventsRepository, never()).getEvent(any(), eq("stored-2"))
  }

  // ---------------------------------------------------------------- editEvent

  @Test
  fun editEvent_withoutLoadedEvent_reportsErrorAndDoesNotSave() = runTest {
    val viewModel = createViewModel()

    viewModel.editEvent()

    assertEquals(EventPlanningError.NO_EVENT_TO_EDIT, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Editing an event whose original schedule produces invalid details reports INVALID_EVENT. */
  @Test
  fun editEvent_invalidDetails_reportsInvalidEventError() = runTest {
    val invalidDetails: EventDetails = mock()
    whenever(invalidDetails.type).thenReturn(EventType.STUDY_SESSION)
    whenever(invalidDetails.subject).thenReturn("Algebra")
    whenever(invalidDetails.startsAt).thenReturn(now.plusSeconds(3600))
    whenever(invalidDetails.endsAt).thenReturn(now)
    val invalidEvent = PersonalEvent("stored-1", "user123", invalidDetails, createdAt)

    val viewModel = loadedViewModel(invalidEvent)
    viewModel.editEvent()

    assertEquals(EventPlanningError.INVALID_EVENT, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Editing an event with a missing date reports REQUIRED_FIELDS_MISSING. */
  @Test
  fun editEvent_missingDate_reportsRequiredFieldsError() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setDate(null)

    viewModel.editEvent()

    assertEquals(EventPlanningError.REQUIRED_FIELDS_MISSING, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Editing an event with a missing start time reports REQUIRED_FIELDS_MISSING. */
  @Test
  fun editEvent_missingStartTime_reportsRequiredFieldsError() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setStartTime(null)

    viewModel.editEvent()

    assertEquals(EventPlanningError.REQUIRED_FIELDS_MISSING, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Editing an event with a missing end time reports REQUIRED_FIELDS_MISSING. */
  @Test
  fun editEvent_missingEndTime_reportsRequiredFieldsError() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setEndTime(null)

    viewModel.editEvent()

    assertEquals(EventPlanningError.REQUIRED_FIELDS_MISSING, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Editing an event after user signs out reports NO_SIGNED_IN_USER. */
  @Test
  fun editEvent_userSignsOutAfterLoading_reportsErrorAndDoesNotSave() = runTest {
    val viewModel = loadedViewModel()
    currentUserFlow.value = null

    viewModel.editEvent()

    assertEquals(EventPlanningError.NO_SIGNED_IN_USER, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  /** Repository exception during edit sets FAILED_TO_EDIT_EVENT. */
  @Test
  fun editEvent_repositoryThrows_setsFailedToEditEventError() = runTest {
    whenever(eventsRepository.saveEvent(any())).thenThrow(IllegalStateException("boom"))
    val viewModel = loadedViewModel()

    viewModel.editEvent()

    assertEquals(EventPlanningError.FAILED_TO_EDIT_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Cancellation during edit is ignored without setting error. */
  @Test
  fun editEvent_cancelled_isNotReportedAsErrorAndStopsSaving() = runTest {
    whenever(eventsRepository.saveEvent(any())).thenThrow(CancellationException("cancelled"))
    val viewModel = loadedViewModel()

    viewModel.editEvent()

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Concurrent edit call while saving is ignored. */
  @Test
  fun editEvent_whileSaving_isIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.saveEvent(any())).doSuspendableAnswer {
      gate.await()
      Result.success(Unit)
    }
    val viewModel = loadedViewModel()

    viewModel.editEvent()
    assertTrue(viewModel.uiState.value.isSaving)

    viewModel.editEvent()
    verify(eventsRepository, times(1)).saveEvent(any())

    gate.complete(Unit)
    advanceUntilIdle()
  }

  /** Calling setEventKind while editing resets form and clears editing state. */
  @Test
  fun setEventKind_whileEditingSameKind_resetsFormAndClearsEditingState() = runTest {
    val viewModel = loadedViewModel()
    assertTrue(viewModel.uiState.value.isEditing)

    viewModel.setEventKind(EventKind.PERSONAL)

    assertFalse(viewModel.uiState.value.isEditing)
    assertEquals("", viewModel.uiState.value.subject)
  }

  /** Loading an event with a blank ID is ignored. */
  @Test
  fun loadEvent_blankId_doesNothing() = runTest {
    val viewModel = createViewModel()

    viewModel.loadEvent("")

    assertFalse(viewModel.uiState.value.isLoading)
    verify(eventsRepository, never()).getEvent(any(), any())
  }

  /** Exception when loading a group session sets FAILED_TO_LOAD_EVENT. */
  @Test
  fun loadEvent_groupSession_throwsException_reportsError() = runTest {
    whenever(groupSessionsRepository.getSession(any())).thenThrow(IllegalStateException("db error"))
    val viewModel = createViewModel()

    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    assertEquals(EventPlanningError.FAILED_TO_LOAD_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Cancellation when loading a group session stops loading without error. */
  @Test
  fun loadEvent_groupSession_cancelled_stopsLoadingWithoutError() = runTest {
    whenever(groupSessionsRepository.getSession(any()))
        .thenThrow(CancellationException("cancelled"))
    val viewModel = createViewModel()

    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /** Editing a group session while offline sets OFFLINE error. */
  @Test
  fun editEvent_groupSession_offline_reportsOfflineError() = runTest {
    val initial =
        GroupSession(
            id = "session-1",
            createdBy = "user123",
            memberIds = listOf("user123"),
            details = EventDetails(EventType.STUDY_SESSION, "Subject", startsAt, endsAt),
            createdAt = createdAt,
        )
    whenever(groupSessionsRepository.getSession("session-1")).thenReturn(Result.success(initial))
    val connectivity = FakeConnectivityObserver(initialOnline = false)
    val viewModel = createViewModel(connectivityObserver = connectivity)
    observeState(viewModel)
    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    viewModel.editEvent()

    assertEquals(EventPlanningError.OFFLINE, viewModel.uiState.value.error)
    verify(groupSessionsRepository, never()).saveSession(any(), any())
  }

  /** Group session edit failing with ConnectionLostException sets CONNECTION_LOST. */
  @Test
  fun editEvent_groupSession_connectionLost_reportsConnectionLostError() = runTest {
    val initial =
        GroupSession(
            id = "session-1",
            createdBy = "user123",
            memberIds = listOf("user123"),
            details = EventDetails(EventType.STUDY_SESSION, "Subject", startsAt, endsAt),
            createdAt = createdAt,
        )
    whenever(groupSessionsRepository.getSession("session-1")).thenReturn(Result.success(initial))
    whenever(groupSessionsRepository.saveSession(any(), any()))
        .thenReturn(Result.failure(ConnectionLostException()))
    val viewModel = createViewModel()
    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    viewModel.editEvent()

    assertEquals(EventPlanningError.CONNECTION_LOST, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isEventEdited)
  }

  /** Group session edit repository failure sets expected error. */
  @Test
  fun editEvent_groupSession_repositoryFailure_reportsError() = runTest {
    val initial =
        GroupSession(
            id = "session-1",
            createdBy = "user123",
            memberIds = listOf("user123"),
            details = EventDetails(EventType.STUDY_SESSION, "Subject", startsAt, endsAt),
            createdAt = createdAt,
        )
    whenever(groupSessionsRepository.getSession("session-1")).thenReturn(Result.success(initial))
    whenever(groupSessionsRepository.saveSession(any(), any()))
        .thenReturn(Result.failure(EventsException(EventsError.PERMISSION_DENIED)))
    val viewModel = createViewModel()
    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    viewModel.editEvent()

    assertEquals(EventPlanningError.PERMISSION_DENIED, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isEventEdited)
  }

  /** Group session edit repository exception sets FAILED_TO_EDIT_EVENT. */
  @Test
  fun editEvent_groupSession_repositoryThrows_reportsFailedToEditEvent() = runTest {
    val initial =
        GroupSession(
            id = "session-1",
            createdBy = "user123",
            memberIds = listOf("user123"),
            details = EventDetails(EventType.STUDY_SESSION, "Subject", startsAt, endsAt),
            createdAt = createdAt,
        )
    whenever(groupSessionsRepository.getSession("session-1")).thenReturn(Result.success(initial))
    whenever(groupSessionsRepository.saveSession(any(), any()))
        .thenThrow(IllegalStateException("boom"))
    val viewModel = createViewModel()
    viewModel.loadEvent("session-1", EventKind.GROUP_SESSION)

    viewModel.editEvent()

    assertEquals(EventPlanningError.FAILED_TO_EDIT_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Deleting a group session with ConnectionLostException sets CONNECTION_LOST. */
  @Test
  fun deleteEvent_groupSession_connectionLost_reportsConnectionLostError() = runTest {
    whenever(groupSessionsRepository.deleteSession(any(), any()))
        .thenReturn(Result.failure(ConnectionLostException()))
    val viewModel = createViewModel()
    viewModel.setEventKind(EventKind.GROUP_SESSION)

    viewModel.deleteEvent("session-1")

    assertEquals(EventPlanningError.CONNECTION_LOST, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isEventDeleted)
  }

  /** Deleting a group session when repository throws sets FAILED_TO_DELETE_EVENT. */
  @Test
  fun deleteEvent_groupSession_throwsException_setsFailedToDeleteError() = runTest {
    whenever(groupSessionsRepository.deleteSession(any(), any()))
        .thenThrow(IllegalStateException("boom"))
    val viewModel = createViewModel()
    viewModel.setEventKind(EventKind.GROUP_SESSION)

    viewModel.deleteEvent("session-1")

    assertEquals(EventPlanningError.FAILED_TO_DELETE_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  /** Cancellation when deleting a group session stops deleting without error. */
  @Test
  fun deleteEvent_groupSession_cancelled_stopsDeletingWithoutError() = runTest {
    whenever(groupSessionsRepository.deleteSession(any(), any()))
        .thenThrow(CancellationException("cancelled"))
    val viewModel = createViewModel()
    viewModel.setEventKind(EventKind.GROUP_SESSION)

    viewModel.deleteEvent("session-1")

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun editEvent_replacesTheEventKeepingIdAndCreationTime() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setSubject("  Algebra  ")
    viewModel.setEndTime(LocalTime.of(12, 0))
    viewModel.setLocation("")

    viewModel.editEvent()

    val saved = savedEvents().single()
    assertEquals("stored-1", saved.id)
    assertEquals("user123", saved.ownerId)
    assertEquals("Algebra", saved.details.subject)
    assertEquals(startsAt, saved.details.startsAt)
    assertEquals(Instant.parse("2026-10-27T11:00:00Z"), saved.details.endsAt)
    assertNull(saved.details.location)
    assertEquals(createdAt, saved.createdAt)
    assertEquals(now, saved.updatedAt)
    verify(eventsRepository, never()).newEventId()
  }

  /** Typing into an over-limit description cannot discard or add existing text. */
  @Test
  fun setDescription_overLimitExistingTextCannotGrow() = runTest {
    val description = "a".repeat(600)
    val viewModel = loadedViewModel(storedEvent(description = description))
    assertEquals(description, viewModel.uiState.value.description)

    viewModel.setDescription(description + "x")

    assertEquals(description, viewModel.uiState.value.description)
  }

  /** An over-limit description can shrink without being truncated to the new limit. */
  @Test
  fun setDescription_overLimitExistingTextCanShrink() = runTest {
    val description = "a".repeat(600)
    val viewModel = loadedViewModel(storedEvent(description = description))

    viewModel.setDescription(description.dropLast(10))

    assertEquals("a".repeat(590), viewModel.uiState.value.description)
  }

  /** Saving another field preserves an untouched 600-character description. */
  @Test
  fun editEvent_preservesUntouched600CharacterDescription() = runTest {
    val description = "a".repeat(600)
    val viewModel = loadedViewModel(storedEvent(description = description))
    viewModel.setLocation("Room 2")

    viewModel.editEvent()

    assertEquals(description, savedEvents().single().details.description)
  }

  /** Typing into an over-limit subject cannot discard or add existing text. */
  @Test
  fun setSubject_overLimitExistingTextCannotGrow() = runTest {
    val subject = "a".repeat(150)
    val viewModel = loadedViewModel(storedEvent(subject = subject))
    assertEquals(subject, viewModel.uiState.value.subject)

    viewModel.setSubject(subject + "x")

    assertEquals(subject, viewModel.uiState.value.subject)
  }

  /** An over-limit subject can shrink without being truncated to the new limit. */
  @Test
  fun setSubject_overLimitExistingTextCanShrink() = runTest {
    val subject = "a".repeat(150)
    val viewModel = loadedViewModel(storedEvent(subject = subject))

    viewModel.setSubject(subject.dropLast(10))

    assertEquals("a".repeat(140), viewModel.uiState.value.subject)
  }

  /** Truncating new text at 500 UTF-16 units does not leave half of an emoji. */
  @Test
  fun setDescription_newTextDoesNotSplitEmojiAt500Characters() = runTest {
    val viewModel = createViewModel()

    viewModel.setDescription("a".repeat(499) + "😀")

    assertEquals("a".repeat(499), viewModel.uiState.value.description)
  }

  /** A description-only edit preserves the exact schedule of a full-day event. */
  @Test
  fun editEvent_preservesUnchanged24HourSchedule() = runTest {
    val event = storedEvent(endsAt = startsAt.plus(EventDetails.MAX_DURATION))
    val viewModel = loadedViewModel(event)
    viewModel.setDescription("Updated description")

    viewModel.editEvent()

    val saved = savedEvents().single()
    assertEquals(event.details.copy(description = "Updated description"), saved.details)
    assertTrue(viewModel.uiState.value.isEventEdited)
  }

  @Test
  fun editEvent_success_resetsFormKeepsSubjectsAndSignalsEdited() = runTest {
    subjectsOf("user123").value = Result.success(listOf("CompSec"))
    val viewModel = loadedViewModel()

    viewModel.editEvent()

    val state = viewModel.uiState.value
    assertTrue(state.isEventEdited)
    assertFalse(state.isEventAdded)
    assertFalse(state.isEditing)
    assertFalse(state.isSaving)
    assertNull(state.error)
    assertEquals("", state.subject)
    assertNull(state.date)
    assertEquals(listOf("CompSec"), state.recommendedSubjects)
  }

  @Test
  fun editEvent_afterSuccess_noEventIsLoadedAnymore() = runTest {
    val viewModel = loadedViewModel()
    viewModel.editEvent()
    assertTrue(viewModel.uiState.value.isEventEdited)

    viewModel.editEvent()

    val state = viewModel.uiState.value
    assertEquals(EventPlanningError.NO_EVENT_TO_EDIT, state.error)
    assertFalse(state.isEventEdited)
    assertFalse(state.isEventAdded)
    assertFalse(state.isEventDeleted)
    verify(eventsRepository, times(1)).saveEvent(any())
  }

  @Test
  fun editEvent_blankRequiredSubject_reportsRequiredFieldsError() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setSubject("   ")

    viewModel.editEvent()

    assertEquals(EventPlanningError.REQUIRED_FIELDS_MISSING, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  @Test
  fun editEvent_failure_keepsFormSoItCanBeRetriedUnderTheSameId() = runTest {
    whenever(eventsRepository.saveEvent(any()))
        .thenReturn(
            Result.failure(EventsException(EventsError.STORAGE_FAILURE)),
            Result.success(Unit),
        )
    val viewModel = loadedViewModel()
    viewModel.setSubject("Algebra")

    viewModel.editEvent()

    val failed = viewModel.uiState.value
    assertEquals(EventPlanningError.STORAGE_FAILURE, failed.error)
    assertTrue(failed.isEditing)
    assertFalse(failed.isEventEdited)
    assertEquals("Algebra", failed.subject)

    viewModel.editEvent()

    assertEquals(listOf("stored-1", "stored-1"), savedEvents(count = 2).map { it.id })
    assertTrue(viewModel.uiState.value.isEventEdited)
  }

  @Test
  fun editEvent_unknownFailure_usesEditSpecificDefaultMessage() = runTest {
    whenever(eventsRepository.saveEvent(any()))
        .thenReturn(Result.failure(EventsException(EventsError.UNKNOWN)))
    val viewModel = loadedViewModel()

    viewModel.editEvent()

    assertEquals(EventPlanningError.FAILED_TO_EDIT_EVENT, viewModel.uiState.value.error)
  }

  @Test
  fun addEvent_afterLoadingAnEvent_createsANewEventAndKeepsTheOriginal() = runTest {
    val viewModel = loadedViewModel()

    viewModel.addEvent()

    val added = savedEvents().single()
    assertEquals("new-event-1", added.id)
    assertNotEquals("stored-1", added.id)
    assertEquals(now, added.createdAt)
    assertTrue(viewModel.uiState.value.isEventAdded)
    assertFalse(viewModel.uiState.value.isEventEdited)
    verify(eventsRepository, never()).deleteEvent(any(), any())
  }

  @Test
  fun resetForm_forgetsTheLoadedEvent() = runTest {
    val viewModel = loadedViewModel()

    viewModel.resetForm()
    viewModel.editEvent()

    assertFalse(viewModel.uiState.value.isEditing)
    assertEquals(EventPlanningError.NO_EVENT_TO_EDIT, viewModel.uiState.value.error)
  }

  @Test
  fun saving_whileLoading_isIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.getEvent(any(), any())).doSuspendableAnswer {
      gate.await()
      Result.success(storedEvent())
    }
    val viewModel = createViewModel()
    viewModel.fillValidForm()
    viewModel.loadEvent("stored-1")

    viewModel.addEvent()

    assertNothingSaved()
    assertNull(viewModel.uiState.value.error)
    gate.complete(Unit)
    advanceUntilIdle()
  }

  // ---------------------------------------------------------------- deleteEvent

  @Test
  fun deleteEvent_withoutSignedInUser_reportsErrorAndDoesNotDelete() = runTest {
    currentUserFlow.value = null
    val viewModel = createViewModel()

    viewModel.deleteEvent("stored-1")

    assertEquals(EventPlanningError.NO_SIGNED_IN_USER, viewModel.uiState.value.error)
    verify(eventsRepository, never()).deleteEvent(any(), any())
  }

  @Test
  fun deleteEvent_removesTheEventResetsFormAndSignalsDeleted() = runTest {
    subjectsOf("user123").value = Result.success(listOf("CompSec"))
    val viewModel = loadedViewModel()

    viewModel.deleteEvent("stored-1")

    verify(eventsRepository, times(1)).deleteEvent("user123", "stored-1")
    val state = viewModel.uiState.value
    assertTrue(state.isEventDeleted)
    assertFalse(state.isDeleting)
    assertFalse(state.isEditing)
    assertEquals("", state.subject)
    assertNull(state.error)
    assertEquals(
        listOf("CompSec"),
        state.recommendedSubjects,
    ) // deleting events keeps their subjects
  }

  @Test
  fun deleteEvent_afterwards_noEventIsLoadedAnymore() = runTest {
    val viewModel = loadedViewModel()
    viewModel.deleteEvent("stored-1")
    assertTrue(viewModel.uiState.value.isEventDeleted)

    viewModel.editEvent()

    val state = viewModel.uiState.value
    assertEquals(EventPlanningError.NO_EVENT_TO_EDIT, state.error)
    assertFalse(state.isEventEdited)
    assertFalse(state.isEventAdded)
    assertFalse(state.isEventDeleted)
  }

  @Test
  fun fail_clearsPreviousSuccessResults() = runTest {
    val viewModel = loadedViewModel()
    viewModel.editEvent()
    assertTrue(viewModel.uiState.value.isEventEdited)

    viewModel.setSubject("   ")
    viewModel.addEvent()

    val state = viewModel.uiState.value
    assertNotNull(state.error)
    assertFalse(state.isEventEdited)
    assertFalse(state.isEventAdded)
    assertFalse(state.isEventDeleted)
  }

  @Test
  fun deleteEvent_missingEvent_stillSucceeds() = runTest {
    val viewModel = createViewModel()

    viewModel.deleteEvent("missing")

    assertTrue(viewModel.uiState.value.isEventDeleted)
    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun deleteEvent_repositoryFailure_exposesUserMessageAndKeepsForm() = runTest {
    val viewModel = loadedViewModel()
    whenever(eventsRepository.deleteEvent(any(), any()))
        .thenReturn(Result.failure(EventsException(EventsError.PERMISSION_DENIED)))

    viewModel.deleteEvent("stored-1")

    val state = viewModel.uiState.value
    assertEquals(EventPlanningError.PERMISSION_DENIED, state.error)
    assertFalse(state.isEventDeleted)
    assertFalse(state.isDeleting)
    assertTrue(state.isEditing)
  }

  @Test
  fun deleteEvent_unknownFailure_usesDeleteSpecificDefaultMessage() = runTest {
    whenever(eventsRepository.deleteEvent(any(), any()))
        .thenReturn(Result.failure(EventsException(EventsError.UNKNOWN)))
    val viewModel = createViewModel()

    viewModel.deleteEvent("stored-1")

    assertEquals(
        EventPlanningError.FAILED_TO_DELETE_EVENT,
        viewModel.uiState.value.error,
    )
  }

  @Test
  fun deleteEvent_otherFailure_setsFailedToDeleteEventError() = runTest {
    whenever(eventsRepository.deleteEvent(any(), any()))
        .thenReturn(Result.failure(IllegalStateException("disk full")))
    val viewModel = createViewModel()

    viewModel.deleteEvent("stored-1")

    assertEquals(EventPlanningError.FAILED_TO_DELETE_EVENT, viewModel.uiState.value.error)
  }

  @Test
  fun deleteEvent_repositoryThrows_setsFailedToDeleteEventError() = runTest {
    whenever(eventsRepository.deleteEvent(any(), any())).thenThrow(IllegalStateException("boom"))
    val viewModel = createViewModel()

    viewModel.deleteEvent("stored-1")

    assertEquals(EventPlanningError.FAILED_TO_DELETE_EVENT, viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun deleteEvent_cancelled_isNotReportedAsErrorAndStopsDeleting() = runTest {
    whenever(eventsRepository.deleteEvent(any(), any()))
        .thenThrow(CancellationException("cancelled"))
    val viewModel = createViewModel()

    viewModel.deleteEvent("stored-1")

    assertNull(viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isEventDeleted)
    assertFalse(viewModel.uiState.value.isDeleting)
  }

  @Test
  fun deleteEvent_whileDeleting_isIgnoredAndBlocksSaving() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.deleteEvent(any(), any())).doSuspendableAnswer {
      gate.await()
      Result.success(Unit)
    }
    val viewModel = createViewModel()
    viewModel.fillValidForm()

    viewModel.deleteEvent("stored-1")
    assertTrue(viewModel.uiState.value.isDeleting)

    viewModel.deleteEvent("stored-1") // ignored: a delete is already running
    viewModel.addEvent() // ignored too
    verify(eventsRepository, times(1)).deleteEvent(any(), any())
    assertNothingSaved()

    gate.complete(Unit)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isEventDeleted)
  }

  @Test
  fun deleteEvent_whileSaving_isIgnored() = runTest {
    val gate = CompletableDeferred<Unit>()
    whenever(eventsRepository.saveEvent(any())).doSuspendableAnswer {
      gate.await()
      Result.success(Unit)
    }
    val viewModel = createViewModel()
    viewModel.fillValidForm()
    viewModel.addEvent()
    assertTrue(viewModel.uiState.value.isSaving)

    viewModel.deleteEvent("stored-1")

    verify(eventsRepository, never()).deleteEvent(any(), any())
    gate.complete(Unit)
    advanceUntilIdle()
  }

  // ---------------------------------------------------------------- results

  @Test
  fun onEventEditedHandled_clearsTheEditedFlag() = runTest {
    val viewModel = loadedViewModel()
    viewModel.editEvent()
    assertTrue(viewModel.uiState.value.isEventEdited)

    viewModel.onEventEditedHandled()

    assertFalse(viewModel.uiState.value.isEventEdited)
  }

  @Test
  fun onEventDeletedHandled_clearsTheDeletedFlag() = runTest {
    val viewModel = createViewModel()
    viewModel.deleteEvent("stored-1")
    assertTrue(viewModel.uiState.value.isEventDeleted)

    viewModel.onEventDeletedHandled()

    assertFalse(viewModel.uiState.value.isEventDeleted)
  }

  @Test
  fun editingFormAfterEditOrDelete_clearsTheResultFlags() = runTest {
    val viewModel = loadedViewModel()
    viewModel.editEvent()
    assertTrue(viewModel.uiState.value.isEventEdited)
    viewModel.setLocation("Room 2")
    assertFalse(viewModel.uiState.value.isEventEdited)

    viewModel.deleteEvent("stored-1")
    assertTrue(viewModel.uiState.value.isEventDeleted)
    viewModel.setLocation("Room 3")
    assertFalse(viewModel.uiState.value.isEventDeleted)
  }

  // ---------------------------------------------------------------- events that end the next day

  @Test
  fun addEvent_endTimeBeforeStartTime_endsTheNextDay() = runTest {
    val viewModel = createViewModel()
    viewModel.fillValidForm(start = LocalTime.of(22, 0), end = LocalTime.of(1, 0))

    viewModel.addEvent()

    val saved = savedEvents().single()
    assertEquals(Instant.parse("2026-10-27T21:00:00Z"), saved.details.startsAt) // 22:00 on the 27th
    assertEquals(Instant.parse("2026-10-28T00:00:00Z"), saved.details.endsAt) // 01:00 on the 28th
    assertTrue(viewModel.uiState.value.isEventAdded)
  }

  @Test
  fun addEvent_endTimeEqualToStartTime_isStillRejected() = runTest {
    val viewModel = createViewModel()
    viewModel.fillValidForm(start = LocalTime.of(9, 0), end = LocalTime.of(9, 0))

    viewModel.addEvent()

    assertEquals(EventPlanningError.INVALID_TIME_RANGE, viewModel.uiState.value.error)
    assertNothingSaved()
  }

  @Test
  fun addEvent_endTimeAfterStartTime_staysOnTheSameDay() = runTest {
    val viewModel = createViewModel()
    viewModel.fillValidForm(start = LocalTime.of(9, 0), end = LocalTime.of(11, 0))

    viewModel.addEvent()

    val saved = savedEvents().single()
    assertEquals(startsAt, saved.details.startsAt)
    assertEquals(endsAt, saved.details.endsAt)
  }

  @Test
  fun addEvent_overnightAcrossTheEndOfSummerTime_usesLocalClockTimes() = runTest {
    val fallBackClock = Clock.fixed(Instant.parse("2026-10-24T18:00:00Z"), zone)
    val viewModel = createViewModel(clk = fallBackClock)
    // Clocks go back from 03:00 to 02:00 on 25 October 2026: 22:00 is UTC+2, 04:00 is UTC+1.
    viewModel.fillValidForm(
        date = LocalDate.of(2026, 10, 24),
        start = LocalTime.of(22, 0),
        end = LocalTime.of(4, 0),
    )

    viewModel.addEvent()

    val saved = savedEvents().single()
    assertEquals(Instant.parse("2026-10-24T20:00:00Z"), saved.details.startsAt)
    assertEquals(Instant.parse("2026-10-25T03:00:00Z"), saved.details.endsAt)
  }

  @Test
  fun editEvent_changedToOvernight_endsTheNextDay() = runTest {
    val viewModel = loadedViewModel()
    viewModel.setStartTime(LocalTime.of(23, 0))
    viewModel.setEndTime(LocalTime.of(7, 0))

    viewModel.editEvent()

    val saved = savedEvents().single()
    assertEquals("stored-1", saved.id)
    assertEquals(Instant.parse("2026-10-27T22:00:00Z"), saved.details.startsAt)
    assertEquals(Instant.parse("2026-10-28T06:00:00Z"), saved.details.endsAt)
  }

  @Test
  fun editEvent_storedOvernightEvent_roundTripsUnchanged() = runTest {
    val overnight =
        storedEvent(
            startsAt = Instant.parse("2026-10-27T21:00:00Z"),
            endsAt = Instant.parse("2026-10-28T00:00:00Z"),
        )
    val viewModel = loadedViewModel(overnight)
    assertEquals(LocalDate.of(2026, 10, 27), viewModel.uiState.value.date)
    assertEquals(LocalTime.of(22, 0), viewModel.uiState.value.startTime)
    assertEquals(LocalTime.of(1, 0), viewModel.uiState.value.endTime)

    viewModel.editEvent()

    val saved = savedEvents().single()
    assertEquals(overnight.details.startsAt, saved.details.startsAt)
    assertEquals(overnight.details.endsAt, saved.details.endsAt)
  }
}
