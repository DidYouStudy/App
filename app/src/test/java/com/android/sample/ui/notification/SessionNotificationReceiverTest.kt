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
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
      ScheduledNotification(NotificationKind.BREAK_START, startsAt.plusSeconds(2700))

  /** Allows posting notifications, as a user of Android 13 or later does after being asked. */
  @Before
  fun grantNotificationPermission() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
  }

  /** Delivers the alarms on time: the receiver's clock reads the start reminder's due time. */
  @Before
  fun fixTheClock() {
    SessionNotificationReceiver.clock = Clock.fixed(startSoon.at, ZoneOffset.UTC)
  }

  /** Gives the receiver back the system clock. */
  @After
  fun resetTheClock() {
    SessionNotificationReceiver.clock = Clock.systemDefaultZone()
  }

  /** Builds the payload showing [notification] for event [eventId]. */
  private fun payload(
      notification: ScheduledNotification,
      eventId: String = "event-1",
  ) =
      SessionNotificationPayload(
          eventId,
          "Algebra",
          EventType.EXERCISE_SESSION,
          startsAt,
          notification,
      )

  /** Fires the alarm carrying [payload] at the receiver, as the alarm service does. */
  private fun fire(payload: SessionNotificationPayload) =
      fire(payload.writeTo(Intent(context, SessionNotificationReceiver::class.java), 0))

  /** Delivers [intent] to a new receiver. */
  private fun fire(intent: Intent) = SessionNotificationReceiver().onReceive(context, intent)

  /** Returns the notification shown for [eventId], or null if there is none. */
  private fun shown(eventId: String = "event-1"): Notification? =
      shadowOf(notificationManager)
          .getNotification(eventId, SessionNotificationAlarms.NOTIFICATION_ID)

  /** The notification is posted in the slot of its event, with the title and text of its kind. */
  @Test
  fun postsTheNotificationInTheSlotOfItsEvent() {
    // A break reminder: its text has no clock time, so it does not depend on the time zone.
    fire(payload(breakStart))

    assertEquals(1, shadowOf(notificationManager).size())
    val notification = shown()!!
    assertEquals("Break time!", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    assertEquals(
        "Take a rest from Algebra.",
        notification.extras.getCharSequence(Notification.EXTRA_TEXT),
    )
  }

  /** The notification is posted on the session reminders channel. */
  @Test
  fun postsOnTheSessionRemindersChannel() {
    fire(payload(startSoon))

    assertEquals(SessionNotificationChannel.ID, shown()!!.channelId)
  }

  /** The channel exists when the notification is posted, even if the app never created it. */
  @Test
  fun createsTheChannelBeforePosting() {
    fire(payload(startSoon))

    assertNotNull(notificationManager.getNotificationChannel(SessionNotificationChannel.ID))
  }

  /** The later reminders have their own alarms, so showing one sets none. */
  @Test
  fun setsNoAlarm() {
    fire(payload(startSoon))

    assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())
  }

  /** Two events show two notifications, each in its own slot. */
  @Test
  fun eventsHaveASlotEach() {
    fire(payload(startSoon, eventId = "event-1"))
    fire(payload(startSoon, eventId = "event-2"))

    assertNotNull(shown("event-1"))
    assertNotNull(shown("event-2"))
    assertEquals(2, shadowOf(notificationManager).size())
  }

  /** A new notification of an event takes the place of the one it still shows. */
  @Test
  fun newNotificationReplacesTheOneOfTheSameEvent() {
    fire(payload(startSoon))
    fire(payload(breakStart))

    assertEquals(1, shadowOf(notificationManager).size())
    assertEquals(
        "Break time!",
        shown()!!.extras.getCharSequence(Notification.EXTRA_TITLE),
    )
  }

  /** With notifications off in the system settings, nothing is posted. */
  @Test
  fun postsNothingWhenNotificationsAreDisabledInTheSystem() {
    shadowOf(notificationManager).setNotificationsEnabled(false)

    fire(payload(startSoon))

    assertEquals(0, shadowOf(notificationManager).size())
  }

  /** Without the permission to post, nothing is posted. */
  @Test
  fun postsNothingWithoutThePostNotificationsPermission() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    fire(payload(startSoon))

    assertEquals(0, shadowOf(notificationManager).size())
  }

  /** Before Android 13 there is no notification permission to grant, and reminders still show. */
  @Test
  @Config(sdk = [32])
  fun postsOnAndroid12WithoutTheNotificationPermission() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    fire(payload(startSoon))

    assertNotNull(shown())
  }

  /** A reminder arriving more than the late limit after its due time is not posted. */
  @Test
  fun postsNothingWhenTheReminderArrivesTooLate() {
    val late = startSoon.at.plus(SessionNotificationPayload.LATE_LIMIT).plusSeconds(1)
    SessionNotificationReceiver.clock = Clock.fixed(late, ZoneOffset.UTC)

    fire(payload(startSoon))

    assertEquals(0, shadowOf(notificationManager).size())
  }

  /** An intent that carries no payload, such as a foreign one, is ignored. */
  @Test
  fun ignoresAnIntentWithoutPayload() {
    fire(Intent(context, SessionNotificationReceiver::class.java))

    assertEquals(0, shadowOf(notificationManager).size())
  }
}
