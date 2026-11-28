// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import java.time.ZoneId

/** Test tags for the Session comment screen. */
object SessionCommentScreenTestTags {
  const val SCREEN = "sessionCommentScreen"
  const val TITLE = "sessionCommentTitle"
  const val BACK_BUTTON = "sessionCommentBackButton"
  const val LOADING = "sessionCommentLoading"
  const val CONTEXT_LINE = "sessionCommentContextLine"
  const val FOCUS_CARD = "sessionCommentFocusCard"
  const val FOCUS_TIME = "sessionCommentFocusTime"
  const val PLANNED_TIME = "sessionCommentPlannedTime"
  const val NO_FOCUS_TIME = "sessionCommentNoFocusTime"
  const val FIELD = "sessionCommentField"
  const val COUNTER = "sessionCommentCounter"
  const val DICTATE_BUTTON = "sessionCommentDictateButton"
  const val SAVE_BUTTON = "sessionCommentSaveButton"
  const val CANCEL_BUTTON = "sessionCommentCancelButton"
  const val SAVE_ERROR = "sessionCommentSaveError"
  const val LOAD_ERROR = "sessionCommentLoadError"
  const val DISCARD_DIALOG = "sessionCommentDiscardDialog"
  const val DISCARD_CONFIRM = "sessionCommentDiscardConfirm"
  const val DISCARD_KEEP_EDITING = "sessionCommentDiscardKeepEditing"
  const val SNACKBAR = "sessionCommentSnackbar"
}

/**
 * Session comment screen: loads [eventId], shows its focus time, and lets the user write or dictate
 * a comment. Leaving with unsaved changes asks for confirmation first.
 *
 * @param eventId ID of the personal event to comment on.
 * @param onNavigateBack invoked when the user leaves without saving.
 * @param onSaved invoked once after a successful save.
 * @param viewModel loads the event and saves the comment.
 * @param zone time zone used to format the event's date and times.
 */
@Composable
fun SessionCommentScreen(
    eventId: String,
    onNavigateBack: () -> Unit = {},
    onSaved: () -> Unit = {},
    viewModel: SessionCommentViewModel = sessionCommentViewModel(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
  TODO("Slice A-S1")
}

/**
 * Stateless Session comment layout, driven entirely by its parameters.
 *
 * @param state what to display.
 * @param zone time zone used to format the event's date and times.
 * @param showDiscardDialog whether the "Discard changes?" dialog is shown.
 * @param snackbarHostState host for transient messages (voice input unavailable).
 * @param onDraftChange called with the new field text.
 * @param onDictate called when the Dictate button is tapped.
 * @param onSave called when Save is tapped.
 * @param onBack called by the back arrow and Cancel.
 * @param onDiscardConfirm called when the user confirms discarding the draft.
 * @param onDiscardDismiss called when the user keeps editing.
 */
@Composable
internal fun SessionCommentStateless(
    state: SessionCommentUiState,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
    showDiscardDialog: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onDraftChange: (String) -> Unit = {},
    onDictate: () -> Unit = {},
    onSave: () -> Unit = {},
    onBack: () -> Unit = {},
    onDiscardConfirm: () -> Unit = {},
    onDiscardDismiss: () -> Unit = {},
) {
  TODO("Slice A-S1")
}
