// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventType
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.TimeOfDay
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.preferences.PreferencesScreenTestsUtils.assertSelected
import com.android.sample.ui.preferences.PreferencesScreenTestsUtils.click
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

private class FakePreferencesRepository(
    var getResult: Result<UserPreferences?> = Result.success(null),
    var saveResult: Result<Unit> = Result.success(Unit),
    var getGate: CompletableDeferred<Unit>? = null,
) : PreferencesRepository {
  var getCalls = 0
  @Volatile var saved: UserPreferences? = null

  override suspend fun getPreferences(userId: String): Result<UserPreferences?> {
    getCalls++
    getGate?.await()
    return getResult
  }

  override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
    saved = preferences
    return saveResult
  }
}

private class FakeAuthRepository(private val userId: String) : AuthRepository {
  override val currentUser: Flow<UserAccount?> =
      MutableStateFlow(UserAccount(userId, null, null, null))
  override val isAuthenticated: Boolean
    get() = true

  override val currentUserId: String
    get() = userId

  override suspend fun signInWithGoogle(idToken: String): UserAccount = throw NotImplementedError()

  override suspend fun signOut() {}
}

class PreferencesScreenTests {
  @get:Rule val composeTestRule = createComposeRule()

  private val userId = "user-1"
  private var importClicks = 0
  private var addLocationClicks = 0
  private var savedCallbacks = 0

