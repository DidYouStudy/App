// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers on this device whether the app has already shown the system's notification permission
 * dialog.
 *
 * Android does not say whether the dialog was never shown or was refused for good, and in both
 * cases the permission is simply not granted. This flag tells the two apart.
 *
 * @param context Context used to open the preferences file.
 */
class NotificationPermissionStore(context: Context) {
  private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  /** Returns whether the system dialog has been shown before. */
  fun hasAsked(): Boolean = preferences.getBoolean(KEY_ASKED, false)

  /** Records that the system dialog is being shown. */
  fun markAsked() {
    preferences.edit { putBoolean(KEY_ASKED, true) }
  }

  /** Returns whether the app has already offered to turn the reminders on after a save. */
  fun hasOffered(): Boolean = preferences.getBoolean(KEY_OFFERED, false)

  /** Records that the app offered to turn the reminders on, whatever the user answered. */
  fun markOffered() {
    preferences.edit { putBoolean(KEY_OFFERED, true) }
  }

  private companion object {
    const val PREFS_NAME = "notification_permission"
    const val KEY_ASKED = "asked"
    const val KEY_OFFERED = "offered"
  }
}
