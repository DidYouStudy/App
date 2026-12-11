// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.android.sample.model.notification.SessionNotificationAlarms
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationPayload
import java.time.Clock

/**
 * Receives an alarm of an event and shows the reminder it carries.
 *
 * The system starts the app's process for it if needed, so it reads everything from the intent,
 * never from memory.
 */
class SessionNotificationReceiver : BroadcastReceiver() {
  /**
   * Shows the reminder of the payload carried by [intent]; an intent without one is ignored.
   *
   * It is not shown when it arrives more than [SessionNotificationPayload.LATE_LIMIT] after its due
   * time, or when the device does not allow this app's notifications. The later reminders have
   * their own alarms, so they still show if the user allows them in the meantime.
   */
  override fun onReceive(context: Context, intent: Intent) {
    val payload = SessionNotificationPayload.fromIntent(intent) ?: return

    // A reminder delivered too late, e.g. held back by the system, no longer matches the session.
    if (payload.isTooLateAt(clock.instant())) return

    // Notifications blocked for the app in the device's settings: it cannot be shown.
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
    // Nor without the notification permission, which only exists from Android 13 (before, there is
    // nothing to grant, so the reminder shows). Lint requires this check before notify().
    if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    // Created before every post, as the receiver can run before the app has ever been opened.
    SessionNotificationChannel.create(context)
    // One slot per event: the event ID as tag replaces the notification the event already shows.
    NotificationManagerCompat.from(context)
        .notify(
            payload.eventId,
            SessionNotificationAlarms.NOTIFICATION_ID,
            SessionNotificationContent.build(context, payload),
        )
  }

  companion object {
    /** The clock telling how late a reminder arrives; tests replace it with a fixed one. */
    @VisibleForTesting var clock: Clock = Clock.systemDefaultZone()
  }
}
