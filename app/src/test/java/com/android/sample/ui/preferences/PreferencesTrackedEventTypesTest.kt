// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.preferences

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventType
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Unit UI tests for the "Choose event types to track" section of [PreferencesScreen] and
 * [PreferenceScreenStateless].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PreferencesTrackedEventTypesTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val userId = "user-1"
  private lateinit var repository: RecordingPreferencesRepository
  private lateinit var viewModel: PreferencesViewModel

  private class RecordingPreferencesRepository(
      private val initial: UserPreferences,
  ) : PreferencesRepository {
    var saved: UserPreferences? = null

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(initial)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      saved = preferences
      return Result.success(Unit)
    }
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    repository = RecordingPreferencesRepository(UserPreferences(userId = userId))
    val authRepository = TestAuthRepository()
    authRepository.currentUser.value = UserAccount(userId, null, null, null)
    viewModel = PreferencesViewModel(repository, authRepository, InMemoryTrackedSubjectRepository())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /**
   * Scrolls the outer vertical container so the tracked-event-types row sits above the pinned Save
   * button, then scrolls horizontally to [tag].
   */
  private fun scrollToChip(tag: String) {
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPES_ROW).performScrollTo()
    val rowBounds = composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPES_ROW).getBoundsInRoot()
    val saveBounds = composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).getBoundsInRoot()
    if (rowBounds.bottom > saveBounds.top) {
      val overlap = rowBounds.bottom - saveBounds.top + 16.dp
      composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCROLL_CONTAINER).performTouchInput {
        val start = Offset(center.x, bottom * 0.75f)
        down(start)
        moveBy(Offset(0f, -viewConfiguration.touchSlop))
        moveBy(Offset(0f, -overlap.toPx()))
        up()
      }
    }
    composeTestRule.onNodeWithTag(tag).performScrollTo()
  }

  /** Renders the section heading and all 7 chips in order with expected default selection. */
  @Test
  fun headingAndAllSevenChipsRenderInOrderWithDefaultSelection() {
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
      )
    }

    composeTestRule
        .onNodeWithTag(Tags.TRACKED_EVENT_TYPES_LABEL)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.preferences_tracked_event_types_label))

    val expectedLabels = listOf("Study", "Course", "Exercise", "Lab", "Project", "Exam", "Other")
    val defaultSelected =
        setOf(
            EventType.STUDY_SESSION,
            EventType.EXERCISE_SESSION,
            EventType.LAB,
            EventType.PROJECT,
        )

    TrackedEventType.entries.zip(expectedLabels).forEach { (option, expectedLabel) ->
      scrollToChip(option.testTag)
      val node = composeTestRule.onNodeWithTag(option.testTag)
      node
          .assertIsDisplayed()
          .assertTextEquals(expectedLabel)
          .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
      if (option.eventType in defaultSelected) {
        node.assertIsSelected()
      } else {
        node.assertIsNotSelected()
      }
    }
  }

  /** Toggling chips in [PreferenceScreenStateless] updates selection including scrolled chips. */
  @Test
  fun statelessScreenTogglesEventTypesAndScrollsToExamAndOther() {
    composeTestRule.setContent {
      var tracked by remember { mutableStateOf(PreferenceDefaults.DEFAULT_TRACKED_EVENT_TYPES) }
      PreferenceScreenStateless(
          selectedStudyTimes = listOf(StudyTime.MORNING),
          selectedSessionLength = SessionLength.ONE_HOUR,
          selectedBreakDuration = BreakDuration.TEN_MIN,
          selectedBreakFrequency = BreakFrequency.EVERY_45_MIN,
          selectedTrackedEventTypes = tracked,
          onImportClick = {},
          onAddLocationClick = {},
          onStudyTimeToggle = {},
          onSessionLengthSelect = {},
          onBreakDurationSelect = {},
          onBreakFrequencySelect = {},
          onTrackedEventTypeToggle = { type ->
            tracked = if (type in tracked) tracked - type else tracked + type
          },
          onSaveClick = {},
      )
    }

    // Deselect a default type.
    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).performClick()
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).assertIsNotSelected()

    // Scroll horizontally to Exam and Other and toggle both on.
    scrollToChip(Tags.TRACKED_EVENT_TYPE_EXAM)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_EXAM).performClick()
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_EXAM).assertIsSelected()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_OTHER)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_OTHER).performClick()
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_OTHER).assertIsSelected()
  }

  /** Toggling event types and tapping Save persists the updated [UserPreferences]. */
  @Test
  fun togglingEventTypesAndTappingSavePersistsUpdatedList() = runTest {
    var savedCallbacks = 0
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = { savedCallbacks++ },
          onBack = {},
      )
    }

    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).performClick()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_COURSE)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_COURSE).performClick()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_EXAM)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_EXAM).performClick()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()

    assertEquals(1, savedCallbacks)
    assertEquals(
        setOf(
            EventType.EXERCISE_SESSION,
            EventType.LAB,
            EventType.PROJECT,
            EventType.COURSE,
            EventType.EXAM,
        ),
        repository.saved?.trackedEventTypes?.toSet(),
    )
  }

  /** Deselecting every tracked event type is allowed and persists an empty list on Save. */
  @Test
  fun deselectingAllTrackedEventTypesAllowsSavingEmptyList() {
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = {},
      )
    }

    listOf(
            Tags.TRACKED_EVENT_TYPE_STUDY,
            Tags.TRACKED_EVENT_TYPE_EXERCISE,
            Tags.TRACKED_EVENT_TYPE_LAB,
            Tags.TRACKED_EVENT_TYPE_PROJECT,
        )
        .forEach { tag ->
          scrollToChip(tag)
          composeTestRule.onNodeWithTag(tag).performClick()
          composeTestRule.onNodeWithTag(tag).assertIsNotSelected()
        }

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()
    assertEquals(emptyList<EventType>(), repository.saved?.trackedEventTypes)
  }

  /** Deselecting an event type removes all duplicate occurrences in a single tap. */
  @Test
  fun deselectingDuplicateTrackedEventTypesRemovesAllOccurrences() {
    val repoWithDuplicates =
        RecordingPreferencesRepository(
            initial =
                UserPreferences(
                    userId = userId,
                    trackedEventTypes = listOf(EventType.STUDY_SESSION, EventType.STUDY_SESSION),
                )
        )
    val authRepository = TestAuthRepository()
    authRepository.currentUser.value = UserAccount(userId, null, null, null)
    val vmWithDuplicates =
        PreferencesViewModel(repoWithDuplicates, authRepository, InMemoryTrackedSubjectRepository())

    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = vmWithDuplicates,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = {},
      )
    }

    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).assertIsSelected().performClick()
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).assertIsNotSelected()

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()
    assertEquals(emptyList<EventType>(), repoWithDuplicates.saved?.trackedEventTypes)
  }

  /** Leaving the screen via the back button discards unsaved toggles without calling Save. */
  @Test
  fun leavingWithoutSavingDiscardsUnsavedToggles() {
    var backCalls = 0
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = { backCalls++ },
      )
    }

    scrollToChip(Tags.TRACKED_EVENT_TYPE_COURSE)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_COURSE).performClick()
    composeTestRule.onNodeWithTag(NavigationTestTags.GO_BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
    assertNull(repository.saved)
  }

  /** Deselecting then reselecting the same event type in edit mode keeps Save disabled. */
  @Test
  fun reorderingTrackedEventTypesInEditModeKeepsSaveDisabled() {
    composeTestRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = {},
      )
    }

    val save = composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON)
    save.assertIsNotEnabled()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).performClick()
    save.assertIsEnabled()
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).performClick()
    save.assertIsNotEnabled()
  }

  /** Unsaved draft toggles survive configuration changes / state restoration (rotation). */
  @Test
  fun draftTrackedEventTypesSurviveStateRestoration() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = {},
      )
    }

    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).performClick()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_EXAM)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_EXAM).performClick()

    restorationTester.emulateSavedInstanceStateRestore()

    scrollToChip(Tags.TRACKED_EVENT_TYPE_STUDY)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_STUDY).assertIsNotSelected()
    scrollToChip(Tags.TRACKED_EVENT_TYPE_EXAM)
    composeTestRule.onNodeWithTag(Tags.TRACKED_EVENT_TYPE_EXAM).assertIsSelected()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()
    assertEquals(
        setOf(EventType.EXERCISE_SESSION, EventType.LAB, EventType.PROJECT, EventType.EXAM),
        repository.saved?.trackedEventTypes?.toSet(),
    )
  }

  /** Deselecting all event types survives state restoration and persists an empty list on Save. */
  @Test
  fun emptyTrackedEventTypesSurviveStateRestoration() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onAddLocationClick = {},
          onSaved = {},
          onBack = {},
      )
    }

    listOf(
            Tags.TRACKED_EVENT_TYPE_STUDY,
            Tags.TRACKED_EVENT_TYPE_EXERCISE,
            Tags.TRACKED_EVENT_TYPE_LAB,
            Tags.TRACKED_EVENT_TYPE_PROJECT,
        )
        .forEach { tag ->
          scrollToChip(tag)
          composeTestRule.onNodeWithTag(tag).performClick()
        }

    restorationTester.emulateSavedInstanceStateRestore()

    TrackedEventType.entries.forEach { option ->
      scrollToChip(option.testTag)
      composeTestRule.onNodeWithTag(option.testTag).assertIsNotSelected()
    }
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()
    assertEquals(emptyList<EventType>(), repository.saved?.trackedEventTypes)
  }

  /** Chips remain displayed and selectable at the largest accessibility font scale. */
  @Test
  fun chipsRemainReadableAtLargestFontScale() {
    composeTestRule.setContent {
      val currentDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = currentDensity.density, fontScale = 2.0f)
      ) {
        PreferenceScreenStateless(
            selectedStudyTimes = listOf(StudyTime.MORNING),
            selectedSessionLength = SessionLength.ONE_HOUR,
            selectedBreakDuration = BreakDuration.TEN_MIN,
            selectedBreakFrequency = BreakFrequency.EVERY_45_MIN,
            selectedTrackedEventTypes = PreferenceDefaults.DEFAULT_TRACKED_EVENT_TYPES,
            onImportClick = {},
            onAddLocationClick = {},
            onStudyTimeToggle = {},
            onSessionLengthSelect = {},
            onBreakDurationSelect = {},
            onBreakFrequencySelect = {},
            onTrackedEventTypeToggle = {},
            onSaveClick = {},
        )
      }
    }

    TrackedEventType.entries.forEach { option ->
      scrollToChip(option.testTag)
      composeTestRule
          .onNodeWithTag(option.testTag)
          .assertIsDisplayed()
          .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
    }
  }
}
