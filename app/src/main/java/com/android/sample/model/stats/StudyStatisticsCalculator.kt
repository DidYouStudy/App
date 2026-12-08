// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.model.stats

import com.android.sample.model.event.SubjectCatalogFirestoreMapper
import com.android.sample.model.session.StudyRingCalculator
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Computes study statistics on the fly from a [StatsInput] (wiki decisions D7, D8, D12).
 *
 * Pure and deterministic: the current instant and the time zone are always passed in.
 *
 * How to use it (#75 dashboard cards, #372 Subject Detail rings):
 * 1. Build a [StatsInput] from the student's personal events, their study logs, the subject
 *    decisions and the preferences. `logsByEventId` must hold the log of **every** event passed in:
 *    `observeLogs(from, to)` filters on the log's saved `plannedStart`, so fetch the log of an
 *    event moved to another week with `observeLog`. Once #430 merges, pass
 *    `prefs.trackedEventTypes`; until then the default applies.
 * 2. Call [weeklyStats] for the week's averages (dashboard cards) or [subjectSummaries] for one
 *    summary per tracked subject (subject cards and weekly rings). Any date of the week works.
 * 3. Nothing is stored: compute again whenever an input changes.
 */
object StudyStatisticsCalculator {

  /** Returns the week containing [date], from Monday 00:00 to the next Monday 00:00 in [zoneId]. */
  fun weekRange(date: LocalDate, zoneId: ZoneId): StatsRange {
    val monday = mondayOf(date)
    return StatsRange(
        start = monday.atStartOfDay(zoneId).toInstant(),
        end = monday.plusWeeks(1).atStartOfDay(zoneId).toInstant(),
    )
  }

  /**
   * Returns the counted sessions of [range], ordered by start and then by event ID.
   *
   * A session is counted when its subject is tracked, its type is in
   * [StatsInput.trackedEventTypes], it starts in [range] and it ended at or before [now]. A session
   * belongs to the range it starts in, even if it ends after the range (Sunday 23:00 to Monday
   * 01:00 counts in the earlier week).
   */
  fun sessionStats(input: StatsInput, range: StatsRange, now: Instant): List<SessionFocusStat> {
    val breakFrequency = Duration.ofMinutes(input.preferences.breakFrequencyMinutes.toLong())
    val breakLength = Duration.ofMinutes(input.preferences.breakLengthMinutes.toLong())
    return input.events
        .mapNotNull { event ->
          val details = event.details
          val subject = details.subject ?: return@mapNotNull null
          if (
              details.startsAt < range.start ||
                  details.startsAt >= range.end ||
                  details.endsAt > now ||
                  details.type !in input.trackedEventTypes ||
                  !input.subjectDecisions.isTracked(subject)
          ) {
            return@mapNotNull null
          }

          val planned = Duration.between(details.startsAt, details.endsAt)
          val (effectiveBreakFrequency, effectiveBreakLength) =
              StudyRingCalculator.breakSettingsFor(details.type, breakFrequency, breakLength)
          val breakTime =
              StudyRingCalculator.suggestedBreakTime(
                  planned,
                  effectiveBreakFrequency,
                  effectiveBreakLength,
              )
          val idealFocus = planned.minus(breakTime)
          val intervals = input.logsByEventId[event.id]?.intervals.orEmpty()
          val actualFocus =
              intervals.fold(Duration.ZERO) { total, interval ->
                val end = interval.endedAt
                if (end == null) total else total.plus(Duration.between(interval.startedAt, end))
              }
          SessionFocusStat(
              eventId = event.id,
              subject = subject,
              eventType = details.type,
              startsAt = details.startsAt,
              planned = planned,
              idealFocus = idealFocus,
              actualFocus = actualFocus,
              focusScorePercent = focusScorePercent(actualFocus, idealFocus),
          )
        }
        .sortedWith(compareBy<SessionFocusStat> { it.startsAt }.thenBy { it.eventId })
  }

  /** Returns weekly statistics as seen at [now]. [week] may be any date in that week. */
  fun weeklyStats(input: StatsInput, week: LocalDate, now: Instant, zoneId: ZoneId): WeeklyStats {
    val range = weekRange(week, zoneId)
    val sessions = sessionStats(input, range, now)
    val actualTotal = sessions.actualFocusTotal()
    val averageDailyStudyTime =
        if (sessions.isEmpty()) null
        else {
          val elapsedDays =
              if (now >= range.end) 7L
              else {
                val today = now.atZone(zoneId).toLocalDate()
                val daysSinceMonday = ChronoUnit.DAYS.between(mondayOf(week), today)
                (daysSinceMonday + 1).coerceIn(1L, 7L)
              }
          actualTotal.dividedBy(elapsedDays)
        }
    return WeeklyStats(
        averageDailyStudyTime = averageDailyStudyTime,
        totalSessions = sessions.size,
        averageFocusDuration = averageFocusDuration(actualTotal, sessions.size),
        averageFocusScorePercent = sessions.averageFocusScorePercent(),
        plannedTotal =
            sessions.fold(Duration.ZERO) { total, session -> total.plus(session.planned) },
        actualFocusTotal = actualTotal,
    )
  }

  /**
   * Returns one summary per tracked subject for the week containing [week], including subjects
   * without sessions, in the order of
   * [com.android.sample.model.subject.SubjectDecisions.trackedSubjects]. [week] may be any date in
   * that week.
   */
  fun subjectSummaries(
      input: StatsInput,
      week: LocalDate,
      now: Instant,
      zoneId: ZoneId,
  ): List<SubjectStatsSummary> {
    val sessionsBySubject =
        sessionStats(input, weekRange(week, zoneId), now).groupBy {
          SubjectCatalogFirestoreMapper.key(it.subject)
        }
    return input.subjectDecisions.trackedSubjects.map { subject ->
      val sessions = sessionsBySubject[SubjectCatalogFirestoreMapper.key(subject)].orEmpty()
      SubjectStatsSummary(
          subject = subject,
          averageFocusDuration = averageFocusDuration(sessions.actualFocusTotal(), sessions.size),
          averageFocusScorePercent = sessions.averageFocusScorePercent(),
          sessionCount = sessions.size,
          weeklySessions = sessions,
      )
    }
  }

  /** Returns the calendar date of the Monday starting [date]'s week. */
  private fun mondayOf(date: LocalDate): LocalDate =
      date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

  /** Floors the exact percentage after capping it at 100. */
  private fun focusScorePercent(actual: Duration, ideal: Duration): Int {
    if (actual >= ideal) return 100
    // Both durations are bounded by the maximum event length (24 hours).
    return (actual.toNanos() * 100 / ideal.toNanos()).toInt()
  }

  /** Sums the sessions' focus durations at full precision. */
  private fun List<SessionFocusStat>.actualFocusTotal(): Duration =
      fold(Duration.ZERO) { total, session -> total.plus(session.actualFocus) }

  /** Returns the mean focus duration, or null for an empty set of sessions. */
  private fun averageFocusDuration(total: Duration, count: Int): Duration? =
      if (count == 0) null else total.dividedBy(count.toLong())

  /** Returns the mean session score rounded half up, or null for an empty set of sessions. */
  private fun List<SessionFocusStat>.averageFocusScorePercent(): Int? {
    if (isEmpty()) return null
    val total = sumOf { it.focusScorePercent.toLong() }
    return ((total + size / 2) / size).toInt()
  }
}
