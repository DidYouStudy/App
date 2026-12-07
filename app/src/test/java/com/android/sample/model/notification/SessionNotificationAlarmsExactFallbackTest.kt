// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.event.EventType
import java.time.Instant
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests the fallback of [SessionNotificationAlarms] on Android 12 (API 32), where the user can
 * revoke the permission to set exact alarms and the alarm service then refuses them.
 *
 * The Robolectric alarm service never refuses, so a mock alarm service stands in for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class SessionNotificationAlarmsExactFallbackTest {
  private val alarmManager: AlarmManager = mock()
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")
  private val payload =
      SessionNotificationPayload(
          eventId = "event-1",
          subject = "Algebra",
          type = EventType.EXERCISE_SESSION,
          startsAt = startsAt,
          pending =
              listOf(
                  ScheduledNotification(NotificationKind.START_SOON, startsAt.minusSeconds(600))
              ),
      )

  /** A context whose alarm service is [alarmManager]; the rest is the Robolectric system. */
  private val context: Context =
      object : ContextWrapper(ApplicationProvider.getApplicationContext<Application>()) {
        override fun getSystemService(name: String): Any? =
            if (name == Context.ALARM_SERVICE) alarmManager else super.getSystemService(name)

        override fun getApplicationContext(): Context = this
      }

  /** When the exact alarm is refused, an inexact one is set for the same time instead. */
  @Test
  fun refusedExactAlarmFallsBackToAnInexactOne() {
    val triggerAt = payload.next.at.toEpochMilli()
    whenever(alarmManager.setExactAndAllowWhileIdle(any(), any(), any<PendingIntent>()))
        .thenThrow(SecurityException("Exact alarms are not allowed"))

    SessionNotificationAlarms(context, FakeAlarmReceiver::class.java).set(payload)

    verify(alarmManager)
        .setAndAllowWhileIdle(eq(AlarmManager.RTC_WAKEUP), eq(triggerAt), any<PendingIntent>())
  }

  /** When the exact alarm is allowed, it is the one used, with no fallback on top of it. */
  @Test
  fun allowedExactAlarmIsNotFollowedByAnInexactOne() {
    val triggerAt = payload.next.at.toEpochMilli()

    SessionNotificationAlarms(context, FakeAlarmReceiver::class.java).set(payload)

    verify(alarmManager)
        .setExactAndAllowWhileIdle(
            eq(AlarmManager.RTC_WAKEUP),
            eq(triggerAt),
            any<PendingIntent>(),
        )
    verify(alarmManager, never()).setAndAllowWhileIdle(any(), any(), any<PendingIntent>())
  }
}
