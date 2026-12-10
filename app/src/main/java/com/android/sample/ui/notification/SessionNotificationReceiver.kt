// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.android.sample.model.notification.SessionNotificationAlarms
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationPayload
import com.android.sample.model.settings.AppSettingsRepositoryProvider

/**
 * Receives an alarm of an event and shows the reminder it carries.
 *
 * The system starts the app's process for it if needed, so it reads everything from the intent and
 * from the settings, never from memory.
 */
class SessionNotificationReceiver : BroadcastReceiver() {
  /**
   * Shows the reminder of the payload carried by [intent]; an intent without one is ignored.
   *
   * It is not shown when reminders are switched off in the app, or when the device does not allow
   * this app's notifications. The later reminders have their own alarms, so they still show if the
   * user turns them back on in the meantime.
   */
  override fun onReceive(context: Context, intent: Intent) {
    val payload = SessionNotificationPayload.fromIntent(intent) ?: return

    // Reminders switched off in the app: do not show this one.
    val settings = AppSettingsRepositoryProvider.getRepository(context).settings.value
    if (!settings.notificationsEnabled) return
    // Notifications blocked for the app in the device's settings: it cannot be shown.
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
    // Nor without the notification permission. Lint requires this check before notify().
    if (
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    // Created before every post, as the receiver can run before the app has ever been opened.
    SessionNotificationChannel.createAll(context)
    val channel =
        SessionNotificationChannel.forFeedback(
            settings.timerSoundEnabled,
            settings.timerVibrationEnabled,
        )
    // One slot per event: the event ID as tag replaces the notification the event already shows.
    NotificationManagerCompat.from(context)
        .notify(
            payload.eventId,
            SessionNotificationAlarms.NOTIFICATION_ID,
            SessionNotificationContent.build(context, payload, channel),
        )
  }
}
