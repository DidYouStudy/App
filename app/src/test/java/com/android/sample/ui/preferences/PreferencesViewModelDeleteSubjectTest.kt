// Co-authored-by: Claude Sonnet 5.5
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

/** Checks deleting subjects in [PreferencesViewModel]: the draft, the Save order and failures. */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelDeleteSubjectTest {

  private val userId = "user-1"
  private lateinit var preferences: PreferencesRepository
  private lateinit var tracked: InMemoryTrackedSubjectRepository
  private lateinit var auth: TestAuthRepository
  private lateinit var recording: RecordingTrackedSubjectRepository
  private val log = mutableListOf<String>()

  /** Wraps [delegate], logs every write in [log] and can be told to fail deletions. */
  private class RecordingTrackedSubjectRepository(
      private val delegate: TrackedSubjectRepository,
      private val log: MutableList<String>,
  ) : TrackedSubjectRepository by delegate {
    var failDeletions = false

    override suspend fun deleteSubjects(
        ownerId: String,
        subjects: Collection<String>,
    ): Result<Unit> {
      log += "delete:${subjects.joinToString()}"
      return if (failDeletions) {
        Result.failure(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
      } else {
        delegate.deleteSubjects(ownerId, subjects)
      }
    }

    override suspend fun saveDecisions(
        ownerId: String,
        decisions: Map<String, Boolean>,
    ): Result<Unit> {
      log += "decisions"
      return delegate.saveDecisions(ownerId, decisions)
    }

    override suspend fun savePriority(
        ownerId: String,
        subject: String,
        priority: Int,
    ): Result<Unit> {
      log += "priority:$subject:$priority"
      return delegate.savePriority(ownerId, subject, priority)
    }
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

  private fun viewModel() = PreferencesViewModel(preferences, auth, recording)

  private fun PreferencesViewModel.save(onSuccess: () -> Unit = {}) =
      updatePreferences(UserPreferences(userId = userId), onSuccess)

  private fun PreferencesViewModel.items() =
      subjects.value.map { Triple(it.spelling, it.tracked, it.priority.value) }

  private suspend fun stored() = tracked.observeDecisions(userId).first().getOrThrow()

  /** Stores [subject] as tracked with [priority], so nothing is left for Save to write. */
  private suspend fun seed(subject: String, priority: Int = 3) {
    tracked.saveDecisions(userId, mapOf(subject to true))
    tracked.savePriority(userId, subject, priority)
  }

  // The deleted card leaves the list and Save gets something to write, but storage is untouched.
  @Test
  fun removeSubject_hidesItAndCountsAsAChangeWithoutWriting() = runTest {
    seed("Algebra")
    seed("Biology")
    val vm = viewModel()
    assertFalse(vm.hasSubjectChanges.value)

    vm.removeSubject("Algebra")

    assertEquals(listOf(Triple("Biology", true, 3)), vm.items())
    assertTrue(vm.hasSubjectChanges.value)
    assertTrue(stored().isTracked("Algebra"))
    assertTrue(log.isEmpty())
  }

  // Save deletes the stored subject under its stored spelling, however it was named in the call.
  @Test
  fun save_deletesTheRemovedSubjectAndThenHasNothingLeftToWrite() = runTest {
    seed("Algebra")
    val vm = viewModel()
    vm.removeSubject("  ALGEBRA ")
    var saved = 0

    vm.save { saved++ }

    assertEquals(listOf("delete:Algebra"), log)
    assertEquals(1, saved)
    assertFalse(stored().isDecided("Algebra"))
    assertFalse(vm.hasSubjectChanges.value)
    log.clear()
    vm.save()
    assertTrue(log.isEmpty())
  }

  // A subject that is not ticked is stored too, so it can be deleted the same way.
  @Test
  fun removeSubject_untrackedSubjectIsDeletedOnSave() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    val vm = viewModel()

    vm.removeSubject("Algebra")
    vm.save()

    assertEquals(listOf("delete:Algebra"), log)
    assertFalse(stored().isDecided("Algebra"))
  }

  // A subject only added in the draft is simply dropped: there is nothing to delete or write.
  @Test
  fun removeSubject_notYetSavedSubjectIsOnlyDroppedFromTheDraft() = runTest {
    val vm = viewModel()
    vm.addSubject("Chemistry")

    vm.removeSubject("chemistry")

    assertTrue(vm.items().isEmpty())
    assertFalse(vm.hasSubjectChanges.value)
    vm.save()
    assertTrue(log.isEmpty())
  }

  // Unsaved ticks and priorities of a deleted subject are discarded, not written after deletion.
  @Test
  fun removeSubject_discardsItsUnsavedTickAndPriority() = runTest {
    seed("Algebra", priority = 2)
    val vm = viewModel()
    vm.setSubjectPriority("Algebra", SubjectPriority(5))
    vm.toggleSubject("Algebra")

    vm.removeSubject("Algebra")
    vm.save()

    assertEquals(listOf("delete:Algebra"), log)
    assertFalse(stored().isDecided("Algebra"))
  }

  // Deleting a name that is not in the list changes nothing.
  @Test
  fun removeSubject_unknownSubjectIsIgnored() = runTest {
    seed("Algebra")
    val vm = viewModel()

    vm.removeSubject("Nothing")

    assertEquals(listOf(Triple("Algebra", true, 3)), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  // Adding a deleted name again starts over: new spelling, default priority, delete before write.
  @Test
  fun addSubject_afterRemoving_startsFreshAndDeletesTheOldEntryFirst() = runTest {
    seed("Algebra", priority = 5)
    val vm = viewModel()
    vm.removeSubject("Algebra")

    assertTrue(vm.addSubject("algebra"))

    assertEquals(listOf(Triple("algebra", true, 3)), vm.items())
    vm.save()
    assertEquals(listOf("delete:Algebra", "decisions", "priority:algebra:3"), log)
    assertEquals(listOf("algebra"), stored().trackedSubjects)
    assertEquals(SubjectPriority(3), stored().priorityOf("algebra"))
  }

  // Picking the deleted entry's old priority for the re-added subject is still written.
  @Test
  fun setSubjectPriority_afterReAdding_toTheDeletedPriorityIsStillSaved() = runTest {
    seed("Algebra", priority = 5)
    val vm = viewModel()
    vm.removeSubject("Algebra")
    vm.addSubject("Algebra")

    vm.setSubjectPriority("Algebra", SubjectPriority(5))
    vm.save()

    assertEquals(SubjectPriority(5), stored().priorityOf("Algebra"))
  }

  // A re-added subject that is then unticked is stored as untracked, without the old priority.
  @Test
  fun toggleSubject_afterReAdding_savesAnUntrackedSubjectWithoutPriority() = runTest {
    seed("Algebra", priority = 5)
    val vm = viewModel()
    vm.removeSubject("Algebra")
    vm.addSubject("Algebra")

    vm.toggleSubject("Algebra")
    vm.save()

    assertTrue(stored().isDecided("Algebra"))
    assertFalse(stored().isTracked("Algebra"))
    assertNull(stored().priorityOf("Algebra"))
  }

  // Deleting frees a place when the list is at its maximum size.
  @Test
  fun removeSubject_atTheLimitAllowsAddingAnotherSubject() = runTest {
    tracked.saveDecisions(userId, (1..MAX_SUBJECTS).associate { "Subject $it" to true })
    val vm = viewModel()
    assertFalse(vm.addSubject("One more"))

    vm.removeSubject("Subject 1")

    assertTrue(vm.addSubject("One more"))
    assertEquals(MAX_SUBJECTS, vm.subjects.value.size)
  }

  // A failed deletion writes nothing else, keeps the draft and succeeds when retried.
  @Test
  fun save_whenDeletingFails_keepsTheDraftAndCanBeRetried() = runTest {
    seed("Algebra")
    recording.failDeletions = true
    val vm = viewModel()
    vm.removeSubject("Algebra")
    vm.addSubject("Chemistry")
    var saved = 0

    vm.save { saved++ }

    assertEquals(listOf("delete:Algebra"), log)
    assertTrue(vm.subjectsSaveFailed.value)
    assertEquals(0, saved)
    assertEquals(listOf(Triple("Chemistry", true, 3)), vm.items())
    verify(preferences, never()).savePreferences(any())

    recording.failDeletions = false
    vm.save { saved++ }

    assertEquals(1, saved)
    assertFalse(vm.subjectsSaveFailed.value)
    assertFalse(stored().isDecided("Algebra"))
    assertTrue(stored().isTracked("Chemistry"))
  }

  // Deleting after a failed save clears the error message.
  @Test
  fun removeSubject_clearsThePreviousSaveError() = runTest {
    seed("Algebra")
    seed("Biology")
    recording.failDeletions = true
    val vm = viewModel()
    vm.removeSubject("Algebra")
    vm.save()
    assertTrue(vm.subjectsSaveFailed.value)

    vm.removeSubject("Biology")

    assertFalse(vm.subjectsSaveFailed.value)
  }

  // If only the preferences fail to save, the deleted subject stays gone.
  @Test
  fun save_whenPreferencesFailAfterDeleting_keepsTheSubjectHidden() = runTest {
    `when`(preferences.savePreferences(any()))
        .thenReturn(Result.failure(IllegalStateException("boom")))
    seed("Algebra")
    val vm = viewModel()
    vm.removeSubject("Algebra")

    vm.save()

    assertEquals(PreferencesUiState.Error(PreferencesError.SAVE_FAILED), vm.uiState.value)
    assertTrue(vm.items().isEmpty())
    assertFalse(stored().isDecided("Algebra"))
  }

  // Opening the screen again without saving brings the deleted subject back.
  @Test
  fun leavingWithoutSaving_keepsTheSubject() = runTest {
    seed("Algebra")
    viewModel().removeSubject("Algebra")

    val reopened = viewModel()

    assertEquals(listOf(Triple("Algebra", true, 3)), reopened.items())
    assertTrue(log.isEmpty())
  }

  // Signing out drops the pending deletion, so it is never applied to a later session.
  @Test
  fun signingOut_dropsThePendingDeletion() = runTest {
    seed("Algebra")
    val vm = viewModel()
    vm.removeSubject("Algebra")

    auth.currentUser.value = null
    assertTrue(vm.items().isEmpty())
    assertFalse(vm.hasSubjectChanges.value)
    vm.removeSubject("Algebra")
    auth.currentUser.value = UserAccount(userId, null, null)

    assertEquals(listOf(Triple("Algebra", true, 3)), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }
}
