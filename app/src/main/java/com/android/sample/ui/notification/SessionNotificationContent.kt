// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.android.sample.R
import com.android.sample.model.notification.NotificationKind
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationPayload
import com.android.sample.ui.theme.labelRes
import java.time.Duration

/**
 * Builds what the user sees of a session notification: its title, its text and the [Notification]
 * itself. The texts come from the string resources, so they follow the device language.
 */
object SessionNotificationContent {
  /**
   * Builds the notification of [payload]'s reminder, to be posted on [channel].
   *
   * Tapping it opens the app, and it disappears once tapped. A text too long for one line, for
   * example because of a long subject, can be read in full by expanding the notification.
   */
  fun build(
      context: Context,
      payload: SessionNotificationPayload,
      channel: SessionNotificationChannel,
  ): Notification {
    val message = text(context, payload)
    val builder =
        NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title(context, payload.notification.kind))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            // The time shown on the notification is the moment the reminder is about.
            .setWhen(payload.notification.at.toEpochMilli())
            .setShowWhen(true)
    openAppIntent(context)?.let { builder.setContentIntent(it) }
    return builder.build()
  }

  /** Returns the title of a notification of [kind]. */
  fun title(context: Context, kind: NotificationKind): String =
      context.getString(
          when (kind) {
            NotificationKind.START_SOON -> R.string.notification_title_start_soon
            NotificationKind.BREAK_START -> R.string.notification_title_break_start
            NotificationKind.BREAK_END -> R.string.notification_title_break_end
            NotificationKind.SESSION_END -> R.string.notification_title_session_end
          }
      )

  /**
   * Returns the text of [payload]'s notification, naming the event by its subject, or by its type
   * when it has no (or a blank) subject.
   */
  fun text(context: Context, payload: SessionNotificationPayload): String {
    val subject = subject(context, payload)
    return when (payload.notification.kind) {
      NotificationKind.START_SOON -> startText(context, payload, subject)
      NotificationKind.BREAK_START ->
          context.getString(R.string.notification_text_break_start, subject)
      NotificationKind.BREAK_END -> context.getString(R.string.notification_text_break_end, subject)
      NotificationKind.SESSION_END ->
          context.getString(R.string.notification_text_session_end, subject)
    }
  }

  /** Returns the subject of the event, or the label of its type when the subject is missing. */
  private fun subject(context: Context, payload: SessionNotificationPayload): String =
      payload.subject?.takeIf { it.isNotBlank() } ?: context.getString(payload.type.labelRes())

  /** Returns "starts in N minutes", or "starts now" when the reminder is due at the start. */
  private fun startText(
      context: Context,
      payload: SessionNotificationPayload,
      subject: String,
  ): String {
    val minutes = Duration.between(payload.notification.at, payload.startsAt).toMinutes().toInt()
    return if (minutes <= 0) {
      context.getString(R.string.notification_text_start_now, subject)
    } else {
      context.resources.getQuantityString(
          R.plurals.notification_text_start_in_minutes,
          minutes,
          subject,
          minutes,
      )
    }
  }

  /** Returns the intent that opens the app, or null if the system has no launch intent for it. */
  private fun openAppIntent(context: Context): PendingIntent? {
    val launch =
        context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
    // Return to the app's existing screen, closing anything opened above it, instead of stacking a
    // second copy of the app.
    launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(
        context,
        0,
        launch,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
  }
}
