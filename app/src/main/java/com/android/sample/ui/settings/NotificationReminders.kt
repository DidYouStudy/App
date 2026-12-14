// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.android.sample.ui.notification.NotificationPermission

/** The dialogs the "Session reminders" switch can open instead of changing by itself. */
enum class ReminderDialog {
  /** Notifications are off and the system cannot ask again: send the user to Android's settings. */
  OPEN_SETTINGS,
  /** Only Android's settings can turn the notifications off. */
  TURN_OFF,
  /**
   * Notifications are allowed for the app, but the user switched off the "Session reminders"
   * category in Android's settings: send the user to the page of that category.
   */
  CHANNEL_OFF,
}

/**
 * The state of the "Session reminders" switch, which has no value of its own: it shows whether the
 * device allows this app's notifications.
 *
 * It is not in [SettingsViewModel] on purpose, and this respects MVVM: the value is read from the
 * device, not from the app's data, and the system dialog needs a Context and an activity launcher,
 * which a ViewModel must not hold.
 *
 * @param permission Tells what the device allows and whether the system can still ask.
 * @param allowedState Holds [allowed]; also updated when the system dialog is answered.
 * @param appAllowedState Holds [appAllowed]; updated together with [allowedState].
 * @param dialogState Holds [dialog].
 * @param requestPermission Shows the system's permission dialog.
 * @param openNotificationSettings Opens the notification page of this app in Android's settings.
 * @param openChannelSettings Opens the page of the "Session reminders" category in Android's
 *   settings.
 */
class NotificationReminders(
    private val permission: NotificationPermission,
    private val allowedState: MutableState<Boolean>,
    private val appAllowedState: MutableState<Boolean>,
    private val dialogState: MutableState<ReminderDialog?>,
    private val requestPermission: () -> Unit,
    private val openNotificationSettings: () -> Unit,
    private val openChannelSettings: () -> Unit,
) {
  /** Whether the device allows this app's notifications, as of the last [refresh]. */
  val allowed: Boolean by allowedState

  /**
   * Whether the device allows this app's notifications at all, even with the "Session reminders"
   * category switched off, as of the last [refresh]. The page of the category, where it is switched
   * back on, is only useful then.
   */
  val appAllowed: Boolean by appAllowedState

  /** The dialog being shown, or null when there is none. */
  var dialog: ReminderDialog? by dialogState
    private set

  /** Reads the device's setting again; called when the user comes back to the screen. */
  fun refresh() {
    permission.readInto(allowedState, appAllowedState)
  }

  /**
   * Handles a tap on the switch. Turning it on shows the system dialog while the system can still
   * ask, else the dialog that leads to Android's settings: the page of the "Session reminders"
   * category when only that category is off, the page of the app otherwise. Turning it off always
   * leads to the app's page, as the app cannot revoke the permission itself.
   *
   * @param turnOn Whether the user wants the reminders on.
   */
  fun onSwitchChange(turnOn: Boolean) {
    when {
      !turnOn -> dialog = ReminderDialog.TURN_OFF
      permission.canAskSystem() -> {
        permission.markAsked()
        requestPermission()
      }
      permission.isAppAllowed() -> dialog = ReminderDialog.CHANNEL_OFF
      else -> dialog = ReminderDialog.OPEN_SETTINGS
    }
  }

  /**
   * Closes the dialog and opens the matching page in Android's settings: the "Session reminders"
   * category for [ReminderDialog.CHANNEL_OFF], the app's notifications otherwise.
   */
  fun confirmDialog() {
    val closed = dialog
    dialog = null
    if (closed == ReminderDialog.CHANNEL_OFF) openChannelSettings() else openNotificationSettings()
  }

  /** Closes the dialog without doing anything. */
  fun dismissDialog() {
    dialog = null
  }
}

/**
 * Creates the [NotificationReminders] of the screen. It reads the device's setting again whenever
 * the screen resumes, and after the system dialog is answered. An open dialog survives rotation.
 */
@Composable
fun rememberNotificationReminders(): NotificationReminders {
  val context = LocalContext.current
  val permission = remember(context) { NotificationPermission(context) }
  val allowedState = remember(permission) { mutableStateOf(permission.isAllowed()) }
  val appAllowedState = remember(permission) { mutableStateOf(permission.isAppAllowed()) }
  val dialogState = rememberSaveable { mutableStateOf<ReminderDialog?>(null) }

  val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission.readInto(allowedState, appAllowedState)
      }

  val reminders =
      remember(permission, launcher, context) {
        NotificationReminders(
            permission = permission,
            allowedState = allowedState,
            appAllowedState = appAllowedState,
            dialogState = dialogState,
            requestPermission = {
              // The permission only exists from Android 13; before, there is nothing to ask.
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            },
            openNotificationSettings = { openAppNotificationSettings(context) },
            openChannelSettings = { openChannelNotificationSettings(context) },
        )
      }

  // The user may have changed the setting in Android's settings while the app was in the
  // background.
  LifecycleResumeEffect(reminders) {
    reminders.refresh()
    onPauseOrDispose {}
  }
  return reminders
}

/** Reads what the device allows into the states the screen shows: [allowed] and [appAllowed]. */
private fun NotificationPermission.readInto(
    allowed: MutableState<Boolean>,
    appAllowed: MutableState<Boolean>,
) {
  allowed.value = isAllowed()
  appAllowed.value = isAppAllowed()
}
