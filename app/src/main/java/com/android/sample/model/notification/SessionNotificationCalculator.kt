// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.StudyRingCalculator.computeSchedule
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** The moment of a study session a notification reminds the user about. */
enum class NotificationKind {
  /** The event is about to start. */
  START_SOON,
  /** A suggested break starts. */
  BREAK_START,
  /** A suggested break is over. */
  BREAK_END,
  /** The planned end of the event. */
  SESSION_END,
}

/**
 * One notification to show, independent of how the platform delivers it.
 *
 * @property kind which moment of the session it is about.
 * @property at when it is due.
 */
data class ScheduledNotification(
    val kind: NotificationKind,
    val at: Instant,
)

/**
 * Computes when the user is notified about a personal event, without touching Android. Breaks
 * follow the dashboard ring's schedule ([computeSchedule]).
 */
object SessionNotificationCalculator {
  /**
   * Returns the notifications of [event] due after the time of [clock] and at most [horizon] later,
   * earliest first.
   *
   * A break reaching the event's end has no [NotificationKind.BREAK_END], as
   * [NotificationKind.SESSION_END] is due then. A break frequency or length of zero or less means
   * no breaks.
   *
   * @param startLead how long before the start [NotificationKind.START_SOON] is due; a negative
   *   value counts as zero.
   * @param horizon how far ahead of the time of [clock] notifications are kept; one due exactly at
   *   the limit is kept.
   */
  fun compute(
      event: PersonalEvent,
      preferences: UserPreferences,
      clock: Clock,
      startLead: Duration,
      horizon: Duration,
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
    val limit = now.plus(horizon)
    return all.filter { it.at.isAfter(now) && !it.at.isAfter(limit) }
  }

  /** Lists the break start and end notifications of a session, in time order. */
  private fun breakNotifications(
      start: Instant,
      end: Instant,
      preferences: UserPreferences,
  ): List<ScheduledNotification> =
      computeSchedule(
              start,
              end,
              Duration.ofMinutes(preferences.breakFrequencyMinutes.toLong()),
              Duration.ofMinutes(preferences.breakLengthMinutes.toLong()),
          )
          .filter { it.mode == RingMode.BREAK }
          .flatMap { pause ->
            listOfNotNull(
                ScheduledNotification(NotificationKind.BREAK_START, pause.start),
                // The schedule cuts a break off at the session end, where SESSION_END is due.
                ScheduledNotification(NotificationKind.BREAK_END, pause.end).takeIf {
                  pause.end.isBefore(end)
                },
            )
          }
}
