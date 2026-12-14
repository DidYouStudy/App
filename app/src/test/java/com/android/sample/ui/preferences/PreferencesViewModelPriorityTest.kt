// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.model.subject.TrackedSubjectError
import com.android.sample.model.subject.TrackedSubjectException
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

/**
 * Checks the per-subject priority (1 to 5) draft of [PreferencesViewModel]: the default, staging
 * without writing, the Save order and the failure handling.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelPriorityTest {

  private val userId = "user-1"
  private lateinit var preferences: PreferencesRepository
  private lateinit var tracked: InMemoryTrackedSubjectRepository
  private lateinit var auth: TestAuthRepository
  private lateinit var recording: RecordingTrackedSubjectRepository
  private val log = mutableListOf<String>()

  /** Wraps [delegate], logs every write in [log] and can be told to fail. */
  private class RecordingTrackedSubjectRepository(
      private val delegate: TrackedSubjectRepository,
      private val log: MutableList<String>,
  ) : TrackedSubjectRepository by delegate {
    var failDecisions = false
    var failPriorityFor: String? = null

    override suspend fun saveDecisions(
        ownerId: String,
        decisions: Map<String, Boolean>,
    ): Result<Unit> {
      log += "decisions"
      return if (failDecisions) failure() else delegate.saveDecisions(ownerId, decisions)
    }

    override suspend fun savePriority(
        ownerId: String,
        subject: String,
        priority: Int,
    ): Result<Unit> {
      log += "priority:$subject:$priority"
      return if (subject == failPriorityFor) failure()
      else delegate.savePriority(ownerId, subject, priority)
    }

    private fun failure() =
        Result.failure<Unit>(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
  }

  @Before
  fun setUp() = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    preferences = mock(PreferencesRepository::class.java)
    `when`(preferences.getPreferences(userId))
        .thenReturn(Result.success(UserPreferences(userId = userId)))
    `when`(preferences.savePreferences(any())).thenReturn(Result.success(Unit))
    tracked = InMemoryTrackedSubjectRepository()
    recording = RecordingTrackedSubjectRepository(tracked, log)
    auth = TestAuthRepository()
    auth.currentUser.value = UserAccount(userId, null, null)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(repository: TrackedSubjectRepository = recording) =
      PreferencesViewModel(preferences, auth, repository)

  private suspend fun stored() = tracked.observeDecisions(userId).first().getOrThrow()

  private suspend fun storedPriority(subject: String) = stored().priorityOf(subject)?.value

  private fun PreferencesViewModel.priorities() =
      subjects.value.map { it.spelling to it.priority.value }

  private fun priority(value: Int) = SubjectPriority(value)

  /** Stores [subject] as tracked, optionally with a saved [priority]. */
  private suspend fun seedTracked(subject: String, priority: Int? = null) {
    tracked.saveDecisions(userId, mapOf(subject to true))
    if (priority != null) tracked.savePriority(userId, subject, priority)
  }

  // --- Defaults and display ---

  @Test
  fun defaultSubjectPriority_isTheMiddleOfTheScale() {
    assertEquals(3, DEFAULT_SUBJECT_PRIORITY.value)
    assertTrue(DEFAULT_SUBJECT_PRIORITY in SubjectPriority.ALL)
  }

  @Test
  fun subjectItem_withoutExplicitPriority_usesTheDefault() {
    assertEquals(DEFAULT_SUBJECT_PRIORITY, TrackedSubjectItem("Algebra", tracked = true).priority)
  }

  @Test
  fun newlyAddedSubject_defaultsToPriorityThree_withoutWriting() = runTest {
    val vm = viewModel()

    vm.addSubject("Chemistry")

    assertEquals(listOf("Chemistry" to 3), vm.priorities())
    assertTrue(log.isEmpty())
  }

  @Test
  fun trackedSubjectWithoutStoredPriority_showsTheDefault_andCountsAsAChangeSoSaveStoresIt() =
      runTest {
        seedTracked("Algebra")

        val vm = viewModel()

        assertEquals(listOf("Algebra" to 3), vm.priorities())
        // The 3 is only shown, not stored, so Save must be able to write it.
        assertTrue(vm.hasSubjectChanges.value)
        assertNull(storedPriority("Algebra"))
      }

  @Test
  fun trackedSubjectWithoutStoredPriority_staysAChangeUntilItsDefaultIsStored() = runTest {
    seedTracked("Algebra")
    val vm = viewModel()
    assertTrue(vm.hasSubjectChanges.value)

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(3, storedPriority("Algebra"))
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun trackedSubjectsThatAllHaveAStoredPriority_areNotAChange() = runTest {
    seedTracked("Algebra", priority = 2)
    seedTracked("Biology", priority = 4)

    val vm = viewModel()

    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun oneTrackedSubjectWithoutStoredPriority_isEnoughToCountAsAChange() = runTest {
    seedTracked("Algebra", priority = 2)
    seedTracked("Biology")

    val vm = viewModel()

    assertTrue(vm.hasSubjectChanges.value)
  }

  @Test
  fun untrackedSubjectWithoutStoredPriority_isNotAChange() = runTest {
    seedTracked("Algebra", priority = 2)
    tracked.saveDecisions(userId, mapOf("Biology" to false))

    val vm = viewModel()

    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun subjectTrackedLaterByAnImport_countsAsAChangeUntilItsDefaultIsStored() = runTest {
    val vm = viewModel()
    assertFalse(vm.hasSubjectChanges.value)

    // E.g. a schedule import on the same screen tracks a subject without a priority.
    tracked.saveDecisions(userId, mapOf("Algebra" to true))

    assertTrue(vm.hasSubjectChanges.value)
    assertEquals(listOf("Algebra" to 3), vm.priorities())
  }

  @Test
  fun trackedSubjectWithStoredPriority_showsTheStoredPriority() = runTest {
    seedTracked("Algebra", priority = 5)

    val vm = viewModel()

    assertEquals(listOf("Algebra" to 5), vm.priorities())
  }

  // --- Staging ---

  @Test
  fun setSubjectPriority_updatesTheDraftImmediatelyWithoutWriting() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()

    vm.setSubjectPriority("Algebra", priority(4))

    assertEquals(listOf("Algebra" to 4), vm.priorities())
    assertTrue(vm.hasSubjectChanges.value)
    assertEquals(2, storedPriority("Algebra"))
    assertTrue(log.isEmpty())
  }

  @Test
  fun setSubjectPriority_onUnratedSubject_isStaged() = runTest {
    seedTracked("Algebra")
    val vm = viewModel()

    vm.setSubjectPriority("Algebra", priority(1))

    assertEquals(listOf("Algebra" to 1), vm.priorities())
    assertTrue(vm.hasSubjectChanges.value)
    assertNull(storedPriority("Algebra"))
  }

  @Test
  fun setSubjectPriority_backToTheStoredValue_isNoLongerAChange() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()

    vm.setSubjectPriority("Algebra", priority(5))
    vm.setSubjectPriority("Algebra", priority(2))

    assertEquals(listOf("Algebra" to 2), vm.priorities())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun setSubjectPriority_matchesTheSubjectIgnoringCaseAndSpaces() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()

    vm.setSubjectPriority("  ALGEBRA ", priority(4))

    // The stored spelling is kept.
    assertEquals(listOf("Algebra" to 4), vm.priorities())
  }

  @Test
  fun setSubjectPriority_unknownSubject_isIgnored() = runTest {
    val vm = viewModel()

    vm.setSubjectPriority("Nothing", priority(4))

    assertEquals(emptyList<Pair<String, Int>>(), vm.priorities())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun setSubjectPriority_untrackedSubject_isIgnored() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    val vm = viewModel()

    vm.setSubjectPriority("Algebra", priority(5))

    assertEquals(listOf("Algebra" to 3), vm.priorities())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun setSubjectPriority_clearsThePreviousSaveError() = runTest {
    recording.failDecisions = true
    val vm = viewModel()
    vm.addSubject("Chemistry")
    vm.updatePreferences(UserPreferences(userId = userId))
    assertTrue(vm.subjectsSaveFailed.value)

    vm.setSubjectPriority("Chemistry", priority(5))

    assertFalse(vm.subjectsSaveFailed.value)
  }

  @Test
  fun priorityOfASubjectUntrackedElsewhere_isNotACountedChange() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(5))
    assertTrue(vm.hasSubjectChanges.value)

    // E.g. a schedule import on the same screen untracks the subject in the repository.
    tracked.saveDecisions(userId, mapOf("Algebra" to false))

    assertFalse(vm.hasSubjectChanges.value)
  }

  // --- Untracking and re-tracking ---

  @Test
  fun untrackingAndRetracking_restoresTheStoredPriority() = runTest {
    seedTracked("Algebra", priority = 5)
    val vm = viewModel()

    vm.toggleSubject("Algebra")

    assertFalse(vm.subjects.value.single().tracked)
    assertEquals(listOf("Algebra" to 5), vm.priorities())

    vm.toggleSubject("Algebra")

    assertTrue(vm.subjects.value.single().tracked)
    assertEquals(listOf("Algebra" to 5), vm.priorities())
  }

  @Test
  fun untrackingAndRetracking_restoresTheStagedPriority() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(4))

    vm.toggleSubject("Algebra")
    vm.toggleSubject("Algebra")

    assertEquals(listOf("Algebra" to 4), vm.priorities())
  }

  @Test
  fun retrackingAStoredUntrackedSubject_restoresItsStoredPriority() = runTest {
    seedTracked("Algebra", priority = 4)
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    val vm = viewModel()

    assertEquals(listOf("Algebra" to 4), vm.priorities())
    vm.toggleSubject("Algebra")

    assertTrue(vm.subjects.value.single().tracked)
    assertEquals(listOf("Algebra" to 4), vm.priorities())
  }

  // --- Save ---

  @Test
  fun save_writesTheDecisionsBeforeThePriorities_andThenCallsOnSuccess() = runTest {
    val vm = viewModel()
    vm.addSubject("Chemistry")
    vm.setSubjectPriority("Chemistry", priority(4))

    vm.updatePreferences(UserPreferences(userId = userId)) { log += "onSuccess" }

    assertEquals(listOf("decisions", "priority:Chemistry:4", "onSuccess"), log)
    assertEquals(4, storedPriority("Chemistry"))
    assertTrue(stored().isTracked("Chemistry"))
    assertFalse(vm.subjectsSaveFailed.value)
  }

  @Test
  fun save_persistsTheDefaultForNewSubjectsTheStudentNeverRated() = runTest {
    val vm = viewModel()
    vm.addSubject("Chemistry")

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(3, storedPriority("Chemistry"))
  }

  @Test
  fun save_persistsTheDefaultForTrackedSubjectsWithoutStoredPriority_evenWithoutEdits() = runTest {
    seedTracked("Algebra")
    val vm = viewModel()

    vm.updatePreferences(UserPreferences(userId = userId))

    // No tracked flag changed, so only the priority is written.
    assertEquals(listOf("priority:Algebra:3"), log)
    assertEquals(3, storedPriority("Algebra"))
  }

  @Test
  fun save_doesNotRewriteStoredPriorities() = runTest {
    seedTracked("Algebra", priority = 4)
    tracked.saveDecisions(userId, mapOf("Biology" to true))
    val vm = viewModel()

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(listOf("priority:Biology:3"), log)
    assertEquals(4, storedPriority("Algebra"))
  }

  @Test
  fun save_writesOnlyTheChangedPriorities() = runTest {
    seedTracked("Algebra", priority = 2)
    tracked.saveDecisions(userId, mapOf("Biology" to true))
    tracked.savePriority(userId, "Biology", 3)
    val vm = viewModel()
    vm.setSubjectPriority("Biology", priority(5))

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(listOf("priority:Biology:5"), log)
    assertEquals(2, storedPriority("Algebra"))
    assertEquals(5, storedPriority("Biology"))
  }

  @Test
  fun save_neverWritesAPriorityForAnUntrackedSubject() = runTest {
    seedTracked("Algebra", priority = 2)
    tracked.saveDecisions(userId, mapOf("Biology" to false))
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(5))
    vm.toggleSubject("Algebra")

    vm.updatePreferences(UserPreferences(userId = userId))

    // Only the tracked flag is written; the untracked subjects keep their stored priority.
    assertEquals(listOf("decisions"), log)
    assertFalse(stored().isTracked("Algebra"))
    assertEquals(2, storedPriority("Algebra"))
    assertNull(storedPriority("Biology"))
  }

  @Test
  fun save_afterRetracking_writesThePriorityOnlyOnceTheSubjectIsTracked() = runTest {
    seedTracked("Algebra", priority = 2)
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    val vm = viewModel()
    vm.toggleSubject("Algebra")
    vm.setSubjectPriority("Algebra", priority(5))

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(listOf("decisions", "priority:Algebra:5"), log)
    assertTrue(stored().isTracked("Algebra"))
    assertEquals(5, storedPriority("Algebra"))
  }

  @Test
  fun save_clearsTheDraft_soTheStoredPrioritiesAreShown() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(5))

    vm.updatePreferences(UserPreferences(userId = userId))

    assertFalse(vm.hasSubjectChanges.value)
    assertEquals(listOf("Algebra" to 5), vm.priorities())

    // A second save has nothing left to write.
    log.clear()
    vm.updatePreferences(UserPreferences(userId = userId))
    assertTrue(log.isEmpty())
  }

  // --- Failures ---

  @Test
  fun save_whenSavingTheDecisionsFails_neverWritesPriorities() = runTest {
    recording.failDecisions = true
    val vm = viewModel()
    vm.addSubject("Chemistry")
    vm.setSubjectPriority("Chemistry", priority(4))
    var saved = 0

    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(listOf("decisions"), log)
    assertEquals(0, saved)
    assertTrue(vm.subjectsSaveFailed.value)
    assertEquals(listOf("Chemistry" to 4), vm.priorities())
  }

  @Test
  fun save_whenSavingAPriorityFails_staysOpenKeepsTheDraftAndCanBeRetried() = runTest {
    recording.failPriorityFor = "Chemistry"
    val vm = viewModel()
    vm.addSubject("Chemistry")
    vm.setSubjectPriority("Chemistry", priority(4))
    var saved = 0

    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    // The screen stays open: no success callback, no error screen, preferences not written.
    assertEquals(0, saved)
    assertTrue(vm.subjectsSaveFailed.value)
    assertTrue(vm.uiState.value is PreferencesUiState.Success)
    assertFalse(vm.isSaving.value)
    verify(preferences, never()).savePreferences(any())
    // The draft is intact.
    assertEquals(listOf("Chemistry" to 4), vm.priorities())
    assertTrue(vm.hasSubjectChanges.value)

    recording.failPriorityFor = null
    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(1, saved)
    assertFalse(vm.subjectsSaveFailed.value)
    assertEquals(4, storedPriority("Chemistry"))
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun save_whenOneOfSeveralPrioritiesFails_retryWritesTheMissingOnes() = runTest {
    seedTracked("Algebra")
    tracked.saveDecisions(userId, mapOf("Biology" to true))
    recording.failPriorityFor = "Biology"
    val vm = viewModel()
    var saved = 0

    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(0, saved)
    assertTrue(vm.subjectsSaveFailed.value)
    assertTrue(log.contains("priority:Biology:3"))

    recording.failPriorityFor = null
    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(1, saved)
    assertEquals(3, storedPriority("Algebra"))
    assertEquals(3, storedPriority("Biology"))
  }

  @Test
  fun save_whenThePreferencesFailAfterThePrioritiesWereWritten_keepsThePriorityDraft() = runTest {
    `when`(preferences.savePreferences(any()))
        .thenReturn(Result.failure(IllegalStateException("boom")))
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(5))
    var saved = 0

    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(0, saved)
    assertEquals(PreferencesUiState.Error(PreferencesError.SAVE_FAILED), vm.uiState.value)
    assertEquals(5, storedPriority("Algebra"))
    // The draft was not cleared, so a retry starts from what the student chose.
    assertEquals(listOf("Algebra" to 5), vm.priorities())
    assertTrue(vm.hasSubjectChanges.value)
  }

  // --- Leaving the screen, switching users ---

  @Test
  fun leavingWithoutSaving_discardsThePriorityChanges() = runTest {
    seedTracked("Algebra", priority = 2)
    val leftScreen = viewModel()
    leftScreen.setSubjectPriority("Algebra", priority(5))

    // Opening the screen again creates a fresh ViewModel.
    val reopened = viewModel()

    assertEquals(listOf("Algebra" to 2), reopened.priorities())
    assertFalse(reopened.hasSubjectChanges.value)
    assertEquals(2, storedPriority("Algebra"))
    assertTrue(log.isEmpty())
  }

  @Test
  fun anotherUserSigningIn_dropsThePriorityDraft() = runTest {
    seedTracked("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", priority(5))
    `when`(preferences.getPreferences("user-2"))
        .thenReturn(Result.success(UserPreferences(userId = "user-2")))

    auth.currentUser.value = UserAccount("user-2", null, null)

    assertEquals(emptyList<Pair<String, Int>>(), vm.priorities())
    assertFalse(vm.hasSubjectChanges.value)

    // Coming back, the first user's stored priority is shown, not the dropped draft.
    auth.currentUser.value = UserAccount(userId, null, null)

    assertEquals(listOf("Algebra" to 2), vm.priorities())
    assertFalse(vm.hasSubjectChanges.value)
  }
}
