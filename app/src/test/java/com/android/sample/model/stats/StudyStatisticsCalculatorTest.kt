// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.stats

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.event.SubjectCatalogFirestoreMapper
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.subject.SubjectDecision
import com.android.sample.model.subject.SubjectDecisions
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests the pure statistics calculation (#76). Row IDs refer to the scenario table of the plan.
 *
 * Unless stated otherwise: zone Europe/Zurich, breaks of 10 minutes every 45 minutes, and the week
 * of Monday 2026-11-23, observed after it ended.
 */
class StudyStatisticsCalculatorTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val week = LocalDate.of(2026, 11, 23)
  private val afterWeek = at("2026-11-30T12:00")
  private val preferences = UserPreferences(breakLengthMinutes = 10, breakFrequencyMinutes = 45)

  // The example week of the explainer: two Analysis sessions and one Physics session.
  private val analysisCourse =
      event("a", "Analysis", EventType.COURSE, "2026-11-23T09:00", "2026-11-23T10:00")
  private val analysisStudy =
      event("b", "Analysis", EventType.STUDY_SESSION, "2026-11-25T14:00", "2026-11-25T14:30")
  private val physicsLab =
      event("c", "Physics", EventType.LAB, "2026-11-26T10:00", "2026-11-26T11:00")
  private val exampleLogs =
      listOf(
          log(analysisCourse, "2026-11-23T09:00" to "2026-11-23T09:40"),
          log(
              physicsLab,
              "2026-11-26T10:00" to "2026-11-26T10:30",
              "2026-11-26T10:35" to "2026-11-26T11:00",
          ),
      )

  private val analysisCourseStat =
      SessionFocusStat(
          eventId = "a",
          subject = "Analysis",
          eventType = EventType.COURSE,
          startsAt = at("2026-11-23T09:00"),
          planned = Duration.ofMinutes(60),
          idealFocus = Duration.ofMinutes(50),
          actualFocus = Duration.ofMinutes(40),
          focusScorePercent = 80,
      )
  private val analysisStudyStat =
      SessionFocusStat(
          eventId = "b",
          subject = "Analysis",
          eventType = EventType.STUDY_SESSION,
          startsAt = at("2026-11-25T14:00"),
          planned = Duration.ofMinutes(30),
          idealFocus = Duration.ofMinutes(30),
          actualFocus = Duration.ZERO,
          focusScorePercent = 0,
      )
  private val physicsLabStat =
      SessionFocusStat(
          eventId = "c",
          subject = "Physics",
          eventType = EventType.LAB,
          startsAt = at("2026-11-26T10:00"),
          planned = Duration.ofMinutes(60),
          idealFocus = Duration.ofMinutes(50),
          actualFocus = Duration.ofMinutes(55),
          focusScorePercent = 100,
      )

  // ---------- Slice 1: happy path ----------

  /** W1: a week runs from Monday 00:00 to the next Monday 00:00 in the given zone. */
  @Test
  fun weekRangeRunsFromMondayMidnightToNextMondayMidnight() {
    val range = StudyStatisticsCalculator.weekRange(LocalDate.of(2026, 11, 25), zone)

    assertEquals(StatsRange(at("2026-11-23T00:00"), at("2026-11-30T00:00")), range)
  }

  /** S1: a tracked 60 minute course with 40 minutes of focus scores 40 / (60 - 10) = 80%. */
  @Test
  fun sessionStatsScoresActualFocusAgainstPlannedMinusBreaks() {
    val input = input(listOf(analysisCourse), exampleLogs.take(1))

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf(analysisCourseStat), stats)
  }

  /** W3: the example week sums and averages its three counted sessions. */
  @Test
  fun weeklyStatsSummarisesTheCountedSessionsOfAPastWeek() {
    val input = input(listOf(analysisCourse, analysisStudy, physicsLab), exampleLogs)

    val stats = StudyStatisticsCalculator.weeklyStats(input, week, afterWeek, zone)

    assertEquals(
        WeeklyStats(
            // 95 minutes over the 7 days of a past week.
            averageDailyStudyTime = Duration.ofSeconds(814, 285_714_285),
            totalSessions = 3,
            // 95 minutes over 3 sessions = 31 min 40 s.
            averageFocusDuration = Duration.ofSeconds(1_900),
            // (80 + 0 + 100) / 3.
            averageFocusScorePercent = 60,
            plannedTotal = Duration.ofMinutes(150),
            actualFocusTotal = Duration.ofMinutes(95),
        ),
        stats,
    )
  }

  /** U1: each tracked subject gets a summary of its own sessions of the week. */
  @Test
  fun subjectSummariesGroupTheWeeksSessionsByTrackedSubject() {
    val input = input(listOf(analysisCourse, analysisStudy, physicsLab), exampleLogs)

    val summaries = StudyStatisticsCalculator.subjectSummaries(input, week, afterWeek, zone)

    assertEquals(
        listOf(
            SubjectStatsSummary(
                subject = "Analysis",
                averageFocusDuration = Duration.ofMinutes(20),
                averageFocusScorePercent = 40,
                sessionCount = 2,
                weeklySessions = listOf(analysisCourseStat, analysisStudyStat),
            ),
            SubjectStatsSummary(
                subject = "Physics",
                averageFocusDuration = Duration.ofMinutes(55),
                averageFocusScorePercent = 100,
                sessionCount = 1,
                weeklySessions = listOf(physicsLabStat),
            ),
        ),
        summaries,
    )
  }

  // ---------- Helpers ----------

  // The week of Monday 2026-11-23, written out so tests do not depend on weekRange.
  private fun weekRange(): StatsRange = StatsRange(at("2026-11-23T00:00"), at("2026-11-30T00:00"))

  private fun input(
      events: List<PersonalEvent>,
      logs: List<StudyLog> = emptyList(),
      decisions: SubjectDecisions = tracked("Analysis", "Physics"),
      prefs: UserPreferences = preferences,
  ): StatsInput =
      StatsInput(
          events = events,
          logsByEventId = logs.associateBy { it.eventId },
          subjectDecisions = decisions,
          preferences = prefs,
      )

  // Decisions where every subject in [subjects] is tracked.
  private fun tracked(vararg subjects: String): SubjectDecisions =
      SubjectDecisions(
          subjects.associate { SubjectCatalogFirestoreMapper.key(it) to SubjectDecision(it, true) }
      )

  private fun event(
      id: String,
      subject: String?,
      type: EventType,
      start: String,
      end: String,
  ): PersonalEvent =
      PersonalEvent(
          id = id,
          ownerId = "owner",
          details =
              EventDetails(type = type, subject = subject, startsAt = at(start), endsAt = at(end)),
          createdAt = Instant.EPOCH,
      )

  // A log of [event] with closed intervals given as local start/end pairs.
  private fun log(event: PersonalEvent, vararg intervals: Pair<String, String>): StudyLog =
      StudyLog(
          eventId = event.id,
          eventType = event.details.type,
          subject = event.details.subject,
          plannedStart = event.details.startsAt,
          plannedEnd = event.details.endsAt,
          intervals = intervals.map { (start, end) -> StudyInterval(at(start), at(end)) },
      )

  private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()
}
