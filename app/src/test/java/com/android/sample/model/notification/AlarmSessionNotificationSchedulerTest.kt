// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.os.DeadSystemException
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.android.sample.R
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Tests the scheduler that turns events into alarms, on the Robolectric alarm service. */
@RunWith(RobolectricTestRunner::class)
class AlarmSessionNotificationSchedulerTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  private val now = Instant.parse("2026-10-28T12:00:00Z")
  private val clock = Clock.fixed(now, ZoneOffset.UTC)
  private val eventStart = Instant.parse("2026-10-28T13:00:00Z")
  private val preferences = UserPreferences(userId = "alice")

  private val settings = InMemoryAppSettingsRepository(AppSettings(reminderLeadMinutes = 10))
  private val scheduler = newScheduler()

  /** Returns a scheduler on the Robolectric system, as the app would build it. */
  private fun newScheduler() =
      AlarmSessionNotificationScheduler(
          context,
          settings,
          FakeAlarmReceiver::class.java,
          FakeAlarmReceiver::class.java,
          clock,
      )

  /** Builds a two-hour personal event starting at [start]. */
  private fun event(id: String = "event-1", start: Instant = eventStart) =
      PersonalEvent(
          id = id,
          ownerId = "alice",
          details =
              EventDetails(EventType.STUDY_SESSION, "Algebra", start, start.plusSeconds(7200)),
          createdAt = Instant.EPOCH,
      )

  /** Returns the alarms the alarm service holds. */
  private fun scheduled() = shadowOf(alarmManager).scheduledAlarms

  /** Returns the payloads carried by the alarms, earliest notification first. */
  private fun payloads() =
      scheduled()
          .map { SessionNotificationPayload.fromIntent(shadowOf(it.operation).savedIntent)!! }
          .sortedBy { it.notification.at }

  /** Returns the notifications the calculator gives for [event], with the 10-minute lead. */
  private fun expected(
      event: PersonalEvent = event(),
      userPreferences: UserPreferences = preferences,
  ) =
      SessionNotificationCalculator.compute(
          event,
          userPreferences,
          clock,
          java.time.Duration.ofMinutes(10),
          SessionNotificationScheduler.HORIZON,
      )

  /** Returns a scheduler using [alarmService]; the rest is still the Robolectric system. */
  private fun schedulerUsing(alarmService: AlarmManager): AlarmSessionNotificationScheduler {
    val wrapped =
        object : ContextWrapper(context) {
          override fun getSystemService(name: String): Any? =
              if (name == ALARM_SERVICE) alarmService else super.getSystemService(name)

          override fun getApplicationContext(): Context = this
        }
    return AlarmSessionNotificationScheduler(
        wrapped,
        settings,
        FakeAlarmReceiver::class.java,
        FakeAlarmReceiver::class.java,
        clock,
    )
  }

  /** The first alarm is the start reminder, due at the user's lead before the event. */
  @Test
  fun schedulesTheStartReminderAtTheUsersLead() {
    for (lead in listOf(0, 5, 10, 15)) {
      settings.setReminderLeadMinutes(lead)

      scheduler.scheduleForEvent(event(), preferences)

      assertEquals(
          "lead $lead",
          eventStart.minusSeconds(lead * 60L).toEpochMilli(),
          scheduled().minOf { it.triggerAtMs },
      )
      assertEquals(NotificationKind.START_SOON, payloads().first().notification.kind)
    }
  }

  /** Every notification of the event gets its own alarm, due at its time. */
  @Test
  fun setsOneAlarmForEveryNotificationOfTheEvent() {
    scheduler.scheduleForEvent(event(), preferences)

    assertEquals(expected(), payloads().map { it.notification })
    assertEquals(
        expected().map { it.at.toEpochMilli() },
        scheduled().map { it.triggerAtMs }.sorted(),
    )
    assertTrue(payloads().all { it.eventId == "event-1" })
  }

  /** Moving an event into the past removes the alarms it had, as nothing is left to show. */
  @Test
  fun removesTheAlarmsWhenTheEventMovedIntoThePast() {
    scheduler.scheduleForEvent(event(), preferences)

    scheduler.scheduleForEvent(event(start = now.minusSeconds(4 * 3600)), preferences)

    assertTrue(scheduled().isEmpty())
  }

  /** Only the notifications due within the horizon get an alarm. */
  @Test
  fun setsAlarmsOnlyWithinTheHorizon() {
    // Now is Wed 12:00, so the horizon ends Fri 12:00. The event starts Fri 12:05: only its
    // start reminder (Fri 11:55, 10 minutes before) is due before the end of the horizon.
    val farEvent = event(start = now.plus(SessionNotificationScheduler.HORIZON).plusSeconds(300))

    scheduler.scheduleForEvent(farEvent, preferences)

    assertEquals(listOf(NotificationKind.START_SOON), payloads().map { it.notification.kind })
  }

  /** An event that is already over has nothing to schedule. */
  @Test
  fun schedulesNothingForAPastEvent() {
    scheduler.scheduleForEvent(event(start = now.minusSeconds(4 * 3600)), preferences)

    assertTrue(scheduled().isEmpty())
  }

  /** Editing an event replaces its alarms, so the old times no longer fire. */
  @Test
  fun editingTheEventReplacesItsAlarms() {
    scheduler.scheduleForEvent(event(), preferences)
    val moved = event(start = eventStart.plusSeconds(3600))

    scheduler.scheduleForEvent(moved, preferences)

    assertEquals(expected(moved), payloads().map { it.notification })
  }

  /** An edit that leaves fewer notifications also removes the alarms that are no longer needed. */
  @Test
  fun editingToFewerNotificationsRemovesTheExtraAlarms() {
    scheduler.scheduleForEvent(event(), preferences)
    assertTrue(scheduled().size > 2)
    val noBreaks = preferences.copy(breakFrequencyMinutes = 0)

    scheduler.scheduleForEvent(event(), noBreaks)

    assertEquals(expected(userPreferences = noBreaks), payloads().map { it.notification })
    assertEquals(2, scheduled().size)
  }

  /** A new scheduler, as after an app restart, still cancels what an earlier one set. */
  @Test
  fun cancelsTheAlarmsSetByAnEarlierScheduler() {
    scheduler.scheduleForEvent(event(), preferences)
    val restarted = newScheduler()

    restarted.cancelForEvent("event-1")

    assertTrue(scheduled().isEmpty())
  }

  /** Each event keeps its own alarms. */
  @Test
  fun eventsKeepTheirOwnAlarms() {
    scheduler.scheduleForEvent(event("event-1"), preferences)
    scheduler.scheduleForEvent(event("event-2"), preferences)

    assertEquals(2 * expected().size, scheduled().size)
  }

  /** Cancelling an event removes all its alarms, and none of another event. */
  @Test
  fun cancelRemovesTheAlarmsOfThatEvent() {
    scheduler.scheduleForEvent(event("event-1"), preferences)
    scheduler.scheduleForEvent(event("event-2"), preferences)

    scheduler.cancelForEvent("event-1")

    assertEquals(expected().size, scheduled().size)
    assertTrue(payloads().all { it.eventId == "event-2" })
  }

  /** Cancelling an event also removes the notification it already shows. */
  @Test
  fun cancelDismissesTheNotificationAlreadyShown() {
    val shown =
        NotificationCompat.Builder(context, "channel")
            .setSmallIcon(R.drawable.ic_notification)
            .build()
    notificationManager.notify("event-1", SessionNotificationAlarms.NOTIFICATION_ID, shown)
    notificationManager.notify("event-2", SessionNotificationAlarms.NOTIFICATION_ID, shown)

    scheduler.cancelForEvent("event-1")

    val shadow = shadowOf(notificationManager)
    assertNull(shadow.getNotification("event-1", SessionNotificationAlarms.NOTIFICATION_ID))
    assertNotNull(shadow.getNotification("event-2", SessionNotificationAlarms.NOTIFICATION_ID))
  }

  /** Cancelling an event that was never scheduled changes nothing and does not fail. */
  @Test
  fun cancelOfUnknownEventIsANoOp() {
    scheduler.scheduleForEvent(event("event-1"), preferences)

    scheduler.cancelForEvent("unknown")

    assertEquals(expected().size, scheduled().size)
  }

  /** The refresh alarm is set the given delay after now. */
  @Test
  fun scheduleRefreshSetsTheRefreshTheDelayAhead() {
    scheduler.scheduleRefresh(SessionNotificationScheduler.RETRY_INTERVAL)

    assertEquals(
        now.plus(SessionNotificationScheduler.RETRY_INTERVAL).toEpochMilli(),
        scheduled().single().triggerAtMs,
    )
  }

  /** Rescheduling everything removes the alarms of the events that are no longer listed. */
  @Test
  fun rescheduleAllKeepsOnlyTheListedEvents() {
    scheduler.scheduleForEvent(event("event-1"), preferences)
    scheduler.scheduleForEvent(event("event-2"), preferences)

    scheduler.rescheduleAll(listOf(event("event-3")), preferences)

    assertEquals(expected().size, scheduled().size)
    assertTrue(payloads().all { it.eventId == "event-3" })
  }

  /**
   * Cancelling everything removes every alarm, the refresh included, and every notification shown.
   */
  @Test
  fun cancelAllRemovesEveryAlarmAndNotification() {
    scheduler.scheduleForEvent(event("event-1"), preferences)
    scheduler.scheduleForEvent(event("event-2"), preferences)
    scheduler.scheduleRefresh(SessionNotificationScheduler.REFRESH_INTERVAL)
    val shown =
        NotificationCompat.Builder(context, "channel")
            .setSmallIcon(R.drawable.ic_notification)
            .build()
    notificationManager.notify("event-1", SessionNotificationAlarms.NOTIFICATION_ID, shown)

    scheduler.cancelAll()

    assertTrue(scheduled().isEmpty())
    assertTrue(shadowOf(notificationManager).allNotifications.isEmpty())
  }

  /** An event whose alarm cannot be set does not stop the next events from being scheduled. */
  @Test
  fun rescheduleAllGoesOnAfterAFailingEvent() {
    val failing: AlarmManager = mock()
    doThrow(IllegalStateException("Too many alarms"))
        .doNothing()
        .whenever(failing)
        .setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>())

    schedulerUsing(failing).rescheduleAll(listOf(event("event-1"), event("event-2")), preferences)

    // The first alarm of event-1 failed, then every alarm of event-2 was set.
    verify(failing, times(1 + expected().size))
        .setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>())
  }

  /** When setting an alarm fails halfway, the ones set before it can still be cancelled. */
  @Test
  fun alarmsSetBeforeAFailureCanStillBeCancelled() {
    val failing: AlarmManager = mock()
    doNothing()
        .doThrow(IllegalStateException("Too many alarms"))
        .whenever(failing)
        .setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>())
    val failingScheduler = schedulerUsing(failing)
    failingScheduler.scheduleForEvent(event(), preferences)

    failingScheduler.cancelForEvent("event-1")

    // The first alarm was set, and the second was prepared when the alarm service refused it.
    verify(failing, times(2)).cancel(any<PendingIntent>())
  }

  /** A failing alarm service does not make scheduling throw, so saving the event goes on. */
  @Test
  fun schedulingDoesNotThrowWhenTheAlarmServiceFails() {
    val failing: AlarmManager = mock()
    whenever(failing.setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>()))
        .thenThrow(IllegalStateException("Too many alarms"))

    schedulerUsing(failing).scheduleForEvent(event(), preferences)

    verify(failing).setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>())
  }

  /** A failing alarm service does not make cancelling throw, so deleting the event goes on. */
  @Test
  fun cancellingDoesNotThrowWhenTheAlarmServiceFails() {
    val failing: AlarmManager = mock()
    whenever(failing.cancel(any<PendingIntent>()))
        .thenThrow(IllegalStateException("Alarm service unavailable"))
    val failingScheduler = schedulerUsing(failing)
    // Cancelling only reaches the alarm service for an event that was scheduled.
    failingScheduler.scheduleForEvent(event(), preferences)

    failingScheduler.cancelForEvent("event-1")

    verify(failing).cancel(any<PendingIntent>())
  }

  /** Matches the pending intent of an alarm of the event with ID [eventId]. */
  private fun alarmOf(eventId: String) =
      argThat<PendingIntent> {
        SessionNotificationPayload.fromIntent(shadowOf(this).savedIntent)?.eventId == eventId
      }

  /**
   * When the previous alarms cannot be cancelled, rescheduling everything still sets the alarms of
   * the listed events.
   */
  @Test
  fun rescheduleAllStillSetsTheAlarmsWhenCancellingFails() {
    val failing: AlarmManager = mock()
    // What the alarm service throws when the system server has died.
    whenever(failing.cancel(alarmOf("event-1"))).thenThrow(RuntimeException(DeadSystemException()))
    val failingScheduler = schedulerUsing(failing)
    // An earlier event, so that rescheduling has alarms to cancel.
    failingScheduler.scheduleForEvent(event("event-1"), preferences)

    failingScheduler.rescheduleAll(listOf(event("event-2")), preferences)

    verify(failing).cancel(alarmOf("event-1"))
    verify(failing, times(expected().size))
        .setExactAndAllowWhileIdle(any(), any(), alarmOf("event-2"))
  }

  /** A failing alarm service does not make cancelling everything throw, so sign-out goes on. */
  @Test
  fun cancelAllDoesNotThrowWhenTheAlarmServiceFails() {
    val failing: AlarmManager = mock()
    whenever(failing.cancel(alarmOf("event-1"))).thenThrow(RuntimeException(DeadSystemException()))
    val failingScheduler = schedulerUsing(failing)
    // Cancelling only reaches the alarm service for an event that was scheduled.
    failingScheduler.scheduleForEvent(event("event-1"), preferences)

    failingScheduler.cancelAll()

    verify(failing).cancel(alarmOf("event-1"))
  }

  /** A failing alarm service does not make asking for the next refresh throw. */
  @Test
  fun scheduleRefreshDoesNotThrowWhenTheAlarmServiceFails() {
    val failing: AlarmManager = mock()
    // A matcher must be created inside each stubbing or verification call, in argument order.
    fun refresh() =
        argThat<PendingIntent> {
          shadowOf(this).savedIntent.action == SessionNotificationRefreshAlarm.ACTION_REFRESH
        }
    whenever(failing.set(any(), any(), refresh()))
        .thenThrow(RuntimeException(DeadSystemException()))

    schedulerUsing(failing).scheduleRefresh(SessionNotificationScheduler.REFRESH_INTERVAL)

    verify(failing).set(any(), any(), refresh())
  }
}
