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

/** Tests how the alarm of each event is set and cancelled, on the Robolectric alarm service. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationAlarmsTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val alarms = SessionNotificationAlarms(context, FakeAlarmReceiver::class.java)
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")

  /** Builds the payload of event [eventId], whose next notification is due at [at]. */
  private fun payload(eventId: String, at: Instant = startsAt.minusSeconds(600)) =
      SessionNotificationPayload(
          eventId = eventId,
          subject = "Algebra",
          type = EventType.EXERCISE_SESSION,
          startsAt = startsAt,
          pending =
              listOf(
                  ScheduledNotification(NotificationKind.START_SOON, at),
                  ScheduledNotification(NotificationKind.SESSION_END, startsAt.plusSeconds(3600)),
              ),
      )

  /** Returns the alarms the alarm service holds. */
  private fun scheduled() = shadowOf(alarmManager).scheduledAlarms

  /** Returns the ID of the event an alarm belongs to, read from its intent. */
  private fun eventIdOf(alarm: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm) =
      SessionNotificationPayload.fromIntent(shadowOf(alarm.operation).savedIntent)!!.eventId

  /** Setting a payload schedules exactly one alarm, at the time of its next notification. */
  @Test
  fun setSchedulesOneAlarmAtTheNextNotification() {
    val payload = payload("event-1")

    alarms.set(payload)

    assertEquals(1, scheduled().size)
    val alarm = scheduled().single()
    assertEquals(payload.next.at.toEpochMilli(), alarm.triggerAtMs)
    assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
    assertTrue(alarm.isAllowWhileIdle)
  }

  /** The alarm carries the payload, so the receiver can read it back when it goes off. */
  @Test
  fun setAlarmCarriesThePayload() {
    val payload = payload("event-1")

    alarms.set(payload)

    val intent = shadowOf(scheduled().single().operation).savedIntent
    assertEquals(payload, SessionNotificationPayload.fromIntent(intent))
    assertEquals(FakeAlarmReceiver::class.java.name, intent.component!!.className)
  }

  /** A second alarm of the same event replaces the first instead of adding to it. */
  @Test
  fun secondSetForTheSameEventReplacesTheAlarm() {
    alarms.set(payload("event-1", at = startsAt.minusSeconds(600)))
    val later = payload("event-1", at = startsAt.minusSeconds(300))

    alarms.set(later)

    assertEquals(1, scheduled().size)
    assertEquals(later.next.at.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** Two events never share an alarm. */
  @Test
  fun twoEventsGiveTwoAlarms() {
    alarms.set(payload("event-1"))
    alarms.set(payload("event-2"))

    assertEquals(setOf("event-1", "event-2"), scheduled().map { eventIdOf(it) }.toSet())
    assertEquals(2, scheduled().size)
  }

  /** Cancelling an event removes its alarm and leaves the alarms of the other events. */
  @Test
  fun cancelRemovesOnlyThatEventsAlarm() {
    alarms.set(payload("event-1"))
    alarms.set(payload("event-2"))

    alarms.cancel("event-1")

    assertEquals(listOf("event-2"), scheduled().map { eventIdOf(it) })
  }

  /** An event can be given a new alarm after its alarm was cancelled. */
  @Test
  fun eventCanBeScheduledAgainAfterCancel() {
    alarms.set(payload("event-1"))
    alarms.cancel("event-1")

    alarms.set(payload("event-1"))

    assertEquals(listOf("event-1"), scheduled().map { eventIdOf(it) })
  }

  /** Cancelling an event that has no alarm changes nothing, and does not fail. */
  @Test
  fun cancelOfUnknownEventIsANoOp() {
    alarms.set(payload("event-1"))

    alarms.cancel("unknown")

    assertEquals(listOf("event-1"), scheduled().map { eventIdOf(it) })
  }

  /** Cancelling with nothing scheduled at all does not fail. */
  @Test
  fun cancelWithNoAlarmsDoesNothing() {
    alarms.cancel("event-1")

    assertTrue(scheduled().isEmpty())
  }

  /** The IDs of events can hold any character, and still give distinct alarms. */
  @Test
  fun eventIdsWithSpecialCharactersGiveDistinctAlarms() {
    alarms.set(payload("a/b"))
    alarms.set(payload("a b"))

    assertEquals(2, scheduled().size)
    alarms.cancel("a/b")
    assertEquals(listOf("a b"), scheduled().map { eventIdOf(it) })
  }
}
