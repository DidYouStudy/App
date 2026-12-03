// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Tests the shared scheduler holder and the do-nothing default. */
class SessionNotificationSchedulerProviderTest {
  private val event =
      PersonalEvent(
          id = "event-1",
          ownerId = "alice",
          details =
              EventDetails(
                  EventType.STUDY_SESSION,
                  "Math",
                  Instant.parse("2026-10-28T13:00:00Z"),
                  Instant.parse("2026-10-28T14:00:00Z"),
              ),
          createdAt = Instant.EPOCH,
      )

  @After
  fun tearDown() {
    SessionNotificationSchedulerProvider.setScheduler(null)
  }

  /** Without an installed scheduler the provider hands out the do-nothing one. */
  @Test
  fun defaultsToNoOp() {
    assertSame(
        NoOpSessionNotificationScheduler,
        SessionNotificationSchedulerProvider.getScheduler(),
    )
  }

  /** The do-nothing scheduler accepts every call without failing. */
  @Test
  fun noOpAcceptsCalls() {
    val scheduler = SessionNotificationSchedulerProvider.getScheduler()
    scheduler.scheduleForEvent(event, UserPreferences(userId = "alice"))
    scheduler.cancelForEvent(event.id)
    scheduler.cancelForEvent("unknown")
  }

  /** An installed scheduler is returned, and calls made through the provider reach it. */
  @Test
  fun installedSchedulerReceivesCalls() {
    val fake = FakeSessionNotificationScheduler()
    val preferences = UserPreferences(userId = "alice", breakFrequencyMinutes = 30)
    SessionNotificationSchedulerProvider.setScheduler(fake)

    val scheduler = SessionNotificationSchedulerProvider.getScheduler()
    scheduler.scheduleForEvent(event, preferences)
    scheduler.cancelForEvent(event.id)

    assertSame(fake, scheduler)
    assertEquals(
        listOf(FakeSessionNotificationScheduler.Scheduled(event, preferences)),
        fake.scheduled,
    )
    assertEquals(listOf("event-1"), fake.cancelledEventIds)
  }

  /** Passing null removes the installed scheduler and restores the default. */
  @Test
  fun settingNullRestoresNoOp() {
    SessionNotificationSchedulerProvider.setScheduler(FakeSessionNotificationScheduler())
    SessionNotificationSchedulerProvider.setScheduler(null)

    assertSame(
        NoOpSessionNotificationScheduler,
        SessionNotificationSchedulerProvider.getScheduler(),
    )
  }
}
