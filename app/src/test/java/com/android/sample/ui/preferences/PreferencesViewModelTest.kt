// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.preferences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationResync
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelTest {

  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var repository: PreferencesRepository
  private lateinit var authRepository: TestAuthRepository
  private val userId = "testUser123"

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    repository = mock(PreferencesRepository::class.java)
    authRepository = TestAuthRepository()
    authRepository.currentUser.value = UserAccount(userId, null, null, null)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun init_loadsPreferences_successWithExistingPreferences() = runTest {
    val existingPrefs = UserPreferences(userId = userId, sessionLengthMinutes = 60)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(existingPrefs))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    val state = viewModel.uiState.value
    assertTrue(state is PreferencesUiState.Success)
    assertEquals(existingPrefs, (state as PreferencesUiState.Success).preferences)
  }

  @Test
  fun init_loadsPreferences_successWithNullPreferences_fallsBackToDefault() = runTest {
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(null))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    val state = viewModel.uiState.value
    assertTrue(state is PreferencesUiState.Success)
    val successState = state as PreferencesUiState.Success
    assertEquals(userId, successState.preferences.userId)
  }

  @Test
  fun init_loadsPreferences_failure_setsErrorState() = runTest {
    `when`(repository.getPreferences(userId))
        .thenReturn(Result.failure(RuntimeException("Network error")))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    // The raw exception text is not exposed; the UI shows the translated load-failure message.
    assertEquals(PreferencesUiState.Error(PreferencesError.LOAD_FAILED), viewModel.uiState.value)
  }

  @Test
  fun init_withoutSignedInUser_setsErrorState() = runTest {
    authRepository.currentUser.value = null

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    assertEquals(
        PreferencesUiState.Error(PreferencesError.NO_SIGNED_IN_USER),
        viewModel.uiState.value,
    )
  }

  @Test
  fun init_loadsPreferences_failureWithoutMessage_setsLoadFailedError() = runTest {
    val exception = RuntimeException(null as String?)
    `when`(repository.getPreferences(userId)).thenReturn(Result.failure(exception))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    assertEquals(PreferencesUiState.Error(PreferencesError.LOAD_FAILED), viewModel.uiState.value)
  }

  @Test
  fun updatePreferences_success_updatesUiStateToSuccess() = runTest {
    val initialPrefs = UserPreferences(userId = userId)
    val updatedPrefs = initialPrefs.copy(sessionLengthMinutes = 90)

    `when`(repository.getPreferences(userId)).thenReturn(Result.success(initialPrefs))
    `when`(repository.savePreferences(updatedPrefs)).thenReturn(Result.success(Unit))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    viewModel.updatePreferences(updatedPrefs)

    val state = viewModel.uiState.value
    assertTrue(state is PreferencesUiState.Success)
    assertEquals(updatedPrefs, (state as PreferencesUiState.Success).preferences)
    verify(repository).savePreferences(updatedPrefs)
  }

  @Test
  fun updatePreferences_success_invokesCallback() = runTest {
    val updatedPrefs = UserPreferences(userId = userId)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(null))
    `when`(repository.savePreferences(updatedPrefs)).thenReturn(Result.success(Unit))
    var callbackCalls = 0
    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    viewModel.updatePreferences(updatedPrefs) { callbackCalls++ }

    assertEquals(1, callbackCalls)
  }

  @Test
  fun updatePreferences_success_marksOnboardingComplete() = runTest {
    val updatedPrefs = UserPreferences(userId = userId)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(null))
    `when`(repository.savePreferences(updatedPrefs)).thenReturn(Result.success(Unit))
    val fakeStore =
        object : com.android.sample.model.preferences.OnboardingStore {
          var completed = false

          override fun hasCompletedOnboarding(userId: String): Boolean = completed

          override fun setCompletedOnboarding(userId: String, completed: Boolean) {
            this.completed = completed
          }
        }
    val viewModel =
        PreferencesViewModel(
            repository,
            authRepository,
            InMemoryTrackedSubjectRepository(),
            onboardingStore = fakeStore,
        )

    viewModel.updatePreferences(updatedPrefs)

    assertEquals(true, fakeStore.hasCompletedOnboarding(userId))
  }

  @Test
  fun updatePreferences_failure_updatesUiStateToError() = runTest {
    val initialPrefs = UserPreferences(userId = userId)
    val updatedPrefs = initialPrefs.copy(sessionLengthMinutes = 90)

    `when`(repository.getPreferences(userId)).thenReturn(Result.success(initialPrefs))
    `when`(repository.savePreferences(updatedPrefs))
        .thenReturn(Result.failure(RuntimeException("Save failed")))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    viewModel.updatePreferences(updatedPrefs)

    assertEquals(PreferencesUiState.Error(PreferencesError.SAVE_FAILED), viewModel.uiState.value)
    // Save is re-enabled so the user can try again.
    assertFalse(viewModel.isSaving.value)
  }

  @Test
  fun updatePreferences_whileSaveInFlight_ignoresRepeatedCalls() = runTest {
    val prefs = UserPreferences(userId = userId)
    val repository = SuspendingSaveRepository(prefs)
    var callbackCalls = 0
    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    // Rapid taps on Save: only the first one may reach the repository.
    viewModel.updatePreferences(prefs) { callbackCalls++ }
    viewModel.updatePreferences(prefs) { callbackCalls++ }
    viewModel.updatePreferences(prefs) { callbackCalls++ }
    assertTrue(viewModel.isSaving.value)

    repository.pendingSave.complete(Result.success(Unit))

    assertEquals(1, repository.saveCalls)
    assertEquals(1, callbackCalls)
    assertFalse(viewModel.isSaving.value)
  }

  @Test
  fun updatePreferences_isSavingIsFalseBeforeAnySave() = runTest {
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(null))

    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    assertFalse(viewModel.isSaving.value)
  }

  @Test
  fun updatePreferences_afterFailure_allowsRetry() = runTest {
    val prefs = UserPreferences(userId = userId)
    val repository = SuspendingSaveRepository(prefs)
    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())

    viewModel.updatePreferences(prefs)
    repository.pendingSave.complete(Result.failure(RuntimeException("Save failed")))
    assertFalse(viewModel.isSaving.value)

    // A failed save must not leave the screen stuck: a new attempt reaches the repository.
    repository.pendingSave = CompletableDeferred()
    viewModel.updatePreferences(prefs)

    assertEquals(2, repository.saveCalls)
  }

  /** Repository whose save stays in flight until [pendingSave] is completed by the test. */
  private class SuspendingSaveRepository(private val loaded: UserPreferences) :
      PreferencesRepository {
    var pendingSave = CompletableDeferred<Result<Unit>>()
    var saveCalls = 0

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(loaded)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      saveCalls++
      return pendingSave.await()
    }
  }

  /**
   * A save that changes the break length rebuilds the notifications, even when the screen closes
   * right after the save and clears the view model, as going back does.
   */
  @Test
  fun updatePreferences_newBreakLength_resyncsTheNotifications() = runTest {
    val stored = UserPreferences(userId = userId, breakLengthMinutes = 10)
    val updated = stored.copy(breakLengthMinutes = 15)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(stored))
    `when`(repository.savePreferences(updated)).thenReturn(Result.success(Unit))
    val scheduler = FakeSessionNotificationScheduler()
    val store = ViewModelStore()
    val viewModel =
        ViewModelProvider(
            store,
            PreferencesViewModelFactory(
                repository,
                authRepository,
                InMemoryTrackedSubjectRepository(),
                notificationResync = resyncWith(scheduler),
            ),
        )[PreferencesViewModel::class.java]

    viewModel.updatePreferences(updated) { store.clear() }
    advanceUntilIdle()

    assertEquals(1, scheduler.rescheduled.size)
  }

  /** A save that changes only the break frequency rebuilds the notifications. */
  @Test
  fun updatePreferences_newBreakFrequency_resyncsTheNotifications() = runTest {
    val stored = UserPreferences(userId = userId, breakFrequencyMinutes = 45)
    val updated = stored.copy(breakFrequencyMinutes = 30)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(stored))
    `when`(repository.savePreferences(updated)).thenReturn(Result.success(Unit))
    val scheduler = FakeSessionNotificationScheduler()
    val viewModel =
        PreferencesViewModel(
            repository,
            authRepository,
            InMemoryTrackedSubjectRepository(),
            notificationResync = resyncWith(scheduler),
        )

    viewModel.updatePreferences(updated)
    advanceUntilIdle()

    assertEquals(1, scheduler.rescheduled.size)
  }

  /** A save that keeps the break settings leaves the notifications alone. */
  @Test
  fun updatePreferences_sameBreakSettings_doesNotResync() = runTest {
    val stored = UserPreferences(userId = userId)
    val updated = stored.copy(sessionLengthMinutes = 90)
    `when`(repository.getPreferences(userId)).thenReturn(Result.success(stored))
    `when`(repository.savePreferences(updated)).thenReturn(Result.success(Unit))
    val scheduler = FakeSessionNotificationScheduler()
    val viewModel =
        PreferencesViewModel(
            repository,
            authRepository,
            InMemoryTrackedSubjectRepository(),
            notificationResync = resyncWith(scheduler),
        )

    viewModel.updatePreferences(updated)
    advanceUntilIdle()

    assertTrue(scheduler.rescheduled.isEmpty())
  }

  /** Builds a resync into [scheduler] whose events read takes a second to answer. */
  private fun resyncWith(scheduler: FakeSessionNotificationScheduler) =
      SessionNotificationResync(
          authRepository,
          object : EventsRepository by InMemoryEventsRepository() {
            override fun observeEvents(
                ownerId: String,
                from: Instant,
                to: Instant,
            ): Flow<Result<List<PersonalEvent>>> = flow {
              delay(1_000.milliseconds)
              emit(Result.success(emptyList()))
            }
          },
          repository,
          scheduler,
      )

  @Test
  fun factory_createsPreferencesViewModel_andRejectsOtherTypes() {
    val factory =
        PreferencesViewModelFactory(repository, authRepository, InMemoryTrackedSubjectRepository())

    assertThrows(IllegalArgumentException::class.java) {
      factory.create(OtherViewModel::class.java)
    }
  }

  private class OtherViewModel : ViewModel()
}
