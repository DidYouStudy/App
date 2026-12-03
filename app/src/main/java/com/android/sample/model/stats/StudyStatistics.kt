// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.stats

import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.subject.SubjectDecisions
import java.time.Duration
import java.time.Instant

/** Defaults used by the statistics until the user can choose them. */
object StatsDefaults {
  /**
   * Event types counted in statistics: every type except [EventType.EXAM] and [EventType.OTHER]
   * (wiki decision D1). Used until `UserPreferences.trackedEventTypes` exists (#430).
   */
  val TRACKED_EVENT_TYPES: Set<EventType> =
      EventType.entries.toSet() - EventType.EXAM - EventType.OTHER
}

/**
 * A half-open range of instants, from [start] inclusive to [end] exclusive.
 *
 * @property start first instant in the range.
 * @property end first instant after the range; must be after [start].
 */
data class StatsRange(val start: Instant, val end: Instant) {
  init {
    require(end.isAfter(start)) { "Range end must be after its start" }
  }
}

/**
 * Everything the statistics are computed from. Nothing is stored: callers load these values and
 * compute again whenever one of them changes.
 *
 * @property events the student's personal events. They decide which sessions exist; a session
 *   without a log still counts, as never started.
 * @property logsByEventId study logs keyed by [StudyLog.eventId]. It must hold the log of every
 *   event in [events] that has one; a missing entry means the session was never started. Logs whose
 *   event is not in [events] (for example a deleted event) are ignored.
 * @property subjectDecisions which subjects the student tracks.
 * @property preferences the student's break settings, used for the suggested break time.
 * @property trackedEventTypes event types counted in statistics. A [Collection] rather than a [Set]
 *   so callers can pass `UserPreferences.trackedEventTypes` (#430) directly: it is a `List` because
 *   Firestore's `toObject` cannot fill a `Set`.
 */
data class StatsInput(
    val events: List<PersonalEvent>,
    val logsByEventId: Map<String, StudyLog>,
    val subjectDecisions: SubjectDecisions,
    val preferences: UserPreferences,
    val trackedEventTypes: Collection<EventType> = StatsDefaults.TRACKED_EVENT_TYPES,
)

/**
 * Focus statistics of one counted session.
 *
 * @property eventId ID of the personal event.
 * @property subject the event's subject, as spelled on the event.
 * @property eventType the event's type, for example to colour its ring.
 * @property startsAt the event's planned start.
 * @property planned planned length of the event, from its start to its end.
 * @property idealFocus [planned] minus the suggested break time; the denominator of
 *   [focusScorePercent].
 * @property actualFocus total time of the closed study intervals of the event's log, or zero if it
 *   was never started.
 * @property focusScorePercent [actualFocus] divided by [idealFocus] as a percentage, rounded down
 *   and capped at 100.
 */
data class SessionFocusStat(
    val eventId: String,
    val subject: String,
    val eventType: EventType,
    val startsAt: Instant,
    val planned: Duration,
    val idealFocus: Duration,
    val actualFocus: Duration,
    val focusScorePercent: Int,
)

/**
 * Statistics of one Monday-to-Monday week. Every average is null exactly when [totalSessions] is
 * zero.
 *
 * @property averageDailyStudyTime [actualFocusTotal] divided by the days of the week that have
 *   started (1 to 7, or 7 for a past week).
 * @property totalSessions number of counted sessions.
 * @property averageFocusDuration mean [SessionFocusStat.actualFocus] of the counted sessions.
 * @property averageFocusScorePercent mean [SessionFocusStat.focusScorePercent], rounded half up,
 *   including sessions never started.
 * @property plannedTotal sum of [SessionFocusStat.planned].
 * @property actualFocusTotal sum of [SessionFocusStat.actualFocus].
 */
data class WeeklyStats(
    val averageDailyStudyTime: Duration?,
    val totalSessions: Int,
    val averageFocusDuration: Duration?,
    val averageFocusScorePercent: Int?,
    val plannedTotal: Duration,
    val actualFocusTotal: Duration,
)

/**
 * Statistics of one tracked subject over one week. Both averages are null exactly when
 * [sessionCount] is zero.
 *
 * @property subject the subject as spelled in the student's tracking decision.
 * @property averageFocusDuration mean [SessionFocusStat.actualFocus] of [weeklySessions].
 * @property averageFocusScorePercent mean [SessionFocusStat.focusScorePercent] of [weeklySessions],
 *   rounded half up.
 * @property sessionCount number of [weeklySessions].
 * @property weeklySessions the subject's counted sessions of the week, ordered by start.
 */
data class SubjectStatsSummary(
    val subject: String,
    val averageFocusDuration: Duration?,
    val averageFocusScorePercent: Int?,
    val sessionCount: Int,
    val weeklySessions: List<SessionFocusStat>,
)
