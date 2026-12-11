// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.eventplanning

import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.ui.sharedComponents.ConfirmDeleteEventDialog
import java.time.LocalDate
import java.time.LocalTime

/**
 * Loads an existing event into the shared event form and persists edits only when Save is pressed.
 *
 * The ViewModel owns form validation and persistence. This screen coordinates loading, successful
 * save/delete acknowledgements and navigation; [EventPlanningScreen] renders the shared form and
 * built-in pickers. Leaving the screen discards the current form state.
 *
 * Tapping Delete does not delete the event right away: it opens a [ConfirmDeleteEventDialog] (for
 * personal events and group sessions alike), and [EventPlanningViewModel.deleteEvent] runs only
 * once the user confirms. Dismissing the dialog leaves the event and any unsaved form edits
 * untouched. Whether the dialog is open is kept across configuration changes.
 *
 * @param eventId ID of the event to load for editing.
 * @param modifier Modifier applied to the screen.
 * @param eventKind Category of event to edit (defaults to [EventKind.PERSONAL]).
 * @param viewModel ViewModel backing the event editing workflow; defaults to the screen's
 *   repository-backed ViewModel.
 * @param onBackClick Invoked by the top-bar back button or system back action; unsaved edits are
 *   discarded.
 * @param onEventSaved Invoked after edited event persistence succeeds and the ViewModel result is
 *   acknowledged.
 * @param onEventDelete Invoked after deletion succeeds and the ViewModel result is acknowledged.
 * @param onPickTypeClick Optional external event-type picker action; when null, the screen uses its
 *   built-in type selector.
 * @param onPickDateClick Optional external date picker action; when null, the screen uses its
 *   built-in date picker.
 * @param onPickStartTimeClick Optional external start-time picker action; when null, the screen
 *   uses its built-in time picker.
 * @param onPickEndTimeClick Optional external end-time picker action; when null, the screen uses
 *   its built-in time picker.
 * @param onPickSubjectClick Optional external subject picker action; when null, the screen uses its
 *   built-in subject picker.
 */
@Composable
fun EditEventScreen(
    eventId: String,
    modifier: Modifier = Modifier,
    eventKind: EventKind = EventKind.PERSONAL,
    viewModel: EventPlanningViewModel = eventsPlanningViewModel(),
    onBackClick: () -> Unit,
    onEventSaved: () -> Unit,
    onEventDelete: () -> Unit,
    onPickTypeClick: (() -> Unit)? = null,
    onPickDateClick: (() -> Unit)? = null,
    onPickStartTimeClick: (() -> Unit)? = null,
    onPickEndTimeClick: (() -> Unit)? = null,
    onPickSubjectClick: (() -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val focusManager = LocalFocusManager.current
  // Keyed on the event so that an open confirmation cannot carry over to a different event.
  var showDeleteConfirmation by rememberSaveable(eventId) { mutableStateOf(false) }

  LaunchedEffect(viewModel, eventId, eventKind) { viewModel.loadEvent(eventId, eventKind) }

  LaunchedEffect(uiState.isEventEdited) {
    if (uiState.isEventEdited) {
      viewModel.onEventEditedHandled()
      onEventSaved()
    }
  }

  LaunchedEffect(uiState.isEventDeleted) {
    if (uiState.isEventDeleted) {
      viewModel.onEventDeletedHandled()
      onEventDelete()
    }
  }

  // clears the form when exiting
  val handleBack: () -> Unit = {
    if (viewModel.uiState.value.canLeaveEdit) {
      focusManager.clearFocus()
      viewModel.resetForm()
      onBackClick()
    }
  }

  BackHandler(onBack = handleBack)

  val titleRes =
      if (eventKind == EventKind.GROUP_SESSION) {
        R.string.group_session_edit_title
      } else {
        R.string.event_planning_edit_title
      }

  EventPlanningScreen(
      // Ensure the form uses eventKind immediately while the ViewModel loads the event details
      uiState =
          if (uiState.eventKind != eventKind) uiState.copy(eventKind = eventKind) else uiState,
      titleRes = titleRes,
      onBackClick = handleBack,
      onTypeChange = viewModel::setType,
      onDateSelected = viewModel::setDate,
      onStartTimeSelected = viewModel::setStartTime,
      onEndTimeSelected = viewModel::setEndTime,
      onSubjectSelected = viewModel::setSubject,
      onLocationChange = viewModel::setLocation,
      onLocationSearchQueryChange = viewModel::searchLocations,
      onDescriptionChange = viewModel::setDescription,
      onAddTask = viewModel::addTask,
      onToggleTask = viewModel::toggleTask,
      onDeleteTask = viewModel::removeTask,
      onSaveClick = viewModel::editEvent,
      onErrorDismiss = viewModel::clearError,
      onDeleteClick = { showDeleteConfirmation = true },
      isEditing = true,
      isLoading = uiState.isLoading,
      modifier = modifier,
      onTypeClick = onPickTypeClick,
      onPickDateClick = onPickDateClick,
      onPickStartTimeClick = onPickStartTimeClick,
      onPickEndTimeClick = onPickEndTimeClick,
      onPickSubjectClick = onPickSubjectClick,
  )

  SubjectTrackingPromptHost(uiState = uiState, viewModel = viewModel)

  if (showDeleteConfirmation) {
    ConfirmDeleteEventDialog(
        onConfirm = {
          showDeleteConfirmation = false
          viewModel.deleteEvent(eventId)
        },
        onDismiss = { showDeleteConfirmation = false },
    )
  }
}

@Preview
@Composable
internal fun EditEventScreenPreview() {
  MaterialTheme {
    EventPlanningScreenStateless(
        uiState =
            EventPlanningUiState(
                type = EventType.STUDY_SESSION,
                subject = "ModStoch",
                date = LocalDate.of(2026, 10, 24),
                startTime = LocalTime.of(14, 0),
                endTime = LocalTime.of(17, 0),
                location = "1018, Lausanne",
                description = "REVISE FOR MIDTERM!!!",
                tasks = listOf(EventTask("Read Chapter 4"), EventTask("Do homework 2")),
                isEditing = true,
            ),
        onBackClick = {},
        onTypeChange = {},
        onDateClick = {},
        onStartTimeClick = {},
        onEndTimeClick = {},
        onSubjectClick = {},
        onLocationClick = {},
        onDescriptionChange = {},
        onAddTask = {},
        onToggleTask = {},
        onDeleteTask = {},
        onSaveClick = {},
        onDeleteClick = {},
        isEditing = true,
    )
  }
}
