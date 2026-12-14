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

  /** Cancels every scheduled notification, the next refresh, and the notifications shown. */
  fun cancelAll()

  /**
   * Asks for a resync in about [delay], replacing the one asked before, so that events entering the
   * horizon get their notifications.
   */
  fun scheduleRefresh(delay: Duration)

  companion object {
    /** How far ahead notifications are scheduled. */
    val HORIZON: Duration = Duration.ofHours(48)

    /** How long after a successful resync the next one is asked for. */
    val REFRESH_INTERVAL: Duration = Duration.ofHours(24)

    /** How long after a failed resync the next one is asked for. */
    val RETRY_INTERVAL: Duration = Duration.ofMinutes(15)
  }
}

/** A [SessionNotificationScheduler] that does nothing: used until a real one is installed. */
object NoOpSessionNotificationScheduler : SessionNotificationScheduler {
  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) = Unit

  override fun cancelForEvent(eventId: String) = Unit

  override fun rescheduleAll(events: List<PersonalEvent>, preferences: UserPreferences) = Unit

  override fun cancelAll() = Unit

  override fun scheduleRefresh(delay: Duration) = Unit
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
