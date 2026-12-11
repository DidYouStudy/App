// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.event.EventType
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** A receiver that does nothing, standing in for the real one, which belongs to the screens. */
class FakeAlarmReceiver : BroadcastReceiver() {
  /** Ignores the alarm: the tests only look at how it was set. */
  override fun onReceive(context: Context, intent: Intent) = Unit
}

/** Tests how single alarms are set and cancelled, on the Robolectric alarm service. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationAlarmsTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val alarms = SessionNotificationAlarms(context, FakeAlarmReceiver::class.java)
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")

  /** Builds the payload of event [eventId], with a notification due at [at]. */
  private fun payload(eventId: String, at: Instant = startsAt.minusSeconds(600)) =
      SessionNotificationPayload(
          eventId = eventId,
          subject = "Algebra",
          type = EventType.EXERCISE_SESSION,
          startsAt = startsAt,
          notification = ScheduledNotification(NotificationKind.START_SOON, at),
      )

  /** Returns the alarms the alarm service holds. */
  private fun scheduled() = shadowOf(alarmManager).scheduledAlarms

  /** Returns the ID of the event an alarm belongs to, read from its intent. */
  private fun eventIdOf(alarm: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm) =
      SessionNotificationPayload.fromIntent(shadowOf(alarm.operation).savedIntent)!!.eventId

  /** Setting a payload schedules exactly one alarm, at the time of its notification. */
  @Test
  fun scheduleSetsOneAlarmAtTheNotification() {
    val payload = payload("event-1")

    alarms.schedule(payload, 0)

    assertEquals(1, scheduled().size)
    val alarm = scheduled().single()
    assertEquals(payload.notification.at.toEpochMilli(), alarm.triggerAtMs)
    assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
    assertTrue(alarm.isAllowWhileIdle)
  }

  /** The alarm carries the payload, so the receiver can read it back when it goes off. */
  @Test
  fun scheduledAlarmCarriesThePayload() {
    val payload = payload("event-1")

    alarms.schedule(payload, 0)

    val intent = shadowOf(scheduled().single().operation).savedIntent
    assertEquals(payload, SessionNotificationPayload.fromIntent(intent))
    assertEquals(FakeAlarmReceiver::class.java.name, intent.component!!.className)
  }

  /** A second alarm at the same position of an event replaces the first, time and payload. */
  @Test
  fun secondScheduleAtTheSamePositionReplacesTheAlarm() {
    alarms.schedule(payload("event-1", at = startsAt.minusSeconds(600)), 0)
    val later = payload("event-1", at = startsAt.minusSeconds(300)).copy(subject = "Physics")

    alarms.schedule(later, 0)

    assertEquals(1, scheduled().size)
    val alarm = scheduled().single()
    assertEquals(later.notification.at.toEpochMilli(), alarm.triggerAtMs)
    // The intent carries the new payload too, not the one of the replaced alarm.
    val intent = shadowOf(alarm.operation).savedIntent
    assertEquals(later, SessionNotificationPayload.fromIntent(intent))
  }

  /** Two positions of one event are two alarms. */
  @Test
  fun twoPositionsGiveTwoAlarms() {
    alarms.schedule(payload("event-1"), 0)
    alarms.schedule(payload("event-1", at = startsAt), 1)

    assertEquals(2, scheduled().size)
  }

  /** Two events never share an alarm. */
  @Test
  fun twoEventsGiveTwoAlarms() {
    alarms.schedule(payload("event-1"), 0)
    alarms.schedule(payload("event-2"), 0)

    assertEquals(setOf("event-1", "event-2"), scheduled().map { eventIdOf(it) }.toSet())
    assertEquals(2, scheduled().size)
  }

  /** Cancelling removes the one alarm at that position, and no other of the same event. */
  @Test
  fun cancelRemovesOnlyThatPosition() {
    alarms.schedule(payload("event-1"), 0)
    alarms.schedule(payload("event-1", at = startsAt), 1)

    alarms.cancel("event-1", 0)

    assertEquals(startsAt.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** Cancelling an alarm of one event leaves the alarms of the other events. */
  @Test
  fun cancelLeavesOtherEvents() {
    alarms.schedule(payload("event-1"), 0)
    alarms.schedule(payload("event-2"), 0)

    alarms.cancel("event-1", 0)

    assertEquals(listOf("event-2"), scheduled().map { eventIdOf(it) })
  }

  /** An alarm can be set again after it was cancelled. */
  @Test
  fun alarmCanBeSetAgainAfterCancel() {
    alarms.schedule(payload("event-1"), 0)
    alarms.cancel("event-1", 0)

    alarms.schedule(payload("event-1"), 0)

    assertEquals(listOf("event-1"), scheduled().map { eventIdOf(it) })
  }

  /** Cancelling an alarm that does not exist changes nothing, and does not fail. */
  @Test
  fun cancelOfUnknownAlarmIsANoOp() {
    alarms.schedule(payload("event-1"), 0)

    alarms.cancel("unknown", 0)
    alarms.cancel("event-1", 7)

    assertEquals(listOf("event-1"), scheduled().map { eventIdOf(it) })
  }

  /** The IDs of events can hold any character, and still give distinct alarms. */
  @Test
  fun eventIdsWithSpecialCharactersGiveDistinctAlarms() {
    alarms.schedule(payload("a/b"), 0)
    alarms.schedule(payload("a b"), 0)

    assertEquals(2, scheduled().size)
    alarms.cancel("a/b", 0)
    assertEquals(listOf("a b"), scheduled().map { eventIdOf(it) })
  }
}
