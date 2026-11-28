// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Computes study statistics on the fly from a [StatsInput] (wiki decisions D7, D8, D12).
 *
 * Pure and deterministic: the current instant and the time zone are always passed in.
 */
object StudyStatisticsCalculator {

  /** Returns the week containing [date], from Monday 00:00 to the next Monday 00:00 in [zoneId]. */
  fun weekRange(date: LocalDate, zoneId: ZoneId): StatsRange = TODO("#76")

  /**
   * Returns the counted sessions of [range], ordered by start and then by event ID.
   *
   * A session is counted when its subject is tracked, its type is in
   * [StatsInput.trackedEventTypes], it starts in [range] and it ended at or before [now].
   */
  fun sessionStats(input: StatsInput, range: StatsRange, now: Instant): List<SessionFocusStat> =
      TODO("#76")

  /** Returns the statistics of the week containing [week], as seen at [now]. */
  fun weeklyStats(input: StatsInput, week: LocalDate, now: Instant, zoneId: ZoneId): WeeklyStats =
      TODO("#76")

  /**
   * Returns one summary per tracked subject for the week containing [week], including subjects
   * without sessions, in the order of
   * [com.android.sample.model.subject.SubjectDecisions.trackedSubjects].
   */
  fun subjectSummaries(
      input: StatsInput,
      week: LocalDate,
      now: Instant,
      zoneId: ZoneId,
  ): List<SubjectStatsSummary> = TODO("#76")
}
