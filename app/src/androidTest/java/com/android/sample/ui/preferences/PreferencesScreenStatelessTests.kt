// Co-authored-by: Claude AI Agent
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.preferences

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.preferences.PreferencesScreenTestsUtils.assertSelected
import com.android.sample.ui.preferences.PreferencesScreenTestsUtils.click
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class PreferencesScreenStatelessTests {
  @get:Rule val composeTestRule = createComposeRule()

  private var importClicks = 0
  private var addLocationClicks = 0
  private var saveClicks = 0

  @Before
  fun setUp() {
    importClicks = 0
    addLocationClicks = 0
    saveClicks = 0
    composeTestRule.setContent {
      var times by remember { mutableStateOf(setOf(StudyTime.MORNING, StudyTime.AFTERNOON)) }
      var session by remember { mutableStateOf(SessionLength.ONE_HOUR) }
      var breakDuration by remember { mutableStateOf(BreakDuration.TEN_MIN) }
      var breakFrequency by remember { mutableStateOf(BreakFrequency.EVERY_45_MIN) }
      var trackedTypes by remember {
        mutableStateOf(PreferenceDefaults.DEFAULT_TRACKED_EVENT_TYPES)
      }

      PreferenceScreenStateless(
          selectedStudyTimes = times.toList(),
          selectedSessionLength = session,
          selectedBreakDuration = breakDuration,
          selectedBreakFrequency = breakFrequency,
          selectedTrackedEventTypes = trackedTypes,
          onImportClick = { importClicks++ },
          onAddLocationClick = { addLocationClicks++ },
          onStudyTimeToggle = { time -> times = if (time in times) times - time else times + time },
          onSessionLengthSelect = { session = it },
          onBreakDurationSelect = { breakDuration = it },
          onBreakFrequencySelect = { breakFrequency = it },
          onTrackedEventTypeToggle = { type ->
            trackedTypes = if (type in trackedTypes) trackedTypes - type else trackedTypes + type
          },
          onSaveClick = { saveClicks++ },
      )
    }
  }

  private fun assertNotSelected(tag: String) {
    composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsNotSelected()
  }

  @Test
  fun displayAllStaticComponents() {
    composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.PREFERENCE_SCROLL_CONTAINER).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun displayAllSectionLabelsAndButtons() {
    val labelsAndTexts =
        listOf(
            Tags.IMPORT_SCHEDULE_LABEL,
            Tags.STUDY_LOCATIONS_LABEL,
            Tags.STUDY_TIME_LABEL,
            Tags.SESSION_LENGTH_LABEL,
            Tags.BREAK_DURATION_LABEL,
            Tags.BREAK_FREQUENCY_LABEL,
            Tags.TRACKED_EVENT_TYPES_LABEL,
        )
    labelsAndTexts.forEach { tag ->
      composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
    }
    composeTestRule.onNodeWithTag(Tags.IMPORT_SCHEDULE_BUTTON).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).assertIsDisplayed()
  }

  @Test
  fun displayAllPreferencePillsWithTheirLabels() {
    val allOptions: List<PreferenceOption> =
        StudyTime.entries + SessionLength.entries + BreakDuration.entries + BreakFrequency.entries
    allOptions.forEach { option ->
      composeTestRule
          .onNodeWithTag(option.testTag)
          .performScrollTo()
          .assertIsDisplayed()
          .assertTextEquals(option.label)
    }
  }

  @Test
  fun initialSelectionMatchesProvidedPreferences() {
    // study times: morning + afternoon
    composeTestRule.assertSelected(Tags.STUDY_TIME_MORNING)
    composeTestRule.assertSelected(Tags.STUDY_TIME_AFTERNOON)
    assertNotSelected(Tags.STUDY_TIME_EVENING)
    assertNotSelected(Tags.STUDY_TIME_NIGHT)
    // session length: 1 hour
    composeTestRule.assertSelected(Tags.SESSION_LENGTH_1_HOUR)
    assertNotSelected(Tags.SESSION_LENGTH_30_MIN)
    assertNotSelected(Tags.SESSION_LENGTH_2_HOURS)
    assertNotSelected(Tags.SESSION_LENGTH_3_HOURS)
    // break duration: 10 min
    composeTestRule.assertSelected(Tags.BREAK_DURATION_10_MIN)
    assertNotSelected(Tags.BREAK_DURATION_5_MIN)
    assertNotSelected(Tags.BREAK_DURATION_15_MIN)
    assertNotSelected(Tags.BREAK_DURATION_20_MIN)
    // break frequency: 45 min
    composeTestRule.assertSelected(Tags.BREAK_FREQUENCY_45_MIN)
    assertNotSelected(Tags.BREAK_FREQUENCY_30_MIN)
    assertNotSelected(Tags.BREAK_FREQUENCY_1_HOUR)
    // tracked event types: Study, Exercise, Lab, Project selected; Course, Exam, Other unselected
    composeTestRule.assertSelected(Tags.TRACKED_EVENT_TYPE_STUDY)
    assertNotSelected(Tags.TRACKED_EVENT_TYPE_COURSE)
    composeTestRule.assertSelected(Tags.TRACKED_EVENT_TYPE_EXERCISE)
    composeTestRule.assertSelected(Tags.TRACKED_EVENT_TYPE_LAB)
    composeTestRule.assertSelected(Tags.TRACKED_EVENT_TYPE_PROJECT)
    assertNotSelected(Tags.TRACKED_EVENT_TYPE_EXAM)
    assertNotSelected(Tags.TRACKED_EVENT_TYPE_OTHER)
  }

  @Test
  fun importButtonTriggersCallback() {
    composeTestRule.click(Tags.IMPORT_SCHEDULE_BUTTON)
    assert(importClicks == 1)
    assert(addLocationClicks == 0 && saveClicks == 0)
  }

  @Test
  fun addLocationButtonTriggersCallback() {
    composeTestRule.click(Tags.ADD_STUDY_LOCATION_BUTTON)
    assert(addLocationClicks == 1)
    assert(importClicks == 0 && saveClicks == 0)
  }

  @Test
  fun saveButtonTriggersCallback() {
    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).performClick()
    assert(saveClicks == 1)
    assert(importClicks == 0 && addLocationClicks == 0)
  }

  @Test
  fun clickingUnselectedStudyTimeSelectsIt() {
    composeTestRule.click(Tags.STUDY_TIME_EVENING)
    composeTestRule.assertSelected(Tags.STUDY_TIME_EVENING)
    // existing selections are untouched (multiple choice)
    composeTestRule.assertSelected(Tags.STUDY_TIME_MORNING)
    composeTestRule.assertSelected(Tags.STUDY_TIME_AFTERNOON)
    assertNotSelected(Tags.STUDY_TIME_NIGHT)
  }

  @Test
  fun clickingSelectedStudyTimeDeselectsIt() {
    composeTestRule.click(Tags.STUDY_TIME_MORNING)
    assertNotSelected(Tags.STUDY_TIME_MORNING)
    composeTestRule.assertSelected(Tags.STUDY_TIME_AFTERNOON)
  }

  @Test
  fun studyTimeCanBeToggledOnAndOffAgain() {
    composeTestRule.click(Tags.STUDY_TIME_NIGHT)
    composeTestRule.assertSelected(Tags.STUDY_TIME_NIGHT)
    composeTestRule.click(Tags.STUDY_TIME_NIGHT)
    assertNotSelected(Tags.STUDY_TIME_NIGHT)
  }

  @Test
  fun allStudyTimesCanBeSelectedAndDeselected() {
    val selectedByDefault = setOf(Tags.STUDY_TIME_MORNING, Tags.STUDY_TIME_AFTERNOON)

    StudyTime.entries.forEach {
      if (it.testTag !in selectedByDefault) composeTestRule.click(it.testTag)
    }
    StudyTime.entries.forEach { composeTestRule.assertSelected(it.testTag) }
    StudyTime.entries.forEach { composeTestRule.click(it.testTag) }
    StudyTime.entries.forEach { assertNotSelected(it.testTag) }
  }

  @Test
  fun selectingSessionLengthReplacesPreviousSelection() {
    SessionLength.entries.forEach { selected ->
      composeTestRule.click(selected.testTag)
      SessionLength.entries.forEach { other ->
        if (other == selected) composeTestRule.assertSelected(other.testTag)
        else assertNotSelected(other.testTag)
      }
    }
  }

  @Test
  fun selectingBreakDurationReplacesPreviousSelection() {
    BreakDuration.entries.forEach { selected ->
      composeTestRule.click(selected.testTag)
      BreakDuration.entries.forEach { other ->
        if (other == selected) composeTestRule.assertSelected(other.testTag)
        else assertNotSelected(other.testTag)
      }
    }
  }

  @Test
  fun selectingBreakFrequencyReplacesPreviousSelection() {
    BreakFrequency.entries.forEach { selected ->
      composeTestRule.click(selected.testTag)
      BreakFrequency.entries.forEach { other ->
        if (other == selected) composeTestRule.assertSelected(other.testTag)
        else assertNotSelected(other.testTag)
      }
    }
  }

  @Test
  fun clickingAlreadySelectedSingleChoiceKeepsItSelected() {
    composeTestRule.click(Tags.SESSION_LENGTH_1_HOUR)
    composeTestRule.assertSelected(Tags.SESSION_LENGTH_1_HOUR)
  }

  @Test
  fun sectionsAreIndependentOfEachOther() {
    composeTestRule.click(Tags.SESSION_LENGTH_3_HOURS)
    composeTestRule.assertSelected(Tags.SESSION_LENGTH_3_HOURS)
    composeTestRule.assertSelected(Tags.BREAK_DURATION_10_MIN)
    composeTestRule.assertSelected(Tags.BREAK_FREQUENCY_45_MIN)
    composeTestRule.assertSelected(Tags.STUDY_TIME_MORNING)
  }
}
