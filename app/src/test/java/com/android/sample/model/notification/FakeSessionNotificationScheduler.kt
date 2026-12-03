// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences

/**
 * A [SessionNotificationScheduler] for tests that records its calls instead of scheduling anything.
 *
 * Shared by the ViewModel tests that check when notifications are scheduled or cancelled.
 */
class FakeSessionNotificationScheduler : SessionNotificationScheduler {
  /** One [scheduleForEvent] call. */
  data class Scheduled(val event: PersonalEvent, val preferences: UserPreferences)

  /** Every [scheduleForEvent] call so far, oldest first. */
  val scheduled = mutableListOf<Scheduled>()

  /** The event ID of every [cancelForEvent] call so far, oldest first. */
  val cancelledEventIds = mutableListOf<String>()

  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) {
    scheduled.add(Scheduled(event, preferences))
  }

  override fun cancelForEvent(eventId: String) {
    cancelledEventIds.add(eventId)
  }
}
