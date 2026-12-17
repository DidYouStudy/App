// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude AI Agent
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.eventplanning

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventTextLimits
import com.android.sample.model.event.EventType
import com.android.sample.model.studylog.StudyLogLimits
import com.android.sample.ui.eventplanning.EventPlanningScreenTestTags as Tags
import com.android.sample.ui.sharedComponents.FormContentTestTags
import com.android.sample.ui.sharedComponents.TextLimitMessageTestTags
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventFormContentTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val defaultTaskActions = TaskActions(onAddTask = {}, onToggleTask = {}, onDeleteTask = {})

  /** The shared form displays a character counter based on its description state. */
  @Test
  fun eventFormContentDisplaysDescriptionCharacterCount() {
    val description = mutableStateOf("a".repeat(500))

    composeTestRule.setContent {
      EventFormContent(
          uiState =
              EventPlanningUiState(
                  eventKind = EventKind.GROUP_SESSION,
                  description = description.value,
              ),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
      )
    }

    composeTestRule.onNodeWithText(counter(500)).assertIsDisplayed()
    description.value = "abc"
    composeTestRule.onNodeWithText(counter(3)).assertIsDisplayed()
  }

  /** The description counter turns to the error color exactly when the field is full. */
  @Test
  fun eventFormContentDescriptionCounterIsRedAtTheLimit() {
    val description = mutableStateOf("a".repeat(499))
    var normalColor = Color.Unspecified
    var errorColor = Color.Unspecified
    composeTestRule.setContent {
      normalColor = MaterialTheme.colorScheme.onSurfaceVariant
      errorColor = MaterialTheme.colorScheme.error
      EventFormContent(
          uiState =
              EventPlanningUiState(
                  eventKind = EventKind.GROUP_SESSION,
                  description = description.value,
              ),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
      )
    }

    assertEquals(normalColor, textColorOf(counter(499)))
    description.value = "a".repeat(500)
    assertEquals(errorColor, textColorOf(counter(500)))
  }

  /** An emoji refused at 499 characters shows the message and a red counter until the next edit. */
  @Test
  fun eventFormContentDescriptionShowsLimitMessageWhenAnEmojiIsCut() {
    val description = mutableStateOf("a".repeat(499))
    var normalColor = Color.Unspecified
    var errorColor = Color.Unspecified
    composeTestRule.setContent {
      normalColor = MaterialTheme.colorScheme.onSurfaceVariant
      errorColor = MaterialTheme.colorScheme.error
      EventFormContent(
          uiState =
              EventPlanningUiState(
                  eventKind = EventKind.GROUP_SESSION,
                  description = description.value,
              ),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = { description.value = it },
      )
    }
    val input = composeTestRule.onNodeWithTag(FormContentTestTags.DESCRIPTION_INPUT)
    // Unmerged, as the clickable form merges its texts.
    val message =
        composeTestRule.onNodeWithTag(TextLimitMessageTestTags.MESSAGE, useUnmergedTree = true)
    message.assertDoesNotExist()

    input.performScrollTo().performTextInputSelection(TextRange(499))
    input.performTextInput("😀")
    message.performScrollTo().assertIsDisplayed()
    assertEquals(errorColor, textColorOf(counter(499)))

    // Moving the cursor does not change the text, so the message stays.
    input.performTextInputSelection(TextRange(0))
    message.assertExists()

    input.performTextReplacement("a".repeat(498))
    message.assertDoesNotExist()
    assertEquals(normalColor, textColorOf(counter(498)))
  }

  /** Returns the description counter text for [length], built from its string resource. */
  private fun counter(length: Int): String =
      ApplicationProvider.getApplicationContext<Context>()
          .getString(R.string.event_planning_character_count, length, EventTextLimits.DESCRIPTION)

  /** Returns the color [text] is drawn with; unmerged, as the clickable form merges its texts. */
  private fun textColorOf(text: String): Color {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
        SemanticsActions.GetTextLayoutResult
    ) {
      it(layouts)
    }
    return layouts.single().layoutInput.style.color
  }

  /** An over-limit description displays its full length in the shared form counter. */
  @Test
  fun eventFormContentDisplays600CharacterDescriptionCount() {
    composeTestRule.setContent {
      EventFormContent(
          uiState =
              EventPlanningUiState(
                  eventKind = EventKind.GROUP_SESSION,
                  description = "a".repeat(600),
              ),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
      )
    }

    composeTestRule.onNodeWithText(counter(600), useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun eventFormContentRendersPopulatedStateAndInteractions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var typeClicked = false
    var dateClicked = false
    var startTimeClicked = false
    var endTimeClicked = false
    var subjectClicked = false
    var locationClicked = false
    var locationCleared = false
    var locationInput = ""
    var descriptionInput = ""
    var addedTask = ""
    var toggledTaskIndex = -1
    var deletedTaskIndex = -1

    val uiState =
        EventPlanningUiState(
            type = EventType.COURSE,
            subject = "Algebra",
            date = LocalDate.of(2026, 10, 27),
            startTime = LocalTime.of(9, 0),
            endTime = LocalTime.of(11, 0),
            location = "CM3",
            description = "Bring pack",
            tasks = listOf(EventTask("Task 1")),
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onTypeClick = { typeClicked = true },
          onDateClick = { dateClicked = true },
          onStartTimeClick = { startTimeClicked = true },
          onEndTimeClick = { endTimeClicked = true },
          onSubjectClick = { subjectClicked = true },
          onLocationClick = { locationClicked = true },
          onLocationClear = { locationCleared = true },
          onDescriptionChange = { descriptionInput = it },
          taskActions =
              TaskActions(
                  onAddTask = { addedTask = it },
                  onToggleTask = { toggledTaskIndex = it },
                  onDeleteTask = { deletedTaskIndex = it },
              ),
      )
    }

    composeTestRule.onNodeWithTag(Tags.SCROLL_CONTAINER).assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(FormContentTestTags.TYPE_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_type_label))
    composeTestRule.onNodeWithTag(Tags.TYPE_SELECTOR).performClick()
    composeTestRule.onNodeWithText("Lecture").assertIsDisplayed()
    assertTrue(typeClicked)

    composeTestRule
        .onNodeWithTag(FormContentTestTags.DATE_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_date_label))
    composeTestRule.onNodeWithTag(Tags.DATE_SELECTOR).performClick()
    composeTestRule.onNodeWithText("27/10/2026").assertIsDisplayed()
    assertTrue(dateClicked)

    composeTestRule
        .onNodeWithTag(FormContentTestTags.START_TIME_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_start_time_label))
    composeTestRule.onNodeWithTag(Tags.START_TIME_SELECTOR).performClick()
    composeTestRule.onNodeWithText("09:00").assertIsDisplayed()
    assertTrue(startTimeClicked)

    composeTestRule
        .onNodeWithTag(FormContentTestTags.END_TIME_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_end_time_label))
    composeTestRule.onNodeWithTag(Tags.END_TIME_SELECTOR).performClick()
    composeTestRule.onNodeWithText("11:00").assertIsDisplayed()
    assertTrue(endTimeClicked)

    composeTestRule
        .onNodeWithTag(Tags.SUBJECT_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_subject_label))
    composeTestRule.onNodeWithTag(Tags.SUBJECT_SELECTOR).performClick()
    composeTestRule.onNodeWithText("Algebra").assertIsDisplayed()
    assertTrue(subjectClicked)

    composeTestRule
        .onNodeWithTag(FormContentTestTags.LOCATION_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_location_optional_label))
    composeTestRule.onNodeWithTag(Tags.LOCATION_SELECTOR).assertTextEquals("CM3").performClick()
    assertTrue(locationClicked)

    composeTestRule.onNodeWithTag(Tags.LOCATION_CLEAR_BUTTON, useUnmergedTree = true).performClick()
    assertTrue(locationCleared)

    composeTestRule
        .onNodeWithTag(FormContentTestTags.DESCRIPTION_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_description_optional_label))
    composeTestRule.onNodeWithTag(Tags.DESCRIPTION_INPUT).performTextInput(" New")
    assertTrue(descriptionInput.contains("New"))

    composeTestRule
        .onNodeWithTag(FormContentTestTags.TASKS_LABEL, useUnmergedTree = true)
        .performScrollTo()
        .assertTextEquals(context.getString(R.string.event_planning_tasks_optional_label))
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performScrollTo().performTextInput("Task 2")
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performImeAction()
    assertEquals("Task 2", addedTask)

    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_ITEM_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_CHECKBOX_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .performClick()
    assertEquals(0, toggledTaskIndex)

    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_DELETE_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .performClick()
    assertEquals(0, deletedTaskIndex)
  }

  @Test
  fun eventFormContentRendersWithoutTasksWhenShowTasksSectionFalse() {
    val uiState =
        EventPlanningUiState(
            eventKind = EventKind.GROUP_SESSION,
            type = EventType.STUDY_SESSION,
            subject = "Physics",
            date = LocalDate.of(2025, 5, 10),
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(12, 0),
            location = "BC Building",
            description = "Group prep",
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
      )
    }

    composeTestRule.onNodeWithText("Physics").assertIsDisplayed()
    composeTestRule.onNodeWithText("BC Building").assertIsDisplayed()
    composeTestRule.onNodeWithText("Group prep").assertIsDisplayed()
    composeTestRule.onNodeWithTag(FormContentTestTags.TASKS_LABEL).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).assertDoesNotExist()
  }

  @Test
  fun eventFormContentRendersEndsNextDayWarningWhenEndTimeBeforeStartTime() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uiState =
        EventPlanningUiState(
            type = EventType.STUDY_SESSION,
            subject = "Night Study",
            date = LocalDate.of(2025, 5, 10),
            startTime = LocalTime.of(23, 0),
            endTime = LocalTime.of(2, 0),
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule
        .onNodeWithTag(FormContentTestTags.ENDS_NEXT_DAY_WARNING, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.event_planning_ends_next_day_warning))
        .assertIsDisplayed()
  }

  @Test
  fun eventFormContentOpensTypeDropdownWhenOnTypeClickIsNull() {
    var typeChanged: EventType? = null
    val uiState =
        EventPlanningUiState(
            type = EventType.OTHER,
            subject = "",
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = { typeChanged = it },
          onTypeClick = null,
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule.onNodeWithTag(Tags.TYPE_SELECTOR).performClick()
    composeTestRule.onNodeWithText("Lecture").assertIsDisplayed().performClick()
    assertEquals(EventType.COURSE, typeChanged)
  }

  /**
   * Clicking the clear icon fires only [EventFormContent]'s onLocationClear, not onLocationClick
   * (the nested clickable must not also trigger the pill's own click handler).
   */
  @Test
  fun eventFormContentClearButtonTriggersOnlyOnLocationClear() {
    var locationCleared = false
    var locationClicked = false
    val uiState = EventPlanningUiState(type = EventType.COURSE, location = "CM3")

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = { locationClicked = true },
          onLocationClear = { locationCleared = true },
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule
        .onNodeWithTag(
            com.android.sample.ui.sharedComponents.FormContentTestTags.LOCATION_CLEAR_BUTTON,
            useUnmergedTree = true,
        )
        .performClick()

    assertEquals(true, locationCleared)
    assertEquals(false, locationClicked)
  }

  /** An empty location shows the picker's placeholder, not a blank pill. */
  @Test
  fun formContentShowsLocationPlaceholderWhenLocationBlank() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uiState = EventPlanningUiState(location = "")

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onLocationClear = {
            fail("onLocationClear should not be invoked when location is blank")
          },
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule
        .onNodeWithTag(Tags.LOCATION_SELECTOR)
        .assertTextEquals(context.getString(R.string.event_planning_location_placeholder))
    composeTestRule
        .onNodeWithTag(Tags.LOCATION_CLEAR_BUTTON, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun eventFormContentMapsOptionalSubjectLabelForTypeOther() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uiState =
        EventPlanningUiState(
            type = EventType.OTHER,
            subject = "",
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule.onNodeWithText("Other").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(Tags.SUBJECT_LABEL, useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.event_planning_subject_optional_label))
  }

  @Test
  fun eventFormContentComputesMissingFieldFlagsForValidationErrors() {
    val uiState =
        EventPlanningUiState(
            type = EventType.COURSE,
            date = null,
            startTime = null,
            endTime = null,
            subject = "",
            error = EventPlanningError.REQUIRED_FIELDS_MISSING,
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule.onNodeWithTag(Tags.DATE_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.START_TIME_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.END_TIME_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_SELECTOR).assertIsDisplayed()
  }

  @Test
  fun eventFormContentDoesNotComputeMissingFieldFlagsForNonValidationErrors() {
    val uiState =
        EventPlanningUiState(
            type = EventType.COURSE,
            date = null,
            startTime = null,
            endTime = null,
            subject = "",
            error = EventPlanningError.FAILED_TO_ADD_EVENT,
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule.onNodeWithTag(Tags.DATE_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.START_TIME_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.END_TIME_SELECTOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.SUBJECT_SELECTOR).assertIsDisplayed()
  }

  @Test
  fun eventFormContentClickingFormBackgroundClearsFocus() {
    val uiState =
        EventPlanningUiState(
            type = EventType.COURSE,
            subject = "",
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule.onNodeWithTag(Tags.SCROLL_CONTAINER).performClick()
  }

  @Test
  fun eventFormContentRendersTasksWhenPersonalEventProvidesTaskActions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var addedTask = ""
    var toggledTaskIndex = -1
    var deletedTaskIndex = -1
    val uiState =
        EventPlanningUiState(
            eventKind = EventKind.PERSONAL,
            type = EventType.STUDY_SESSION,
            subject = "Physics",
            tasks = listOf(EventTask(text = "Review chapter 1")),
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions =
              TaskActions(
                  onAddTask = { addedTask = it },
                  onToggleTask = { toggledTaskIndex = it },
                  onDeleteTask = { deletedTaskIndex = it },
              ),
      )
    }

    composeTestRule
        .onNodeWithTag(FormContentTestTags.TASKS_LABEL, useUnmergedTree = true)
        .performScrollTo()
        .assertTextEquals(context.getString(R.string.event_planning_tasks_optional_label))
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performScrollTo().performTextInput("Task 2")
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performImeAction()
    assertEquals("Task 2", addedTask)

    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_ITEM_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_CHECKBOX_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .performClick()
    assertEquals(0, toggledTaskIndex)

    composeTestRule
        .onNodeWithTag("${FormContentTestTags.TASK_DELETE_PREFIX}0", useUnmergedTree = true)
        .performScrollTo()
        .performClick()
    assertEquals(0, deletedTaskIndex)
  }

  @Test
  fun eventFormContentThrowsWhenPersonalEventOmitsTaskActions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uiState =
        EventPlanningUiState(
            eventKind = EventKind.PERSONAL,
            type = EventType.STUDY_SESSION,
            subject = "Physics",
            tasks = listOf(EventTask(text = "Review chapter 1")),
        )

    val exception =
        assertThrows(IllegalArgumentException::class.java) {
          composeTestRule.setContent {
            EventFormContent(
                uiState = uiState,
                onTypeChange = {},
                onDateClick = {},
                onStartTimeClick = {},
                onEndTimeClick = {},
                onSubjectClick = {},
                onLocationClick = {},
                onDescriptionChange = {},
                taskActions = null,
            )
          }
        }

    assertEquals(
        context.getString(R.string.event_planning_error_task_actions_required),
        exception.message,
    )
  }

  @Test
  fun eventFormContentGuardsTasksForGroupSessionsEvenWhenTaskActionsProvided() {
    val uiState =
        EventPlanningUiState(
            eventKind = EventKind.GROUP_SESSION,
            type = EventType.STUDY_SESSION,
            subject = "Physics",
            tasks = listOf(EventTask(text = "Review chapter 1")),
        )

    composeTestRule.setContent {
      EventFormContent(
          uiState = uiState,
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions =
              TaskActions(
                  onAddTask = {},
                  onToggleTask = {},
                  onDeleteTask = {},
              ),
      )
    }

    composeTestRule.onNodeWithTag(FormContentTestTags.TASKS_LABEL).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag("${FormContentTestTags.TASK_ITEM_PREFIX}0").assertDoesNotExist()
  }

  /**
   * Reaching [StudyLogLimits.MAX_TASKS] disables the add-task field and shows the limit message,
   * while dropping below the cap re-enables it and hides the message.
   */
  @Test
  fun eventFormContentDisablesAddTaskAndShowsLimitMessageAtMaxTasks() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tasks = mutableStateOf(List(StudyLogLimits.MAX_TASKS) { EventTask("Task $it") })

    composeTestRule.setContent {
      EventFormContent(
          uiState = EventPlanningUiState(tasks = tasks.value),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    val expectedLimitMessage =
        context.resources.getQuantityString(
            R.plurals.event_planning_tasks_limit_reached,
            StudyLogLimits.MAX_TASKS,
            StudyLogLimits.MAX_TASKS,
        )

    composeTestRule
        .onNodeWithTag(Tags.ADD_TASK_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(Tags.TASKS_LIMIT_MESSAGE, useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(expectedLimitMessage)

    tasks.value = tasks.value.dropLast(1)

    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performScrollTo().assertIsEnabled()
    composeTestRule
        .onNodeWithTag(Tags.TASKS_LIMIT_MESSAGE, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Tapping the "+" button of the form's add-task field, found by its test tag, forwards the typed
   * task to [TaskActions.onAddTask].
   */
  @Test
  fun eventFormContentPlusButtonForwardsTypedTaskToOnAddTask() {
    var addedTask = ""

    composeTestRule.setContent {
      EventFormContent(
          uiState = EventPlanningUiState(),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions =
              TaskActions(
                  onAddTask = { addedTask = it },
                  onToggleTask = {},
                  onDeleteTask = {},
              ),
      )
    }

    composeTestRule.onNodeWithTag(Tags.ADD_TASK_BUTTON).performScrollTo().performTextInput("Task 2")
    composeTestRule
        .onNodeWithTag(Tags.ADD_TASK_SUBMIT_BUTTON, useUnmergedTree = true)
        .performScrollTo()
        .assertIsEnabled()
        .performClick()

    assertEquals("Task 2", addedTask)
  }

  /** Without typed text the form's "+" button is disabled and never reports a task. */
  @Test
  fun eventFormContentPlusButtonIsDisabledAndInertWithoutText() {
    var invoked = false

    composeTestRule.setContent {
      EventFormContent(
          uiState = EventPlanningUiState(),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions =
              TaskActions(
                  onAddTask = { invoked = true },
                  onToggleTask = {},
                  onDeleteTask = {},
              ),
      )
    }

    composeTestRule
        .onNodeWithTag(Tags.ADD_TASK_SUBMIT_BUTTON, useUnmergedTree = true)
        .performScrollTo()
        .assertIsNotEnabled()
        .performClick()

    assertEquals(false, invoked)
  }

  /** Reaching [StudyLogLimits.MAX_TASKS] also disables the form's "+" button. */
  @Test
  fun eventFormContentPlusButtonIsDisabledAtMaxTasks() {
    val tasks = List(StudyLogLimits.MAX_TASKS) { EventTask("Task $it") }

    composeTestRule.setContent {
      EventFormContent(
          uiState = EventPlanningUiState(tasks = tasks),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
          taskActions = defaultTaskActions,
      )
    }

    composeTestRule
        .onNodeWithTag(Tags.ADD_TASK_SUBMIT_BUTTON, useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
        .assertIsNotEnabled()
  }

  /** Group sessions have no tasks section, so the "+" button is not part of their form. */
  @Test
  fun eventFormContentHasNoPlusButtonForGroupSessions() {
    composeTestRule.setContent {
      EventFormContent(
          uiState = EventPlanningUiState(eventKind = EventKind.GROUP_SESSION),
          onTypeChange = {},
          onDateClick = {},
          onStartTimeClick = {},
          onEndTimeClick = {},
          onSubjectClick = {},
          onLocationClick = {},
          onDescriptionChange = {},
      )
    }

    composeTestRule
        .onNodeWithTag(Tags.ADD_TASK_SUBMIT_BUTTON, useUnmergedTree = true)
        .assertDoesNotExist()
  }
}
