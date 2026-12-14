// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.sharedComponents

import android.content.res.Configuration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.theme.DidYouStudyTheme

/** Test tags for [ConfirmDeleteEventDialog]. */
object ConfirmDeleteEventDialogTestTags {
  const val DIALOG = "confirmDeleteEventDialog"
  const val TITLE = "confirmDeleteEventDialogTitle"
  const val CANCEL_BUTTON = "confirmDeleteEventDialogCancelButton"
  const val CONFIRM_BUTTON = "confirmDeleteEventDialogConfirmButton"
}

/**
 * Asks the user to confirm that an event should be deleted, so that an accidental tap on a "Delete
 * event" button cannot remove it permanently.
 *
 * Shared by the Event details and Edit event screens, for personal events and group sessions alike.
 * It is a standard Material 3 [AlertDialog] with a title and two actions: a "Cancel" button and a
 * "Delete" button in the error color, as the deletion cannot be undone.
 *
 * The dialog only reports the answer; showing and hiding it, and running the deletion itself, are
 * up to the caller.
 *
 * @param onConfirm Called when the user taps "Delete". The caller is expected to hide the dialog
 *   and delete the event.
 * @param onDismiss Called when the user taps "Cancel", taps outside the dialog, or goes back. The
 *   caller is expected to hide the dialog without deleting anything.
 */
@Composable
fun ConfirmDeleteEventDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
      modifier = Modifier.testTag(ConfirmDeleteEventDialogTestTags.DIALOG),
      onDismissRequest = onDismiss,
      title = {
        Text(
            text = stringResource(R.string.confirm_delete_event_dialog_title),
            modifier = Modifier.testTag(ConfirmDeleteEventDialogTestTags.TITLE),
        )
      },
      confirmButton = {
        // In the error color, as a deleted event cannot be brought back.
        TextButton(
            onClick = onConfirm,
            colors =
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag(ConfirmDeleteEventDialogTestTags.CONFIRM_BUTTON),
        ) {
          Text(text = stringResource(R.string.confirm_delete_event_dialog_confirm))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(ConfirmDeleteEventDialogTestTags.CANCEL_BUTTON),
        ) {
          Text(text = stringResource(R.string.confirm_delete_event_dialog_cancel))
        }
      },
  )
}

/** Light-mode preview of [ConfirmDeleteEventDialog]. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
internal fun ConfirmDeleteEventDialogLightPreview() {
  DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
    ConfirmDeleteEventDialog(onConfirm = {}, onDismiss = {})
  }
}

/** Dark-mode preview of [ConfirmDeleteEventDialog]. */
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun ConfirmDeleteEventDialogDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
    ConfirmDeleteEventDialog(onConfirm = {}, onDismiss = {})
  }
}
