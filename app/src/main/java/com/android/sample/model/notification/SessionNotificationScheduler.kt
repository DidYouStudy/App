// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences

/**
 * Arranges for the notifications of personal events to be shown at the right time.
 *
 * ViewModels call this whenever an event changes; how the notifications are delivered (for example
 * with the Android alarm service) is up to the implementation. What is due and when is decided by
 * [SessionNotificationCalculator].
 */
interface SessionNotificationScheduler {
  /**
   * Makes the notifications of [event] match [event] and [preferences] exactly.
   *
   * Notifications scheduled earlier for the same event ID are replaced, so calling this after an
   * event was edited needs no separate cancellation.
   */
  fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences)

  /**
   * Removes every notification scheduled for the event with ID [eventId]; unknown IDs are ignored.
   */
  fun cancelForEvent(eventId: String)
}

/** A [SessionNotificationScheduler] that does nothing: used until a real one is installed. */
object NoOpSessionNotificationScheduler : SessionNotificationScheduler {
  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) = Unit

  override fun cancelForEvent(eventId: String) = Unit
}

/**
 * Supplies the application's shared [SessionNotificationScheduler].
 *
 * ViewModels read it at call time, so a scheduler installed after they were created is still used.
 * Until one is installed, which includes every unit test that does not set one, scheduling does
 * nothing.
 */
object SessionNotificationSchedulerProvider {
  private var instance: SessionNotificationScheduler? = null

  /** Returns the installed scheduler, or [NoOpSessionNotificationScheduler] if there is none. */
  @Synchronized
  fun getScheduler(): SessionNotificationScheduler = instance ?: NoOpSessionNotificationScheduler

  /**
   * Installs [scheduler] as the shared one. Passing null goes back to doing nothing, which tests
   * use to clean up.
   */
  @Synchronized
  fun setScheduler(scheduler: SessionNotificationScheduler?) {
    instance = scheduler
  }
}
