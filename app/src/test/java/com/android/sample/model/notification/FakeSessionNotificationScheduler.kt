// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import java.time.Duration

/** A [SessionNotificationScheduler] for tests that records its calls. */
class FakeSessionNotificationScheduler : SessionNotificationScheduler {
  /** One [scheduleForEvent] call. */
  data class Scheduled(val event: PersonalEvent, val preferences: UserPreferences)

  /** Every [scheduleForEvent] call so far, oldest first. */
  val scheduled = mutableListOf<Scheduled>()

  /** The event ID of every [cancelForEvent] call so far, oldest first. */
  val cancelledEventIds = mutableListOf<String>()

  /** One [rescheduleAll] call. */
  data class Rescheduled(val events: List<PersonalEvent>, val preferences: UserPreferences)

  /** Every [rescheduleAll] call so far, oldest first. */
  val rescheduled = mutableListOf<Rescheduled>()

  /** How many times [cancelAll] was called. */
  var cancelAllCount = 0
    private set

  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) {
    scheduled.add(Scheduled(event, preferences))
  }

  override fun cancelForEvent(eventId: String) {
    cancelledEventIds.add(eventId)
  }

  override fun rescheduleAll(events: List<PersonalEvent>, preferences: UserPreferences) {
    rescheduled.add(Rescheduled(events, preferences))
  }

  override fun cancelAll() {
    cancelAllCount++
  }

  /** The delay of every [scheduleRefresh] call so far, oldest first. */
  val refreshDelays = mutableListOf<Duration>()

  override fun scheduleRefresh(delay: Duration) {
    refreshDelays.add(delay)
  }
}
