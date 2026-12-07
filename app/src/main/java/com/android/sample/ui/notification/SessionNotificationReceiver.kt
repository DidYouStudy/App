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
 * Receives the alarm of an event: sets the alarm again for the reminder after the one that is due,
 * and shows the one that is due, until the last has been reached.
 *
 * The system starts the app's process for it if needed, so it reads everything from the intent and
 * from the settings, never from memory.
 */
class SessionNotificationReceiver : BroadcastReceiver() {
  /**
   * Handles the next reminder of the payload carried by [intent]; an intent without one is ignored.
   *
   * An event has a single alarm, which is used up when it goes off, so the next alarm is set before
   * anything is checked. The checks only decide whether the current reminder is shown: it is not
   * when reminders are switched off in the app, or when the device does not allow this app's
   * notifications. The later reminders still show if the user turns them back on in the meantime.
   */
  override fun onReceive(context: Context, intent: Intent) {
    val payload = SessionNotificationPayload.fromIntent(intent) ?: return

    // Set the next alarm first, so that it exists even if this reminder is not shown.
    payload.afterNext()?.let {
      SessionNotificationAlarms(context, SessionNotificationReceiver::class.java).set(it)
    }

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
