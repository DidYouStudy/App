// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.Application
import android.provider.Settings
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.android.sample.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the notification channel of the session reminders, on a Robolectric system. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationChannelTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val manager = NotificationManagerCompat.from(context)

  /** The channel has the app's name and description, and high importance so it shows over apps. */
  @Test
  fun createMakesTheChannelWithHighImportance() {
    SessionNotificationChannel.create(context)

    val created = manager.getNotificationChannelCompat(SessionNotificationChannel.ID)
    assertNotNull(created)
    assertEquals(NotificationManagerCompat.IMPORTANCE_HIGH, created!!.importance)
    assertEquals(context.getString(R.string.notification_channel_name), created.name.toString())
    assertEquals(
        context.getString(R.string.notification_channel_description),
        created.description,
    )
  }

  /** The app sets no sound of its own: the channel keeps Android's default one. */
  @Test
  fun createKeepsTheDefaultSound() {
    SessionNotificationChannel.create(context)

    val created = manager.getNotificationChannelCompat(SessionNotificationChannel.ID)!!
    assertEquals(Settings.System.DEFAULT_NOTIFICATION_URI, created.sound)
  }

  /** Called on every app start and before every post, so a second call must change nothing. */
  @Test
  fun createTwiceKeepsOneChannel() {
    SessionNotificationChannel.create(context)
    SessionNotificationChannel.create(context)

    val ours = manager.notificationChannelsCompat.filter { it.id == SessionNotificationChannel.ID }
    assertEquals(1, ours.size)
  }

  /**
   * On a device updated from a build with four channels, one per sound and vibration setting, only
   * the reminders channel is left; it keeps the ID of the former "sound and vibration" one.
   */
  @Test
  fun createDeletesTheChannelsOfEarlierBuilds() {
    val earlierIds =
        listOf(
            SessionNotificationChannel.ID,
            "session_reminders_sound",
            "session_reminders_vibration",
            "session_reminders_silent",
        )
    earlierIds.forEach { id ->
      manager.createNotificationChannel(
          NotificationChannelCompat.Builder(id, NotificationManagerCompat.IMPORTANCE_HIGH)
              .setName(id)
              .build()
      )
    }

    SessionNotificationChannel.create(context)

    assertEquals(
        listOf(SessionNotificationChannel.ID),
        manager.notificationChannelsCompat.map { it.id },
    )
  }
}
