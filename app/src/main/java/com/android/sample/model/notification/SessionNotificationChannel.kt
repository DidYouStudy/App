// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.android.sample.R

/**
 * The notification channel of the session reminders.
 *
 * Its sound and vibration are Android's defaults for a channel; the user changes them in the
 * system's settings for the channel. It is high importance, so a reminder shows over the app the
 * user is in.
 */
object SessionNotificationChannel {
  /** Identifier of the channel, stable across app versions. */
  const val ID = "session_reminders"

  /**
   * Creates the channel. Creating a channel that already exists changes nothing, so it is safe to
   * call this on every app start, and before posting a notification.
   */
  fun create(context: Context) {
    val channel =
        NotificationChannelCompat.Builder(ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.notification_channel_name))
            .setDescription(context.getString(R.string.notification_channel_description))
            .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)
  }
}
