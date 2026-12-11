// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.android.sample.model.notification.NotificationPermissionStore
import com.android.sample.model.notification.SessionNotificationChannel

/**
 * Tells whether the device lets this app show notifications, and whether the system's permission
 * dialog can still be shown.
 *
 * Before Android 13 there is no permission to ask for: notifications are allowed unless the user
 * blocked them for the app in the device's settings.
 *
 * @param context Context used to query the system.
 */
class NotificationPermission(context: Context) {
  private val context: Context = context.applicationContext
  /** Remembers whether the system dialog has been shown. */
  private val store = NotificationPermissionStore(this.context)

  /**
   * Returns whether the device currently shows the session reminders: the app's notifications are
   * allowed (see [isAppAllowed]) and the reminders channel is not switched off (see
   * [isChannelBlocked]). A channel set to silent still shows them.
   */
  fun isAllowed(): Boolean = isAppAllowed() && !isChannelBlocked()

  /**
   * Returns whether the device allows the notifications of this app as a whole: the permission is
   * granted (from Android 13) and the notifications are not blocked in the device's settings. A
   * single channel can still be turned off, see [isChannelBlocked].
   */
  fun isAppAllowed(): Boolean =
      (!needsPermission() || isPermissionGranted()) &&
          NotificationManagerCompat.from(context).areNotificationsEnabled()

  /**
   * Returns whether the user switched the session reminders channel off entirely in the device's
   * settings (its notification page, reached from the app's "Notification sound & vibration" row).
   * Android then drops every reminder. A channel set to silent still shows its notifications, so it
   * is not blocked. Neither is a channel that does not exist yet, or a device before Android 8,
   * which has no channels.
   */
  fun isChannelBlocked(): Boolean =
      NotificationManagerCompat.from(context)
          .getNotificationChannelCompat(SessionNotificationChannel.ID)
          ?.importance == NotificationManagerCompat.IMPORTANCE_NONE

  /**
   * Returns whether the system's permission dialog can still be shown: Android 13 or later, the
   * permission is not granted and the dialog has not been shown before.
   */
  fun canAskSystem(): Boolean = needsPermission() && !isPermissionGranted() && !store.hasAsked()

  /** Records that the system dialog is being shown, so [canAskSystem] is false from now on. */
  fun markAsked() = store.markAsked()

  /**
   * Returns whether the app should offer to turn the reminders on after a save: the system dialog
   * can still be shown ([canAskSystem]) and the offer has not been made before.
   */
  fun shouldOffer(): Boolean = canAskSystem() && !store.hasOffered()

  /** Records that the offer was made, so [shouldOffer] is false from now on. */
  fun markOffered() = store.markOffered()

  /** Returns whether this Android version has a notification permission to grant. */
  private fun needsPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

  /**
   * Returns whether the user granted the notification permission. Before Android 13 the permission
   * does not exist, so there is nothing to grant and this is true. The SDK check is written inline
   * (not through [needsPermission]) because lint only recognizes a direct `SDK_INT` guard.
   */
  private fun isPermissionGranted(): Boolean =
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
              PackageManager.PERMISSION_GRANTED
}
