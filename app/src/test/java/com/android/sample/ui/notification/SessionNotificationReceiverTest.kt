// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.event.EventType
import com.android.sample.model.notification.NotificationKind
import com.android.sample.model.notification.ScheduledNotification
import com.android.sample.model.notification.SessionNotificationAlarms
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationPayload
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Tests the receiver that shows a session notification when an alarm goes off. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationReceiverTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")

  private val startSoon =
      ScheduledNotification(NotificationKind.START_SOON, startsAt.minusSeconds(600))
  private val breakStart =
      ScheduledNotification(NotificationKind.BREAK_START, startsAt.plusSeconds(2700), index = 1)
  private val sessionEnd =
      ScheduledNotification(NotificationKind.SESSION_END, startsAt.plusSeconds(3600))

  /** Allows posting notifications, as a user of Android 13 or later does after being asked. */
  @Before
  fun grantNotificationPermission() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
  }

  /** Puts the shared settings back to the real ones, so no test leaks into another. */
  @After
  fun resetSettings() {
    AppSettingsRepositoryProvider.setRepository(null)
  }

  /** Makes the receiver read [settings], as it reads the shared settings when an alarm fires. */
  private fun useSettings(settings: AppSettings) {
    AppSettingsRepositoryProvider.setRepository(InMemoryAppSettingsRepository(settings))
  }

  /** Builds the payload of event [eventId] with the notifications still to show. */
  private fun payload(
      vararg pending: ScheduledNotification,
      eventId: String = "event-1",
  ) =
      SessionNotificationPayload(
          eventId,
          "Algebra",
          EventType.EXERCISE_SESSION,
          startsAt,
          pending.toList(),
      )

  /** Fires the alarm carrying [payload] at the receiver, as the alarm service does. */
  private fun fire(payload: SessionNotificationPayload) =
      fire(payload.writeTo(Intent(context, SessionNotificationReceiver::class.java)))

  /** Delivers [intent] to a new receiver. */
  private fun fire(intent: Intent) = SessionNotificationReceiver().onReceive(context, intent)

  /** Returns the notification shown for [eventId], or null if there is none. */
  private fun shown(eventId: String = "event-1"): Notification? =
      shadowOf(notificationManager)
          .getNotification(eventId, SessionNotificationAlarms.NOTIFICATION_ID)

  /** Returns the alarms the alarm service holds. */
  private fun scheduled() = shadowOf(alarmManager).scheduledAlarms

  /** The notification is posted in the slot of its event, with the title and text of its kind. */
  @Test
  fun postsTheNextNotificationInTheSlotOfItsEvent() {
    useSettings(AppSettings())

    fire(payload(startSoon, breakStart))

    assertEquals(1, shadowOf(notificationManager).size())
    val notification = shown()!!
    assertEquals("Starting soon", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    assertEquals(
        "Algebra starts in 10 minutes.",
        notification.extras.getCharSequence(Notification.EXTRA_TEXT),
    )
  }

  /** Each combination of sound and vibration settings posts on its own channel. */
  @Test
  fun postsOnTheChannelOfEachSettingsCombination() {
    for ((sound, vibration) in listOf(true to true, true to false, false to true, false to false)) {
      notificationManager.cancelAll()
      useSettings(AppSettings(timerSoundEnabled = sound, timerVibrationEnabled = vibration))

      fire(payload(startSoon))

      assertEquals(
          "sound=$sound vibration=$vibration",
          SessionNotificationChannel.forFeedback(sound, vibration).id,
          shown()!!.channelId,
      )
    }
  }

  /** The channels exist when the notification is posted, even if the app never created them. */
  @Test
  fun createsTheChannelsBeforePosting() {
    useSettings(AppSettings())

    fire(payload(startSoon))

    for (channel in SessionNotificationChannel.entries) {
      assertNotNull(channel.id, notificationManager.getNotificationChannel(channel.id))
    }
  }

  /** Once shown, the alarm is set again for the notification after it, with what remains. */
  @Test
  fun setsTheNextAlarmForTheFollowingNotification() {
    useSettings(AppSettings())
    val payload = payload(startSoon, breakStart, sessionEnd)

    fire(payload)

    val alarm = scheduled().single()
    assertEquals(breakStart.at.toEpochMilli(), alarm.triggerAtMs)
    val carried = SessionNotificationPayload.fromIntent(shadowOf(alarm.operation).savedIntent)
    assertEquals(payload.afterNext(), carried)
  }

  /** After the last notification the chain ends: no alarm is left. */
  @Test
  fun setsNoAlarmAfterTheLastNotification() {
    useSettings(AppSettings())

    fire(payload(sessionEnd))

    assertNotNull(shown())
    assertTrue(scheduled().isEmpty())
  }

  /** Two events show two notifications, each in its own slot. */
  @Test
  fun eventsHaveASlotEach() {
    useSettings(AppSettings())

    fire(payload(startSoon, eventId = "event-1"))
    fire(payload(startSoon, eventId = "event-2"))

    assertNotNull(shown("event-1"))
    assertNotNull(shown("event-2"))
    assertEquals(2, shadowOf(notificationManager).size())
  }

  /** A new notification of an event takes the place of the one it still shows. */
  @Test
  fun newNotificationReplacesTheOneOfTheSameEvent() {
    useSettings(AppSettings())

    fire(payload(startSoon, breakStart))
    fire(payload(breakStart, sessionEnd))

    assertEquals(1, shadowOf(notificationManager).size())
    assertEquals(
        "Break time!",
        shown()!!.extras.getCharSequence(Notification.EXTRA_TITLE),
    )
  }

  /** With the reminders switched off nothing is shown, but the next alarm is still set. */
  @Test
  fun postsNothingButSetsTheNextAlarmWhenRemindersAreOff() {
    useSettings(AppSettings(notificationsEnabled = false))

    fire(payload(startSoon, breakStart))

    assertNull(shown())
    assertEquals(0, shadowOf(notificationManager).size())
    assertEquals(breakStart.at.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** With notifications off in the system settings, nothing is posted but the next alarm is set. */
  @Test
  fun postsNothingWhenNotificationsAreDisabledInTheSystem() {
    useSettings(AppSettings())
    shadowOf(notificationManager).setNotificationsEnabled(false)

    fire(payload(startSoon, breakStart))

    assertEquals(0, shadowOf(notificationManager).size())
    assertEquals(breakStart.at.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** Without the permission to post, nothing is posted but the next alarm is set. */
  @Test
  fun postsNothingWithoutThePostNotificationsPermission() {
    useSettings(AppSettings())
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    fire(payload(startSoon, breakStart))

    assertEquals(0, shadowOf(notificationManager).size())
    assertEquals(breakStart.at.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** Before Android 13 there is no notification permission to grant, and reminders still show. */
  @Test
  @Config(sdk = [32])
  fun postsOnAndroid12WithoutTheNotificationPermission() {
    useSettings(AppSettings())
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    fire(payload(startSoon))

    assertNotNull(shown())
  }

  /** An intent that carries no payload, such as a foreign one, is ignored. */
  @Test
  fun ignoresAnIntentWithoutPayload() {
    useSettings(AppSettings())

    fire(Intent(context, SessionNotificationReceiver::class.java))

    assertEquals(0, shadowOf(notificationManager).size())
    assertTrue(scheduled().isEmpty())
  }
}
