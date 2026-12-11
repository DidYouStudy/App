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
   * Channels of earlier builds, one per combination of the app's former sound and vibration
   * settings. The fourth one, with sound and vibration, had the ID [ID] and is kept as this
   * channel.
   */
  private val OLD_IDS =
      listOf("session_reminders_sound", "session_reminders_vibration", "session_reminders_silent")

  /**
   * Creates the channel, and deletes the channels of earlier builds, which would otherwise stay
   * listed, unused, in the app's notification settings. Creating a channel that already exists and
   * deleting one that does not both change nothing, so it is safe to call this on every app start,
   * and before posting a notification.
   */
  fun create(context: Context) {
    val manager = NotificationManagerCompat.from(context)
    OLD_IDS.forEach(manager::deleteNotificationChannel)
    val channel =
        NotificationChannelCompat.Builder(ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.notification_channel_name))
            .setDescription(context.getString(R.string.notification_channel_description))
            .build()
    manager.createNotificationChannel(channel)
  }
}
