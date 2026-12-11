// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.android.sample.model.notification.SessionNotificationChannel

/** Intents that open Android's own notification settings for this app. */
object NotificationSettingsIntents {
  /** Returns the intent for the page of this app's notifications, where they can be turned on. */
  fun appNotificationSettings(context: Context): Intent =
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
          .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

  /**
   * Returns the intent for the page of the session reminders channel, where the user chooses its
   * sound and vibration.
   */
  fun channelSettings(context: Context): Intent =
      Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
          .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          .putExtra(Settings.EXTRA_CHANNEL_ID, SessionNotificationChannel.ID)
}
