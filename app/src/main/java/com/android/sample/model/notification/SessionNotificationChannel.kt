// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Context
import android.media.AudioAttributes
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.android.sample.R

/**
 * The notification channels of the session reminders.
 *
 * From Android 8 the sound and the vibration of a notification belong to its channel and cannot be
 * chosen per notification. The user's "Timer sound" and "Timer vibration" settings can change at
 * any time, so there is one channel for each of the four combinations, and a reminder is posted on
 * the one matching the settings at that moment (see [forFeedback]). All four are high importance,
 * so a reminder shows over the app the user is in, whether or not it makes a sound.
 *
 * The system keeps a channel's settings the first time it is created and ignores later changes made
 * by the app. A channel whose behaviour has to change therefore needs a new [id].
 *
 * @property id identifier of the channel, stable across app versions.
 * @property nameRes the channel name the user sees in the system settings.
 * @property sound whether notifications on this channel play the default notification sound.
 * @property vibration whether notifications on this channel vibrate.
 */
enum class SessionNotificationChannel(
    val id: String,
    @StringRes val nameRes: Int,
    val sound: Boolean,
    val vibration: Boolean,
) {
  SOUND_AND_VIBRATION("session_reminders", R.string.notification_channel_name, true, true),
  SOUND_ONLY("session_reminders_sound", R.string.notification_channel_name_sound, true, false),
  VIBRATION_ONLY(
      "session_reminders_vibration",
      R.string.notification_channel_name_vibration,
      false,
      true,
  ),
  SILENT("session_reminders_silent", R.string.notification_channel_name_silent, false, false);

  companion object {
    /** Returns the channel for the user's current sound and vibration settings. */
    fun forFeedback(sound: Boolean, vibration: Boolean): SessionNotificationChannel =
        entries.first {
          it.sound == sound && it.vibration == vibration
        }

    /**
     * Creates the four channels. Creating a channel that already exists changes nothing, so it is
     * safe to call this on every app start, and before posting a notification.
     */
    fun createAll(context: Context) {
      val manager = NotificationManagerCompat.from(context)
      for (channel in entries) {
        manager.createNotificationChannel(channel.build(context))
      }
    }
  }

  /** Builds the channel definition: high importance, with this channel's sound and vibration. */
  private fun build(context: Context): NotificationChannelCompat {
    val builder =
        NotificationChannelCompat.Builder(id, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(nameRes))
            .setDescription(context.getString(R.string.notification_channel_description))
            .setVibrationEnabled(vibration)
    if (sound) {
      val attributes =
          AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_NOTIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
      builder.setSound(Settings.System.DEFAULT_NOTIFICATION_URI, attributes)
    } else {
      builder.setSound(null, null)
    }
    return builder.build()
  }
}
