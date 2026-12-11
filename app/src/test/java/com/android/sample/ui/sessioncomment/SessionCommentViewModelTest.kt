// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsError
import com.android.sample.model.event.EventsException
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogError
import com.android.sample.model.studylog.StudyLogException
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.ui.eventplanning.SAMPLE_END
import com.android.sample.ui.eventplanning.SAMPLE_EVENT_ID
import com.android.sample.ui.eventplanning.SAMPLE_OWNER_ID
import com.android.sample.ui.eventplanning.SAMPLE_START
import com.android.sample.ui.eventplanning.samplePersonalEvent
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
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
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever

/**
 * Unit tests for [SessionCommentViewModel] against an [InMemoryStudyLogRepository] and a mocked
 * [EventsRepository].
 *
 * The sample event runs 09:15–11:00 UTC, so its planned duration is 1h 45m (6300 s).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionCommentViewModelTest {

  private val testDispatcher = UnconfinedTestDispatcher()
  private val currentUser =
      MutableStateFlow<UserAccount?>(UserAccount(SAMPLE_OWNER_ID, null, null, null))
  private lateinit var authRepository: AuthRepository
  private lateinit var eventsRepository: EventsRepository
  private lateinit var studyLogRepository: InMemoryStudyLogRepository

  private val event: PersonalEvent = samplePersonalEvent()
  private val target =
      StudyLogTarget(
          eventId = SAMPLE_EVENT_ID,
          eventType = event.details.type,
          subject = event.details.subject,
          plannedStart = SAMPLE_START,
          plannedEnd = SAMPLE_END,
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = mock()
    whenever(authRepository.currentUser).thenReturn(currentUser)
    eventsRepository = mock()
    runBlocking {
      whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
          .thenReturn(Result.success(event))
    }
    studyLogRepository = InMemoryStudyLogRepository()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(logs: StudyLogRepository = studyLogRepository) =
      SessionCommentViewModel(authRepository, eventsRepository, logs)

  /** Study log repository whose saves fail with [StudyLogError.STORAGE_FAILURE]. */
  private class FailingSaveRepository(delegate: StudyLogRepository) :
      StudyLogRepository by delegate {
    override suspend fun saveComment(
        ownerId: String,
        target: StudyLogTarget,
        comment: String?,
    ): Result<Unit> = Result.failure(StudyLogException(StudyLogError.STORAGE_FAILURE))
  }

  /** Study log repository whose saves wait for [gate] and count calls. */
  private class GatedSaveRepository(private val delegate: StudyLogRepository) :
      StudyLogRepository by delegate {
    val gate = CompletableDeferred<Unit>()
    var calls = 0

    override suspend fun saveComment(
        ownerId: String,
        target: StudyLogTarget,
        comment: String?,
    ): Result<Unit> {
      calls++
      gate.await()
      return delegate.saveComment(ownerId, target, comment)
    }
  }

  /** Creates a loaded ViewModel for the sample event. */
  private fun loadedViewModel(): SessionCommentViewModel =
      createViewModel().also { it.load(SAMPLE_EVENT_ID) }

  /** Records a closed focus interval from [from] to [to] (UTC instants). */
  private suspend fun recordInterval(from: String, to: String) {
    studyLogRepository.startInterval(SAMPLE_OWNER_ID, target, Instant.parse(from)).getOrThrow()
    studyLogRepository
        .stopInterval(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID, Instant.parse(to))
        .getOrThrow()
  }

  private suspend fun storeComment(comment: String?) {
    studyLogRepository.saveComment(SAMPLE_OWNER_ID, target, comment).getOrThrow()
  }

  private suspend fun storedComment(): String? =
      studyLogRepository.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID).first().getOrThrow()?.comment

  // --- 1. Load ---

  // A1: a saved log shows the event, the focus time and the comment
  @Test
  fun load_existingLog_exposesEventFocusTimeAndComment() = runTest {
    recordInterval("2026-11-02T09:20:00Z", "2026-11-02T10:20:00Z")
    recordInterval("2026-11-02T10:30:00Z", "2026-11-02T10:50:00Z")
    storeComment("Good")

    val state = loadedViewModel().uiState.value

    assertFalse(state.isLoading)
    assertEquals("Algebra", state.subject)
    assertEquals(SAMPLE_START, state.startsAt)
    assertEquals(SAMPLE_END, state.endsAt)
    assertEquals(4800L, state.focusedSeconds)
    assertEquals(6300L, state.plannedSeconds)
    assertEquals("Good", state.savedComment)
    assertEquals("Good", state.draft)
    assertNull(state.loadError)
  }

  // A2: no log yet shows no focus time and an empty draft
  @Test
  fun load_noLog_showsNoFocusTimeAndEmptyDraft() = runTest {
    val state = loadedViewModel().uiState.value

    assertFalse(state.isLoading)
    assertNull(state.focusedSeconds)
    assertEquals("", state.savedComment)
    assertEquals("", state.draft)
    assertNull(state.loadError)
  }

  // A3: an unfinished interval is not counted as focus time
  @Test
  fun load_onlyAnOpenInterval_showsNoFocusTime() = runTest {
    studyLogRepository
        .startInterval(SAMPLE_OWNER_ID, target, Instant.parse("2026-11-02T09:20:00Z"))
        .getOrThrow()

    assertNull(loadedViewModel().uiState.value.focusedSeconds)
  }

  // A21: loading the same event again does not reload it
  @Test
  fun load_sameEventTwice_readsTheEventOnce() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("Mine")

    viewModel.load(SAMPLE_EVENT_ID)

    assertEquals("Mine", viewModel.uiState.value.draft)
    verifyBlocking(eventsRepository, times(1)) { getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID) }
  }

  // --- 2. Load error ---

  // A38: while the event is still loading, Save is off
  @Test
  fun load_whileTheEventIsStillLoading_isLoadingAndCannotSave() = runTest {
    val pending = CompletableDeferred<Result<PersonalEvent>>()
    whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID)) doSuspendableAnswer
        {
          pending.await()
        }
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")

    assertTrue(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.canSave)

    pending.complete(Result.success(event))
    assertFalse(viewModel.uiState.value.isLoading)
  }

  // A14: signed out shows an error and reads nothing
  @Test
  fun load_signedOut_reportsNoUserAndReadsNothing() = runTest {
    currentUser.value = null

    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(SessionCommentError.NO_SIGNED_IN_USER, state.loadError)
    assertFalse(state.canSave)
    verifyBlocking(eventsRepository, never()) { getEvent(any(), any()) }
  }

  // A15: a failed event read shows an error and blocks saving
  @Test
  fun load_eventReadFails_reportsLoadFailedAndBlocksSaving() = runTest {
    whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
        .thenReturn(Result.failure(EventsException(EventsError.STORAGE_FAILURE)))

    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(SessionCommentError.LOAD_FAILED, state.loadError)
    assertFalse(state.canSave)
  }

  // A16: a failed log read shows an error and never saves
  @Test
  fun load_logObserveFails_reportsLoadFailedAndNeverSaves() = runTest {
    val logs: StudyLogRepository = mock()
    whenever(logs.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
        .thenReturn(flowOf(Result.failure(StudyLogException(StudyLogError.STORAGE_FAILURE))))
    val viewModel = createViewModel(logs).also { it.load(SAMPLE_EVENT_ID) }

    viewModel.onDraftChange("New")
    viewModel.save()

    val state = viewModel.uiState.value
    assertEquals(SessionCommentError.LOAD_FAILED, state.loadError)
    assertFalse(state.canSave)
    verifyBlocking(logs, never()) { saveComment(any(), any(), anyOrNull()) }
  }

  // --- 3. Edit the draft ---

  // A4: typing new text turns Save on
  @Test
  fun onDraftChange_newText_marksUnsavedChangesAndEnablesSave() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDraftChange("New")

    val state = viewModel.uiState.value
    assertEquals("New", state.draft)
    assertTrue(state.hasUnsavedChanges)
    assertTrue(state.canSave)
  }

  // A13: a freshly loaded comment cannot be saved
  @Test
  fun freshlyLoaded_cannotSave() = runTest {
    storeComment("Good")

    assertFalse(loadedViewModel().uiState.value.canSave)
  }

  // A13: changing only surrounding spaces is not a change
  @Test
  fun draftEqualToSavedCommentIgnoringSpaces_hasNoUnsavedChanges() = runTest {
    storeComment("Good")
    val viewModel = loadedViewModel()

    viewModel.onDraftChange(" Good ")

    assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    assertFalse(viewModel.uiState.value.canSave)
  }

  // A5: text over the limit is cut to 500 characters
  @Test
  fun onDraftChange_overLimit_keepsTheFirst500Characters() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDraftChange("a".repeat(501))

    assertEquals("a".repeat(500), viewModel.uiState.value.draft)
  }

  // --- Dictation ---

  // A9: dictation is appended to the draft with one space
  @Test
  fun onDictationResult_existingDraft_appendsWithOneSpace() = runTest {
    storeComment("Felt ok")
    val viewModel = loadedViewModel()

    viewModel.onDictationResult("then tired")

    assertEquals("Felt ok then tired", viewModel.uiState.value.draft)
  }

  // A10: dictation into an empty draft is capitalized
  @Test
  fun onDictationResult_emptyDraft_capitalizesTheSpokenText() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDictationResult("hello")

    assertEquals("Hello", viewModel.uiState.value.draft)
  }

  // A11: dictation near the limit is cut at 500 characters
  @Test
  fun onDictationResult_nearTheLimit_capsAt500Characters() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("a".repeat(495))

    viewModel.onDictationResult("abcdefghij")

    assertEquals("a".repeat(495) + " abcd", viewModel.uiState.value.draft)
  }

  // A49: a phrase cut at the limit is flagged until the screen has shown the message
  @Test
  fun onDictationResult_cutAtTheLimit_flagsTheTruncationUntilShown() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("a".repeat(495))

    viewModel.onDictationResult("abcdefghij")
    assertTrue(viewModel.uiState.value.isDictationTruncated)

    viewModel.onDictationTruncationShown()
    assertFalse(viewModel.uiState.value.isDictationTruncated)
  }

  // A49 guard: a phrase that fits exactly is not flagged
  @Test
  fun onDictationResult_fittingExactly_isNotFlagged() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("a".repeat(495))

    viewModel.onDictationResult("abcd")

    assertEquals(500, viewModel.uiState.value.draft.length)
    assertFalse(viewModel.uiState.value.isDictationTruncated)
  }

  // A12: blank speech leaves the draft unchanged
  @Test
  fun onDictationResult_blank_leavesTheDraftUnchanged() = runTest {
    storeComment("Felt ok")
    val viewModel = loadedViewModel()

    viewModel.onDictationResult("   ")

    assertEquals("Felt ok", viewModel.uiState.value.draft)
  }

  // A41: dictation arriving during a save is ignored
  @Test
  fun onDictationResult_whileSaving_isIgnored() = runTest {
    val logs = GatedSaveRepository(studyLogRepository)
    val viewModel = createViewModel(logs).also { it.load(SAMPLE_EVENT_ID) }
    viewModel.onDraftChange("Typed")
    viewModel.save()

    viewModel.onDictationResult("spoken")
    logs.gate.complete(Unit)

    val state = viewModel.uiState.value
    assertEquals("Typed", state.draft)
    assertTrue(state.isSaved)
    assertFalse(state.hasUnsavedChanges)
  }

  // --- 4. Save ---

  // A6: saving stores the comment with the event's metadata
  @Test
  fun save_newDraft_storesCommentAndReportsSaved() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")

    viewModel.save()

    val state = viewModel.uiState.value
    assertTrue(state.isSaved)
    assertFalse(state.isSaving)
    assertEquals("New", state.savedComment)
    val stored =
        studyLogRepository.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID).first().getOrThrow()
    assertEquals("New", stored?.comment)
    // A6/F4: a log created by the save carries the event's own metadata.
    assertEquals(event.details.type, stored?.eventType)
    assertEquals("Algebra", stored?.subject)
    assertEquals(SAMPLE_START, stored?.plannedStart)
    assertEquals(SAMPLE_END, stored?.plannedEnd)
  }

  // A6: the saved flag is consumed once
  @Test
  fun onSavedHandled_afterSave_clearsTheSavedFlag() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")
    viewModel.save()

    viewModel.onSavedHandled()

    assertFalse(viewModel.uiState.value.isSaved)
  }

  // A7: saving an empty draft deletes the comment
  @Test
  fun save_blankDraft_clearsTheStoredComment() = runTest {
    storeComment("Good")
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("   ")

    viewModel.save()

    assertTrue(viewModel.uiState.value.isSaved)
    assertNull(storedComment())
    assertEquals("", viewModel.uiState.value.savedComment)
  }

  // A8: surrounding spaces are trimmed before saving
  @Test
  fun save_trimsSurroundingWhitespace() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("  Hi  ")

    viewModel.save()

    assertEquals("Hi", storedComment())
    assertEquals("Hi", viewModel.uiState.value.savedComment)
  }

  // A18: a double tap saves only once
  @Test
  fun save_whileAnotherSaveRuns_callsTheRepositoryOnce() = runTest {
    val logs = GatedSaveRepository(studyLogRepository)
    val viewModel = createViewModel(logs).also { it.load(SAMPLE_EVENT_ID) }
    viewModel.onDraftChange("New")

    viewModel.save()
    assertTrue(viewModel.uiState.value.isSaving)
    assertFalse(viewModel.uiState.value.canSave)
    viewModel.save()
    logs.gate.complete(Unit)

    assertEquals(1, logs.calls)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  // --- 5. Save fails ---

  // A17: a failed save keeps the draft and allows a retry
  @Test
  fun save_fails_keepsTheDraftAndAllowsRetry() = runTest {
    val viewModel =
        createViewModel(FailingSaveRepository(studyLogRepository)).also { it.load(SAMPLE_EVENT_ID) }
    viewModel.onDraftChange("New")

    viewModel.save()

    val state = viewModel.uiState.value
    assertEquals(SessionCommentError.SAVE_FAILED, state.saveError)
    assertEquals("New", state.draft)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
    assertTrue(state.canSave)
  }

  // A19: typing after a failed save hides the error
  @Test
  fun onDraftChange_afterAFailedSave_clearsTheSaveError() = runTest {
    val viewModel =
        createViewModel(FailingSaveRepository(studyLogRepository)).also { it.load(SAMPLE_EVENT_ID) }
    viewModel.onDraftChange("New")
    viewModel.save()

    viewModel.onDraftChange("New!")

    assertNull(viewModel.uiState.value.saveError)
  }

  // --- 6. Log changed elsewhere ---

  // A40: an untouched draft follows a late comment
  @Test
  fun lateLogEmission_untouchedDraft_followsTheSavedComment() = runTest {
    val viewModel = loadedViewModel()

    storeComment("Good")

    val state = viewModel.uiState.value
    assertEquals("Good", state.draft)
    assertFalse(state.hasUnsavedChanges)
    assertFalse(state.canSave)
  }

  // A20: a new interval updates the focus time
  @Test
  fun intervalRecordedAfterLoad_updatesTheFocusTime() = runTest {
    val viewModel = loadedViewModel()

    recordInterval("2026-11-02T09:20:00Z", "2026-11-02T09:50:00Z")

    assertEquals(1800L, viewModel.uiState.value.focusedSeconds)
  }

  // A20: an edited draft keeps the user's text
  @Test
  fun logChangesElsewhere_updatesSavedCommentButKeepsTheDraft() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("Mine")

    storeComment("Other")

    assertEquals("Mine", viewModel.uiState.value.draft)
    assertEquals("Other", viewModel.uiState.value.savedComment)
  }

  // --- 7. Another event opened ---

  // A39: opening another event resets the state and ignores the old log
  @Test
  fun load_anotherEvent_resetsStateAndIgnoresThePreviousLog() = runTest {
    val other = samplePersonalEvent(id = "event-2", subject = "Physics")
    whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, "event-2"))
        .thenReturn(Result.success(other))
    storeComment("First")
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("Draft for first")

    viewModel.load("event-2")
    storeComment("First, edited elsewhere")

    val state = viewModel.uiState.value
    assertEquals("Physics", state.subject)
    assertEquals("", state.savedComment)
    assertEquals("", state.draft)
  }
}
