// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectError
import com.android.sample.model.subject.TrackedSubjectException
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any

/** Checks the "Choose subjects to track" draft of [PreferencesViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelSubjectsTest {

  private val userId = "user-1"
  private lateinit var preferences: PreferencesRepository
  private lateinit var tracked: InMemoryTrackedSubjectRepository
  private lateinit var auth: TestAuthRepository

  @Before
  fun setUp() = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    preferences = mock(PreferencesRepository::class.java)
    `when`(preferences.getPreferences(userId))
        .thenReturn(Result.success(UserPreferences(userId = userId)))
    `when`(preferences.savePreferences(any())).thenReturn(Result.success(Unit))
    tracked = InMemoryTrackedSubjectRepository()
    auth = TestAuthRepository()
    auth.currentUser.value = UserAccount(userId, null, null, null)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(repository: TrackedSubjectRepository = tracked) =
      PreferencesViewModel(preferences, auth, repository)

  private suspend fun stored() = tracked.observeDecisions(userId).first().getOrThrow()

  private fun PreferencesViewModel.items() = subjects.value.map { it.spelling to it.tracked }

  @Test
  fun subjects_showStoredDecisionsSortedIgnoringCase() = runTest {
    tracked.saveDecisions(userId, mapOf("physics" to true, "Algebra" to false, "Biology" to true))

    val vm = viewModel()

    assertEquals(
        listOf("Algebra" to false, "Biology" to true, "physics" to true),
        vm.items(),
    )
  }

  @Test
  fun subjects_followLaterChangesOfTheStoredDecisions() = runTest {
    val vm = viewModel()
    assertEquals(emptyList<Pair<String, Boolean>>(), vm.items())

    tracked.saveDecisions(userId, mapOf("Algebra" to true))

    assertEquals(listOf("Algebra" to true), vm.items())
  }

  @Test
  fun addSubject_stagesATrackedSubjectWithoutWriting() = runTest {
    val vm = viewModel()

    assertTrue(vm.addSubject("  Chemistry "))

    assertEquals(listOf("Chemistry" to true), vm.items())
    assertTrue(vm.hasSubjectChanges.value)
    assertEquals(0, stored().decidedCount)
  }

  @Test
  fun addSubject_blankName_isRejected() = runTest {
    val vm = viewModel()

    assertFalse(vm.addSubject("   "))
    assertFalse(vm.addSubject(""))

    assertEquals(emptyList<Pair<String, Boolean>>(), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun addSubject_tooLongName_isRejected() = runTest {
    val vm = viewModel()

    assertFalse(vm.addSubject("x".repeat(MAX_SUBJECT_LENGTH + 1)))
    assertTrue(vm.addSubject("x".repeat(MAX_SUBJECT_LENGTH)))
  }

  @Test
  fun addSubject_duplicateIgnoringCaseAndSpaces_marksItTrackedWithoutDuplicating() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to false))
    val vm = viewModel()

    assertTrue(vm.addSubject("  ALGEBRA "))

    // The stored spelling is kept.
    assertEquals(listOf("Algebra" to true), vm.items())
    assertTrue(vm.hasSubjectChanges.value)
  }

  @Test
  fun addSubject_alreadyTrackedSubject_changesNothing() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    // A stored priority, so there is no default left to store.
    tracked.savePriority(userId, "Algebra", 3)
    val vm = viewModel()

    assertTrue(vm.addSubject("algebra"))

    assertEquals(listOf("Algebra" to true), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun addSubject_isCappedAtFiftySubjects_butExistingOnesCanStillBeToggledAndRetracked() = runTest {
    tracked.saveDecisions(userId, (1..MAX_SUBJECTS).associate { "Subject $it" to true })
    val vm = viewModel()
    assertEquals(MAX_SUBJECTS, vm.subjects.value.size)

    assertFalse(vm.addSubject("One too many"))
    assertEquals(MAX_SUBJECTS, vm.subjects.value.size)

    vm.toggleSubject("Subject 1")
    assertFalse(vm.subjects.value.first { it.spelling == "Subject 1" }.tracked)
    // Adding an existing subject is not a new subject, so the cap does not block it.
    assertTrue(vm.addSubject("subject 1"))
    assertTrue(vm.subjects.value.first { it.spelling == "Subject 1" }.tracked)
  }

  @Test
  fun toggleSubject_flipsTheDraftWithoutWriting() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    val vm = viewModel()

    vm.toggleSubject("Algebra")

    assertEquals(listOf("Algebra" to false), vm.items())
    assertTrue(vm.hasSubjectChanges.value)
    assertTrue(stored().isTracked("Algebra"))
  }

  @Test
  fun toggleSubject_twice_goesBackToUnchanged() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    // A stored priority, so there is no default left to store.
    tracked.savePriority(userId, "Algebra", 3)
    val vm = viewModel()

    vm.toggleSubject("Algebra")
    vm.toggleSubject("Algebra")

    assertEquals(listOf("Algebra" to true), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun toggleSubject_unknownSubject_isIgnored() = runTest {
    val vm = viewModel()

    vm.toggleSubject("Nothing")

    assertEquals(emptyList<Pair<String, Boolean>>(), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun leavingAllSubjectsUntickedIsAllowed() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true, "Biology" to true))
    val vm = viewModel()

    vm.toggleSubject("Algebra")
    vm.toggleSubject("Biology")

    assertEquals(0, vm.subjects.value.count { it.tracked })
    var saved = false
    vm.updatePreferences(UserPreferences(userId = userId)) { saved = true }
    assertTrue(saved)
    assertEquals(0, stored().trackedCount)
    assertEquals(2, stored().decidedCount)
  }

  @Test
  fun updatePreferences_persistsTheStagedSubjectsBeforeOnSuccess() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    val vm = viewModel()
    vm.toggleSubject("Algebra")
    vm.addSubject("Chemistry")

    var storedWhenSaved: Map<String, Boolean>? = null
    vm.updatePreferences(UserPreferences(userId = userId)) {
      storedWhenSaved =
          runBlocking { stored() }.decisions.values.associate { it.spelling to it.tracked }
    }

    assertEquals(mapOf("Algebra" to false, "Chemistry" to true), storedWhenSaved)
    assertFalse(vm.hasSubjectChanges.value)
    assertFalse(vm.subjectsSaveFailed.value)
  }

  @Test
  fun updatePreferences_withoutSubjectEdits_doesNotTouchTheSubjectRepository() = runTest {
    var writes = 0
    val counting =
        object : TrackedSubjectRepository by tracked {
          override suspend fun saveDecisions(ownerId: String, decisions: Map<String, Boolean>) =
              tracked.saveDecisions(ownerId, decisions).also { writes++ }
        }
    val vm = viewModel(counting)

    vm.updatePreferences(UserPreferences(userId = userId))

    assertEquals(0, writes)
  }

  @Test
  fun updatePreferences_whenSubjectsFail_keepsTheDraftAllowsRetryAndSkipsPreferences() = runTest {
    var failing = true
    val flaky =
        object : TrackedSubjectRepository by tracked {
          override suspend fun saveDecisions(ownerId: String, decisions: Map<String, Boolean>) =
              if (failing) {
                Result.failure(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
              } else {
                tracked.saveDecisions(ownerId, decisions)
              }
        }
    val vm = viewModel(flaky)
    vm.addSubject("Chemistry")
    var saved = 0

    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    // Screen stays open: no success callback, no error screen, the draft is intact.
    assertEquals(0, saved)
    assertTrue(vm.subjectsSaveFailed.value)
    assertTrue(vm.uiState.value is PreferencesUiState.Success)
    assertEquals(listOf("Chemistry" to true), vm.items())
    assertFalse(vm.isSaving.value)
    org.mockito.kotlin.verify(preferences, org.mockito.kotlin.never()).savePreferences(any())

    failing = false
    vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

    assertEquals(1, saved)
    assertFalse(vm.subjectsSaveFailed.value)
    assertTrue(stored().isTracked("Chemistry"))
  }

  @Test
  fun updatePreferences_whenPreferencesFailAfterSubjectsWereSaved_keepsSubjectsAndEdits() =
      runTest {
        `when`(preferences.savePreferences(any()))
            .thenReturn(Result.failure(IllegalStateException("boom")))
        tracked.saveDecisions(userId, mapOf("Algebra" to true))
        val vm = viewModel()
        vm.toggleSubject("Algebra")
        var saved = 0

        vm.updatePreferences(UserPreferences(userId = userId)) { saved++ }

        // The subjects are already stored, the screen shows the error, and the draft is kept.
        assertFalse(stored().isTracked("Algebra"))
        assertEquals(PreferencesUiState.Error(PreferencesError.SAVE_FAILED), vm.uiState.value)
        assertEquals(0, saved)
        assertEquals(listOf("Algebra" to false), vm.items())
        assertTrue(vm.hasSubjectChanges.value)
        assertFalse(vm.subjectsSaveFailed.value)
      }

  @Test
  fun subjects_draftSurvivesAnImportThatTracksNewSubjects() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    val vm = viewModel()
    vm.toggleSubject("Algebra")

    // An import on the same screen tracks Physics in the repository.
    tracked.saveDecisions(userId, mapOf("Physics" to true))

    assertEquals(listOf("Algebra" to false, "Physics" to true), vm.items())
    vm.updatePreferences(UserPreferences(userId = userId))
    assertFalse(stored().isTracked("Algebra"))
    assertTrue(stored().isTracked("Physics"))
  }

  @Test
  fun editingAgainAfterAFailedSave_clearsTheError() = runTest {
    val failing =
        object : TrackedSubjectRepository by tracked {
          override suspend fun saveDecisions(ownerId: String, decisions: Map<String, Boolean>) =
              Result.failure<Unit>(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
        }
    val vm = viewModel(failing)
    vm.addSubject("Chemistry")
    vm.updatePreferences(UserPreferences(userId = userId))
    assertTrue(vm.subjectsSaveFailed.value)

    vm.addSubject("Biology")

    assertFalse(vm.subjectsSaveFailed.value)
  }

  @Test
  fun subjects_resetWhenAnotherUserSignsIn() = runTest {
    val vm = viewModel()
    vm.addSubject("Chemistry")
    `when`(preferences.getPreferences("user-2"))
        .thenReturn(Result.success(UserPreferences(userId = "user-2")))

    auth.currentUser.value = UserAccount("user-2", null, null, null)

    assertEquals(emptyList<Pair<String, Boolean>>(), vm.items())
    assertFalse(vm.hasSubjectChanges.value)
  }

  @Test
  fun subjects_keepTheDraftWhenTheSameUserIsEmittedAgain() = runTest {
    val vm = viewModel()
    vm.addSubject("Chemistry")

    auth.currentUser.value = UserAccount(userId, "Name", null, null)

    assertEquals(listOf("Chemistry" to true), vm.items())
  }

  @Test
  fun subjects_keepLastKnownDecisionsWhenObservingFails() = runTest {
    tracked.saveDecisions(userId, mapOf("Algebra" to true))
    val unreadable =
        object : TrackedSubjectRepository by tracked {
          override fun observeDecisions(ownerId: String) = flow {
            emit(tracked.observeDecisions(ownerId).first())
            emit(Result.failure(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE)))
          }
        }

    val vm = viewModel(unreadable)

    assertEquals(listOf("Algebra" to true), vm.items())
  }
}
