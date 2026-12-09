// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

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
   * Returns whether the device currently allows this app's notifications: the permission is granted
   * (from Android 13) and the notifications are not blocked in the device's settings.
   */
  fun isAllowed(): Boolean =
      (!needsPermission() || isPermissionGranted()) &&
          NotificationManagerCompat.from(context).areNotificationsEnabled()

  /**
   * Returns whether the system's permission dialog can still be shown: Android 13 or later, the
   * permission is not granted and the dialog has not been shown before.
   */
  fun canAskSystem(): Boolean = needsPermission() && !isPermissionGranted() && !store.hasAsked()

  /** Records that the system dialog is being shown, so [canAskSystem] is false from now on. */
  fun markAsked() = store.markAsked()

  /** Returns whether this Android version has a notification permission to grant. */
  private fun needsPermission(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

  /** Returns whether the user granted the notification permission. */
  private fun isPermissionGranted(): Boolean =
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
}
