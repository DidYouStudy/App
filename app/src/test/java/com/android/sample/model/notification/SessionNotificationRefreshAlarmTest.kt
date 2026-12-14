// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/** Tests how the refresh alarm is set and cancelled, on the Robolectric alarm service. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationRefreshAlarmTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val refresh = SessionNotificationRefreshAlarm(context, FakeAlarmReceiver::class.java)
  private val at = Instant.parse("2026-10-29T12:00:00Z")

  /** Returns the alarms the alarm service holds. */
  private fun scheduled() = shadowOf(alarmManager).scheduledAlarms

  /** Setting it schedules one inexact wake-up alarm, which fires the refresh action. */
  @Test
  fun setSchedulesOneInexactAlarmWithTheRefreshAction() {
    refresh.set(at)

    val alarm = scheduled().single()
    assertEquals(at.toEpochMilli(), alarm.triggerAtMs)
    assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
    assertEquals(ShadowAlarmManager.WINDOW_HEURISTIC, alarm.windowLengthMs)
    val intent = shadowOf(alarm.operation).savedIntent
    assertEquals(SessionNotificationRefreshAlarm.ACTION_REFRESH, intent.action)
    assertEquals(FakeAlarmReceiver::class.java.name, intent.component?.className)
  }

  /** Setting it again replaces the earlier alarm. */
  @Test
  fun setAgainReplacesTheAlarm() {
    refresh.set(at)
    val later = at.plusSeconds(3600)

    refresh.set(later)

    assertEquals(later.toEpochMilli(), scheduled().single().triggerAtMs)
  }

  /** Cancelling removes the alarm. */
  @Test
  fun cancelRemovesTheAlarm() {
    refresh.set(at)

    refresh.cancel()

    assertTrue(scheduled().isEmpty())
  }
}
