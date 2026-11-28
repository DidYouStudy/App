// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.ui.eventplanning.SAMPLE_END
import com.android.sample.ui.eventplanning.SAMPLE_EVENT_ID
import com.android.sample.ui.eventplanning.SAMPLE_OWNER_ID
import com.android.sample.ui.eventplanning.SAMPLE_START
import com.android.sample.ui.eventplanning.samplePersonalEvent
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import org.mockito.kotlin.mock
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

  private fun createViewModel() =
      SessionCommentViewModel(authRepository, eventsRepository, studyLogRepository)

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

  // A1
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

  // A2
  @Test
  fun load_noLog_showsNoFocusTimeAndEmptyDraft() = runTest {
    val state = loadedViewModel().uiState.value

    assertFalse(state.isLoading)
    assertNull(state.focusedSeconds)
    assertEquals("", state.savedComment)
    assertEquals("", state.draft)
    assertNull(state.loadError)
  }

  // A4
  @Test
  fun onDraftChange_newText_marksUnsavedChangesAndEnablesSave() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDraftChange("New")

    val state = viewModel.uiState.value
    assertEquals("New", state.draft)
    assertTrue(state.hasUnsavedChanges)
    assertTrue(state.canSave)
  }

  // A5
  @Test
  fun onDraftChange_overLimit_keepsTheFirst500Characters() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDraftChange("a".repeat(501))

    assertEquals("a".repeat(500), viewModel.uiState.value.draft)
  }

  // A6
  @Test
  fun save_newDraft_storesCommentAndReportsSaved() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")

    viewModel.save()

    val state = viewModel.uiState.value
    assertTrue(state.isSaved)
    assertFalse(state.isSaving)
    assertEquals("New", state.savedComment)
    assertEquals("New", storedComment())
  }

  // A6 (one-shot flag)
  @Test
  fun onSavedHandled_afterSave_clearsTheSavedFlag() = runTest {
    val viewModel = loadedViewModel()
    viewModel.onDraftChange("New")
    viewModel.save()

    viewModel.onSavedHandled()

    assertFalse(viewModel.uiState.value.isSaved)
  }

  // A9
  @Test
  fun onDictationResult_existingDraft_appendsWithOneSpace() = runTest {
    storeComment("Felt ok")
    val viewModel = loadedViewModel()

    viewModel.onDictationResult("then tired")

    assertEquals("Felt ok then tired", viewModel.uiState.value.draft)
  }

  // A10
  @Test
  fun onDictationResult_emptyDraft_usesTheSpokenTextAsIs() = runTest {
    val viewModel = loadedViewModel()

    viewModel.onDictationResult("hello")

    assertEquals("hello", viewModel.uiState.value.draft)
  }
}
