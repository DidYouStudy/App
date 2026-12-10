// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import java.time.Duration

/**
 * Shows the notifications of personal events at the right time. [SessionNotificationCalculator]
 * decides what is due; delivery is up to the implementation. Only notifications due within
 * [HORIZON] are scheduled.
 *
 * Implementations must never throw: the calls follow a successful save or delete, so they handle
 * their own failures.
 */
interface SessionNotificationScheduler {
  /** Schedules the notifications of [event], replacing any scheduled before for its ID. */
  fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences)

  /** Cancels the notifications of the event with ID [eventId]; unknown IDs are ignored. */
  fun cancelForEvent(eventId: String)

  /**
   * Replaces every scheduled notification with those of [events]: events scheduled before but not
   * in [events] lose theirs.
   */
  fun rescheduleAll(events: List<PersonalEvent>, preferences: UserPreferences)

  /** Cancels every scheduled notification and removes those already shown. */
  fun cancelAll()

  companion object {
    /** How far ahead notifications are scheduled. */
    val HORIZON: Duration = Duration.ofHours(48)
  }
}

/** A [SessionNotificationScheduler] that does nothing: used until a real one is installed. */
object NoOpSessionNotificationScheduler : SessionNotificationScheduler {
  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) = Unit

  override fun cancelForEvent(eventId: String) = Unit

  override fun rescheduleAll(events: List<PersonalEvent>, preferences: UserPreferences) = Unit

  override fun cancelAll() = Unit
}

/**
 * Supplies the application's shared [SessionNotificationScheduler], which does nothing until one is
 * installed.
 */
object SessionNotificationSchedulerProvider {
  private var instance: SessionNotificationScheduler? = null

  /** Returns the installed scheduler, or [NoOpSessionNotificationScheduler] if there is none. */
  @Synchronized
  fun getScheduler(): SessionNotificationScheduler = instance ?: NoOpSessionNotificationScheduler

  /** Installs [scheduler] as the shared one; null goes back to doing nothing. */
  @Synchronized
  fun setScheduler(scheduler: SessionNotificationScheduler?) {
    instance = scheduler
  }
}
