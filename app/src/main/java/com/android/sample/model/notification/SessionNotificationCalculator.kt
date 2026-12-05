// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** The moment of a study session a notification reminds the user about. */
enum class NotificationKind {
  /** The event is about to start, a lead time chosen by the caller before it does. */
  START_SOON,
  /** A suggested break starts; taking it is never mandatory. */
  BREAK_START,
  /** A suggested break is over and study time resumes ("It's time to study again"). */
  BREAK_END,
  /** The planned end of the event: a reminder to end the session before it auto-closes. */
  SESSION_END,
}

/**
 * One notification to show at [at], independent of how the platform delivers it.
 *
 * @property kind which moment of the session this notification is about.
 * @property at exact time the notification is due.
 * @property index 1-based number of the break for [NotificationKind.BREAK_START] and
 *   [NotificationKind.BREAK_END] (both of the same break share it), 0 for the other kinds. Together
 *   with the event ID and [kind] it identifies a notification, so a scheduler can cancel or replace
 *   it.
 */
data class ScheduledNotification(
    val kind: NotificationKind,
    val at: Instant,
    val index: Int = 0,
)

/**
 * Computes when the user is notified about a personal event, without touching Android.
 *
 * Breaks follow the same schedule as the dashboard ring
 * ([com.android.sample.model.session.StudyRingCalculator]): a focus period of
 * `breakFrequencyMinutes`, then a break of `breakLengthMinutes`, repeating until the event ends.
 */
object SessionNotificationCalculator {
  /**
   * Returns the notifications still to show for [event], earliest first.
   *
   * - [NotificationKind.START_SOON] is due [startLead] before the event starts, or at its start
   *   when [startLead] is zero or negative. A reminder whose moment has already passed is left out,
   *   like any other past notification.
   * - Each suggested break gives a [NotificationKind.BREAK_START]. A break starting at or after the
   *   event's end is not announced, so a session of at most one focus period has no breaks.
   * - A break that would end at or after the event's end gets no [NotificationKind.BREAK_END]: the
   *   [NotificationKind.SESSION_END] reminder is due then anyway.
   * - [NotificationKind.SESSION_END] is due when the event ends.
   * - Notifications due at or before the time of [clock] are left out.
   *
   * A break frequency or length of zero or less means the user has no breaks, so no break
   * notifications are produced; unlike the ring this never throws, because scheduling runs while an
   * event is being saved.
   *
   * @param startLead how long before the event starts the start reminder is due. It has no default
   *   on purpose: the caller passes what the user chose, so no second value can drift from it.
   */
  fun compute(
      event: PersonalEvent,
      preferences: UserPreferences,
      clock: Clock,
      startLead: Duration,
  ): List<ScheduledNotification> {
    val start = event.details.startsAt
    val end = event.details.endsAt
    val all = buildList {
      val lead = startLead.coerceAtLeast(Duration.ZERO)
      add(ScheduledNotification(NotificationKind.START_SOON, start.minus(lead)))
      addAll(breakNotifications(start, end, preferences))
      add(ScheduledNotification(NotificationKind.SESSION_END, end))
    }
    val now = clock.instant()
    return all.filter { it.at.isAfter(now) }
  }

  /** Lists the break start and end notifications of a session, in time order. */
  private fun breakNotifications(
      start: Instant,
      end: Instant,
      preferences: UserPreferences,
  ): List<ScheduledNotification> {
    if (preferences.breakFrequencyMinutes <= 0 || preferences.breakLengthMinutes <= 0) {
      return emptyList()
    }
    val frequency = Duration.ofMinutes(preferences.breakFrequencyMinutes.toLong())
    val length = Duration.ofMinutes(preferences.breakLengthMinutes.toLong())

    val result = mutableListOf<ScheduledNotification>()
    var breakStart = start.plus(frequency)
    var index = 1
    // Events last at most 24 hours (EventDetails.MAX_DURATION), so this loop is short.
    while (breakStart.isBefore(end)) {
      result.add(ScheduledNotification(NotificationKind.BREAK_START, breakStart, index))
      val breakEnd = breakStart.plus(length)
      if (breakEnd.isBefore(end)) {
        result.add(ScheduledNotification(NotificationKind.BREAK_END, breakEnd, index))
      }
      breakStart = breakEnd.plus(frequency)
      index++
    }
    return result
  }
}
