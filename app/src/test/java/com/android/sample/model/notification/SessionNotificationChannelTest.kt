// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.Application
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.android.sample.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the four notification channels of the session reminders, on a Robolectric system. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationChannelTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val manager = NotificationManagerCompat.from(context)

  /** Every combination of the two settings maps to its own channel, with no gap or overlap. */
  @Test
  fun forFeedbackPicksTheChannelMatchingBothSettings() {
    assertEquals(
        SessionNotificationChannel.SOUND_AND_VIBRATION,
        SessionNotificationChannel.forFeedback(sound = true, vibration = true),
    )
    assertEquals(
        SessionNotificationChannel.SOUND_ONLY,
        SessionNotificationChannel.forFeedback(sound = true, vibration = false),
    )
    assertEquals(
        SessionNotificationChannel.VIBRATION_ONLY,
        SessionNotificationChannel.forFeedback(sound = false, vibration = true),
    )
    assertEquals(
        SessionNotificationChannel.SILENT,
        SessionNotificationChannel.forFeedback(sound = false, vibration = false),
    )
  }

  /** The channel IDs are what the system stores the user's choices under, so they must differ. */
  @Test
  fun channelIdsAreUnique() {
    val ids = SessionNotificationChannel.entries.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
  }

  @Test
  fun createAllCreatesEveryChannelWithHighImportance() {
    SessionNotificationChannel.createAll(context)

    for (channel in SessionNotificationChannel.entries) {
      val created = manager.getNotificationChannelCompat(channel.id)
      assertNotNull(channel.id, created)
      assertEquals(channel.id, NotificationManagerCompat.IMPORTANCE_HIGH, created!!.importance)
      assertEquals(channel.id, context.getString(channel.nameRes), created.name.toString())
      assertEquals(
          channel.id,
          context.getString(R.string.notification_channel_description),
          created.description,
      )
    }
  }

  /** The system, not the app, plays the sound and vibrates, so the channel must say which. */
  @Test
  fun channelsCarryTheirSoundAndVibration() {
    SessionNotificationChannel.createAll(context)

    for (channel in SessionNotificationChannel.entries) {
      val created = manager.getNotificationChannelCompat(channel.id)!!
      assertEquals(channel.id, channel.vibration, created.shouldVibrate())
      if (channel.sound) {
        assertNotNull(channel.id, created.sound)
      } else {
        assertNull(channel.id, created.sound)
      }
    }
  }

  @Test
  fun silentChannelHasNeitherSoundNorVibration() {
    SessionNotificationChannel.createAll(context)

    val silent = manager.getNotificationChannelCompat(SessionNotificationChannel.SILENT.id)!!

    assertNull(silent.sound)
    assertFalse(silent.shouldVibrate())
  }

  @Test
  fun soundAndVibrationChannelHasBoth() {
    SessionNotificationChannel.createAll(context)

    val full =
        manager.getNotificationChannelCompat(SessionNotificationChannel.SOUND_AND_VIBRATION.id)!!

    assertNotNull(full.sound)
    assertTrue(full.shouldVibrate())
  }

  /** Called on every app start and before every post, so a second call must change nothing. */
  @Test
  fun createAllTwiceKeepsFourChannels() {
    SessionNotificationChannel.createAll(context)
    SessionNotificationChannel.createAll(context)

    val ours = SessionNotificationChannel.entries.map { it.id }.toSet()
    val created = manager.notificationChannelsCompat.map { it.id }.filter { it in ours }
    assertEquals(4, created.size)
  }
}