  private fun launch(repository: FakePreferencesRepository) {
    importClicks = 0
    addLocationClicks = 0
    savedCallbacks = 0
    val authRepository = FakeAuthRepository(userId)
    val viewModel =
        PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = { importClicks++ },
          onAddLocationClick = { addLocationClicks++ },
          onSaved = { savedCallbacks++ },
      )
    }
  }

  private fun waitForSuccess() {
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(Tags.PREFERENCE_SCREEN).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitForSave(repository: FakePreferencesRepository): UserPreferences {
    composeTestRule.waitUntil(5_000) { repository.saved != null }
    return repository.saved!!
  }

  @Test
  fun loadingStateShowsNoPreferenceContent() {
    val repository = FakePreferencesRepository(getGate = CompletableDeferred())
    launch(repository)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCREEN).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertDoesNotExist()
  }

  @Test
  fun successStateWithNoStoredPreferencesShowsDefaults() {
    launch(FakePreferencesRepository(getResult = Result.success(null)))
    waitForSuccess()

    composeTestRule.onNodeWithTag(Tags.PREFERENCE_TITLE).assertIsDisplayed()
    composeTestRule.assertSelected(Tags.STUDY_TIME_MORNING)
    composeTestRule.assertSelected(Tags.STUDY_TIME_AFTERNOON)
    composeTestRule.assertSelected(Tags.SESSION_LENGTH_1_HOUR)
    composeTestRule.assertSelected(Tags.BREAK_DURATION_10_MIN)
    composeTestRule.assertSelected(Tags.BREAK_FREQUENCY_45_MIN)
  }

  @Test
  fun successStateShowsStoredPreferences() {
    val stored =
        UserPreferences(
            userId = userId,
            preferredStudyTimes = listOf(TimeOfDay.NIGHT),
            sessionLengthMinutes = 180,
            breakLengthMinutes = 20,
            breakFrequencyMinutes = 30,
        )
    launch(FakePreferencesRepository(getResult = Result.success(stored)))
    waitForSuccess()

    composeTestRule.assertSelected(Tags.STUDY_TIME_NIGHT)
    composeTestRule.assertSelected(Tags.SESSION_LENGTH_3_HOURS)
    composeTestRule.assertSelected(Tags.BREAK_DURATION_20_MIN)
    composeTestRule.assertSelected(Tags.BREAK_FREQUENCY_30_MIN)
  }

  @Test
  fun unknownStoredValuesFallBackToDefaultPills() {
    val stored =
        UserPreferences(
            userId = userId,
            sessionLengthMinutes = 999,
            breakLengthMinutes = 999,
            breakFrequencyMinutes = 999,
        )
    launch(FakePreferencesRepository(getResult = Result.success(stored)))
    waitForSuccess()

    composeTestRule.assertSelected(Tags.SESSION_LENGTH_1_HOUR)
    composeTestRule.assertSelected(Tags.BREAK_DURATION_10_MIN)
    composeTestRule.assertSelected(Tags.BREAK_FREQUENCY_45_MIN)
  }

  @Test
  fun errorStateShowsMessageAndRetryButton() {
    launch(FakePreferencesRepository(getResult = Result.failure(Exception("boom"))))

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty()
    }
    // The translated message is shown; the raw exception text never reaches the user.
    composeTestRule.onNodeWithText(loadFailedMessage()).assertIsDisplayed()
    composeTestRule.onNodeWithText("boom").assertDoesNotExist()
    composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCREEN).assertDoesNotExist()
  }

  @Test
  fun errorStateWithoutMessageShowsFallbackText() {
    launch(FakePreferencesRepository(getResult = Result.failure(Exception())))

    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText(loadFailedMessage()).assertIsDisplayed()
  }

  /** Returns the load-failure message in the device language. */
  private fun loadFailedMessage(): String =
      ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.preferences_error_load_failed)

  @Test
  fun retryReloadsPreferencesAndShowsSuccessState() {
    val repository =
        FakePreferencesRepository(getResult = Result.failure(Exception("network down")))
    launch(repository)
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty()
    }

    repository.getResult = Result.success(UserPreferences(userId = userId))
    composeTestRule.onNodeWithText("Retry").performClick()
    waitForSuccess()

    assert(repository.getCalls == 2)
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun importAndAddLocationButtonsForwardTheirCallbacks() {
    launch(FakePreferencesRepository())
    waitForSuccess()

    composeTestRule.click(Tags.IMPORT_SCHEDULE_BUTTON)
    assert(importClicks == 1 && addLocationClicks == 0)
    composeTestRule.click(Tags.ADD_STUDY_LOCATION_BUTTON)
    assert(importClicks == 1 && addLocationClicks == 1)
  }

  @Test
  fun savingWithoutChangesPersistsTheLoadedPreferences() {
    val repository = FakePreferencesRepository()
    launch(repository)
    waitForSuccess()

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()

    val saved = waitForSave(repository)
    assert(saved == UserPreferences(userId = userId))
    assert(savedCallbacks == 1)
  }

  @Test
  fun savingPersistsAllSelectedPills() {
    val repository = FakePreferencesRepository()
    launch(repository)
    waitForSuccess()

    composeTestRule.click(Tags.STUDY_TIME_MORNING) // deselect
    composeTestRule.click(Tags.STUDY_TIME_NIGHT) // select
    composeTestRule.click(Tags.SESSION_LENGTH_2_HOURS)
    composeTestRule.click(Tags.BREAK_DURATION_15_MIN)
    composeTestRule.click(Tags.BREAK_FREQUENCY_1_HOUR)
    composeTestRule.click(Tags.TRACKED_EVENT_TYPE_STUDY) // deselect
    composeTestRule.click(Tags.TRACKED_EVENT_TYPE_EXAM) // select
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()

    val saved = waitForSave(repository)
    assert(saved.userId == userId)
    assert(saved.preferredStudyTimes == listOf(TimeOfDay.AFTERNOON, TimeOfDay.NIGHT))
    assert(saved.sessionLengthMinutes == 120)
    assert(saved.breakLengthMinutes == 15)
    assert(saved.breakFrequencyMinutes == 60)
    assert(
        saved.trackedEventTypes ==
            listOf(
                EventType.EXERCISE_SESSION,
                EventType.LAB,
                EventType.PROJECT,
                EventType.EXAM,
            )
    )
    assert(savedCallbacks == 1)
  }

  @Test
  fun togglingAStudyTimeTwiceRestoresTheOriginalSet() {
    val repository = FakePreferencesRepository()
    launch(repository)
    waitForSuccess()

    composeTestRule.click(Tags.STUDY_TIME_EVENING)
    composeTestRule.click(Tags.STUDY_TIME_EVENING)
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()

    val saved = waitForSave(repository)
    assert(saved.preferredStudyTimes == listOf(TimeOfDay.MORNING, TimeOfDay.AFTERNOON))
  }

  @Test
  fun everySingleChoiceOptionIsPersistedWhenSelected() {
    val repository = FakePreferencesRepository()
    launch(repository)
    waitForSuccess()

    fun saveAndGet(): UserPreferences {
      repository.saved = null
      composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()
      return waitForSave(repository)
    }

    SessionLength.entries.forEach { option ->
      composeTestRule.click(option.testTag)
      assert(saveAndGet().sessionLengthMinutes == option.minutes)
    }
    BreakDuration.entries.forEach { option ->
      composeTestRule.click(option.testTag)
      assert(saveAndGet().breakLengthMinutes == option.minutes)
    }
    BreakFrequency.entries.forEach { option ->
      composeTestRule.click(option.testTag)
      assert(saveAndGet().breakFrequencyMinutes == option.minutes)
    }
  }

  @Test
  fun saveFailureShowsErrorStateWithMessage() {
    val repository = FakePreferencesRepository(saveResult = Result.failure(Exception("disk full")))
    launch(repository)
    waitForSuccess()

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()

    val saveFailedMessage =
        ApplicationProvider.getApplicationContext<Context>()
            .getString(R.string.preferences_error_save_failed)
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithText(saveFailedMessage).fetchSemanticsNodes().isNotEmpty()
    }
    // The translated message is shown; the raw exception text never reaches the user.
    composeTestRule.onNodeWithText("disk full").assertDoesNotExist()
    composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
  }
}
