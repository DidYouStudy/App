// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.ui.settings.openChannelNotificationSettings

/** The dialogs of the prompt that offers the session reminders, made after the first save. */
enum class FirstSavePromptDialog {
  /** Asks whether to turn the reminders on; "Continue" leads to the system's dialog. */
  ASK,
  /** Shown once the user allowed notifications; leads to the page of the reminders channel. */
  CONFIGURE,
}

/**
 * Returns the dialog that follows the answer to the system's permission dialog: the "configure"
 * dialog when the user allowed notifications, none when they refused.
 */
internal fun dialogAfterAnswer(granted: Boolean): FirstSavePromptDialog? =
    if (granted) FirstSavePromptDialog.CONFIGURE else null

/**
 * The state of the prompt that offers the session reminders after the first save: the dialog being
 * shown and what each button does.
 *
 * It is not in a ViewModel, like the "Session reminders" switch (see
 * [com.android.sample.ui.settings.NotificationReminders]): the system's permission dialog and
 * Android's settings page need the UI layer, and the project keeps Android notification classes out
 * of ViewModels.
 *
 * @param permission Tells whether the prompt should be shown and remembers that it was.
 * @param signal The signal the ViewModels create after a save; cleared here once handled.
 * @param dialogState Holds [dialog].
 * @param requestPermission Shows the system's permission dialog.
 * @param openChannelSettings Opens the page of the "Session reminders" category in Android's
 *   settings.
 */
class NotificationFirstSavePromptState(
    private val permission: NotificationPermission,
    private val signal: EventSavedSignal,
    private val dialogState: MutableState<FirstSavePromptDialog?>,
    private val requestPermission: () -> Unit,
    private val openChannelSettings: () -> Unit,
) {
  /** The dialog being shown, or null when there is none. */
  var dialog: FirstSavePromptDialog? by dialogState
    private set

  /**
   * Handles a save: the signal is cleared, and the prompt is shown only if [permission] says it
   * should be and the screen is not [suppressed]. A suppressed save does not count as the offer, so
   * the next save can still make it.
   *
   * @param suppressed Whether no dialog may be shown now, as during onboarding.
   */
  fun onSaved(suppressed: Boolean) {
    signal.clear()
    if (suppressed || !permission.shouldOffer()) return
    permission.markOffered()
    dialog = FirstSavePromptDialog.ASK
  }

  /** "Continue": closes the prompt and shows the system's permission dialog. */
  fun onContinue() {
    dialog = null
    permission.markAsked()
    requestPermission()
  }

  /** "Not now", or a tap outside the prompt: closes it. It is not shown again. */
  fun onNotNow() {
    dialog = null
  }

  /** Handles the answer to the system's permission dialog (see [dialogAfterAnswer]). */
  fun onPermissionAnswer(granted: Boolean) {
    dialog = dialogAfterAnswer(granted)
  }

  /** "Configure": closes the dialog and opens the reminders' page in Android's settings. */
  fun onConfigure() {
    dialog = null
    openChannelSettings()
  }

  /** "Close" of the "configure" dialog, or a tap outside it: closes it. */
  fun onClose() {
    dialog = null
  }
}

/**
 * Creates the [NotificationFirstSavePromptState] of the app. Whenever the signal is created, it is
 * handled (see [NotificationFirstSavePromptState.onSaved]). An open dialog survives rotation.
 *
 * @param suppressed Whether no dialog may be shown now, as during onboarding.
 * @param signal The signal to watch.
 */
@Composable
fun rememberNotificationFirstSavePrompt(
    suppressed: Boolean,
    signal: EventSavedSignal = EventSavedSignal.shared,
): NotificationFirstSavePromptState {
  val context = LocalContext.current
  val permission = remember(context) { NotificationPermission(context) }
  val dialogState = rememberSaveable { mutableStateOf<FirstSavePromptDialog?>(null) }

  val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        dialogState.value = dialogAfterAnswer(granted)
      }

  val prompt =
      remember(permission, signal, launcher, context) {
        NotificationFirstSavePromptState(
            permission = permission,
            signal = signal,
            dialogState = dialogState,
            requestPermission = {
              // The permission only exists from Android 13; before, there is nothing to ask.
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            },
            openChannelSettings = { openChannelNotificationSettings(context) },
        )
      }

  val pending by signal.pending.collectAsStateWithLifecycle()
  LaunchedEffect(pending, suppressed) { if (pending) prompt.onSaved(suppressed) }
  return prompt
}
