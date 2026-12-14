// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.android.sample.R
import com.android.sample.ui.theme.Dimens

/** Test tags of the dialogs of the prompt that offers the session reminders. */
object NotificationFirstSavePromptTestTags {
  const val DIALOG = "first_save_prompt_dialog"
  const val CONFIRM_BUTTON = "first_save_prompt_confirm_button"
  const val DISMISS_BUTTON = "first_save_prompt_dismiss_button"
}

/**
 * Shows the dialog of [state], if any: the offer ("Continue" / "Not now") or, once the user allowed
 * notifications, the "configure" dialog ("Configure" / "Close"). It draws over whichever screen is
 * showing, so place it once, above the navigation graph.
 *
 * @param state The state of the prompt; the dialogs only report taps to it.
 */
@Composable
fun NotificationFirstSavePromptHost(state: NotificationFirstSavePromptState) {
  when (state.dialog) {
    FirstSavePromptDialog.ASK ->
        FirstSavePromptAlert(
            titleRes = R.string.notification_prompt_offer_title,
            messageRes = R.string.notification_prompt_offer_message,
            confirmRes = R.string.notification_prompt_offer_confirm,
            dismissRes = R.string.notification_prompt_offer_dismiss,
            onConfirm = state::onContinue,
            onDismiss = state::onNotNow,
        )
    FirstSavePromptDialog.CONFIGURE ->
        FirstSavePromptAlert(
            titleRes = R.string.notification_prompt_configure_title,
            messageRes = R.string.notification_prompt_configure_message,
            confirmRes = R.string.notification_prompt_configure_confirm,
            dismissRes = R.string.notification_prompt_configure_dismiss,
            onConfirm = state::onConfigure,
            onDismiss = state::onClose,
        )
    null -> Unit
  }
}

/**
 * A two-button dialog of the prompt. It only reports the answer; showing and hiding it is up to the
 * caller.
 *
 * @param onConfirm Called when the user taps the confirm button.
 * @param onDismiss Called when the user taps the dismiss button, outside the dialog, or goes back.
 */
@Composable
private fun FirstSavePromptAlert(
    titleRes: Int,
    messageRes: Int,
    confirmRes: Int,
    dismissRes: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(NotificationFirstSavePromptTestTags.DIALOG),
      shape = RoundedCornerShape(Dimens.cornerMedium),
      title = { Text(stringResource(titleRes)) },
      text = { Text(stringResource(messageRes)) },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.testTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON),
        ) {
          Text(stringResource(confirmRes))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(NotificationFirstSavePromptTestTags.DISMISS_BUTTON),
        ) {
          Text(stringResource(dismissRes))
        }
      },
  )
}
