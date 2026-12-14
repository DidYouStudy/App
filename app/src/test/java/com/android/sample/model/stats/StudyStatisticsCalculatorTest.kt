// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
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
          idealFocus = Duration.ofMinutes(45),
          actualFocus = Duration.ofMinutes(40),
          focusScorePercent = 88,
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

  /** S1: a tracked 60 minute course with 40 minutes of focus scores 40 / (60 - 15) = 88%. */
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
            // (88 + 0 + 100) / 3 = 62.67 -> 63.
            averageFocusScorePercent = 63,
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
                averageFocusScorePercent = 44,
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

  // ---------- Slice 2: who counts ----------

  /** S6: a session of an untracked subject is not counted. */
  @Test
  fun sessionStatsSkipsUntrackedSubjects() {
    val chemistry =
        event("x", "Chemistry", EventType.STUDY_SESSION, "2026-11-28T15:00", "2026-11-28T16:00")
    val input =
        input(
            listOf(analysisCourse, chemistry),
            exampleLogs.take(1),
            decisions(listOf("Analysis" to true, "Chemistry" to false)),
        )

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf(analysisCourseStat), stats)
  }

  /** S6: by default an EXAM or OTHER session is not counted, even for a tracked subject. */
  @Test
  fun sessionStatsSkipsExamAndOtherByDefault() {
    val exam = event("x", "Physics", EventType.EXAM, "2026-11-27T08:00", "2026-11-27T10:00")
    val other = event("y", "Physics", EventType.OTHER, "2026-11-27T11:00", "2026-11-27T12:00")
    val noSubject = event("z", null, EventType.OTHER, "2026-11-27T13:00", "2026-11-27T14:00")
    val input = input(listOf(analysisCourse, exam, other, noSubject), exampleLogs.take(1))

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf(analysisCourseStat), stats)
  }

  /** S6: the event types passed in replace the defaults. */
  @Test
  fun sessionStatsCountsOnlyTheGivenEventTypes() {
    val exam = event("x", "Physics", EventType.EXAM, "2026-11-27T08:00", "2026-11-27T09:00")
    val input =
        input(listOf(analysisCourse, exam), exampleLogs.take(1))
            .copy(trackedEventTypes = listOf(EventType.EXAM))

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf("x"), stats.map { it.eventId })
  }

  /** S7: with no tracked event type, nothing is counted. */
  @Test
  fun sessionStatsIsEmptyWithoutTrackedEventTypes() {
    val input =
        input(listOf(analysisCourse, physicsLab), exampleLogs).copy(trackedEventTypes = emptyList())

    assertEquals(
        emptyList<SessionFocusStat>(),
        StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek),
    )
  }

  /** S8: with no tracked subject, nothing is counted. */
  @Test
  fun sessionStatsIsEmptyWithoutTrackedSubjects() {
    val untracked = decisions(listOf("Analysis" to false, "Physics" to false))

    assertEquals(
        emptyList<SessionFocusStat>(),
        StudyStatisticsCalculator.sessionStats(
            input(listOf(analysisCourse, physicsLab), exampleLogs, untracked),
            weekRange(),
            afterWeek,
        ),
    )
    assertEquals(
        emptyList<SessionFocusStat>(),
        StudyStatisticsCalculator.sessionStats(
            input(listOf(analysisCourse), exampleLogs, SubjectDecisions()),
            weekRange(),
            afterWeek,
        ),
    )
  }

  /** S9: a log whose event was deleted adds no session. */
  @Test
  fun sessionStatsIgnoresLogsOfDeletedEvents() {
    val deleted = event("deleted", "Physics", EventType.LAB, "2026-11-24T10:00", "2026-11-24T11:00")
    val logs = exampleLogs.take(1) + log(deleted, "2026-11-24T10:00" to "2026-11-24T11:00")

    val stats =
        StudyStatisticsCalculator.sessionStats(
            input(listOf(analysisCourse), logs),
            weekRange(),
            afterWeek,
        )

    assertEquals(listOf(analysisCourseStat), stats)
  }

  /** S10: a session counts once it has ended, and not while it is still running. */
  @Test
  fun sessionStatsCountsSessionsEndedAtOrBeforeNow() {
    val input = input(listOf(analysisCourse), exampleLogs.take(1))

    assertEquals(
        emptyList<SessionFocusStat>(),
        StudyStatisticsCalculator.sessionStats(input, weekRange(), at("2026-11-23T09:59")),
    )
    assertEquals(
        listOf(analysisCourseStat),
        StudyStatisticsCalculator.sessionStats(input, weekRange(), at("2026-11-23T10:00")),
    )
  }

  /** S11: a session belongs to the range it starts in; the range end is excluded. */
  @Test
  fun sessionStatsSelectsSessionsByStartInAHalfOpenRange() {
    val atStart = event("start", "Physics", EventType.LAB, "2026-11-23T00:00", "2026-11-23T01:00")
    val crossingEnd =
        event("cross", "Physics", EventType.LAB, "2026-11-29T23:00", "2026-11-30T01:00")
    val atEnd = event("end", "Physics", EventType.LAB, "2026-11-30T00:00", "2026-11-30T01:00")
    val before = event("before", "Physics", EventType.LAB, "2026-11-22T23:00", "2026-11-23T00:30")
    val input = input(listOf(atStart, crossingEnd, atEnd, before))

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf("start", "cross"), stats.map { it.eventId })
  }

  /** S12: subjects match ignoring case and spaces; the session keeps the event's spelling. */
  @Test
  fun sessionStatsMatchesSubjectsIgnoringCase() {
    val lower = event("l", " analysis i ", EventType.COURSE, "2026-11-23T09:00", "2026-11-23T10:00")

    val stats =
        StudyStatisticsCalculator.sessionStats(
            input(listOf(lower), decisions = tracked("Analysis I")),
            weekRange(),
            afterWeek,
        )

    assertEquals(listOf(" analysis i "), stats.map { it.subject })
  }

  /** S14: sessions are ordered by start, then by event ID. */
  @Test
  fun sessionStatsOrdersByStartThenEventId() {
    val second = event("e2", "Physics", EventType.LAB, "2026-11-24T09:00", "2026-11-24T10:00")
    val first = event("e1", "Physics", EventType.LAB, "2026-11-24T09:00", "2026-11-24T10:00")
    val input = input(listOf(physicsLab, second, analysisStudy, first, analysisCourse))

    val stats = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek)

    assertEquals(listOf("a", "e1", "e2", "b", "c"), stats.map { it.eventId })
  }

  // ---------- Slice 2: score math ----------

  /** S2: a session never started has no focus and scores 0%. */
  @Test
  fun sessionStatsScoresUnstartedSessionsZero() {
    val stats =
        StudyStatisticsCalculator.sessionStats(input(listOf(analysisStudy)), weekRange(), afterWeek)

    assertEquals(listOf(analysisStudyStat), stats)
  }

  /** S3: more focus than the ideal (breaks skipped) is capped at 100%. */
  @Test
  fun sessionStatsCapsTheScoreAtOneHundred() {
    val logs = listOf(log(analysisCourse, "2026-11-23T09:00" to "2026-11-23T10:00"))

    val stats =
        StudyStatisticsCalculator.sessionStats(
            input(listOf(analysisCourse), logs),
            weekRange(),
            afterWeek,
        )

    assertEquals(Duration.ofMinutes(60), stats.single().actualFocus)
    assertEquals(100, stats.single().focusScorePercent)
  }

  /** S4: a session shorter than one focus period subtracts no break: 20 / 30 = 66%. */
  @Test
  fun sessionStatsSubtractsNoBreakFromShortSessions() {
    val logs = listOf(log(analysisStudy, "2026-11-25T14:00" to "2026-11-25T14:20"))

    val stat =
        StudyStatisticsCalculator.sessionStats(
                input(listOf(analysisStudy), logs),
                weekRange(),
                afterWeek,
            )
            .single()

    assertEquals(Duration.ofMinutes(30), stat.idealFocus)
    assertEquals(66, stat.focusScorePercent)
  }

  /** S5: the score is rounded down, so 44 min 59 s of 45 min is 99%, not 100%. */
  @Test
  fun sessionStatsRoundsTheScoreDown() {
    val logs = listOf(log(analysisCourse, "2026-11-23T09:00" to "2026-11-23T09:44:59"))

    val stat =
        StudyStatisticsCalculator.sessionStats(
                input(listOf(analysisCourse), logs),
                weekRange(),
                afterWeek,
            )
            .single()

    assertEquals(99, stat.focusScorePercent)
  }

  /** S5: an interval that was started but never stopped adds no focus. */
  @Test
  fun sessionStatsIgnoresOpenIntervals() {
    val withOpen =
        log(analysisCourse, "2026-11-23T09:00" to "2026-11-23T09:10").let {
          it.copy(intervals = it.intervals + StudyInterval(at("2026-11-23T09:20")))
        }

    val stat =
        StudyStatisticsCalculator.sessionStats(
                input(listOf(analysisCourse), listOf(withOpen)),
                weekRange(),
                afterWeek,
            )
            .single()

    assertEquals(Duration.ofMinutes(10), stat.actualFocus)
    assertEquals(22, stat.focusScorePercent)
  }

  /** S13: focus before the planned start or after the planned end still counts. */
  @Test
  fun sessionStatsCountsFocusOutsideThePlannedWindow() {
    val logs =
        listOf(
            log(
                analysisCourse,
                "2026-11-23T08:50" to "2026-11-23T09:10",
                "2026-11-23T10:30" to "2026-11-23T10:50",
            )
        )

    val stat =
        StudyStatisticsCalculator.sessionStats(
                input(listOf(analysisCourse), logs),
                weekRange(),
                afterWeek,
            )
            .single()

    assertEquals(Duration.ofMinutes(40), stat.actualFocus)
    assertEquals(88, stat.focusScorePercent)
  }

  /** S15: break settings of zero mean no breaks for non-course events: 40 / 60 = 66%. */
  @Test
  fun sessionStatsUsesNoBreaksForZeroBreakSettings() {
    val logs = listOf(log(physicsLab, "2026-11-26T10:00" to "2026-11-26T10:40"))
    val input =
        input(
            listOf(physicsLab),
            logs,
            prefs = UserPreferences(breakLengthMinutes = 10, breakFrequencyMinutes = 0),
        )

    val stat = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek).single()

    assertEquals(Duration.ofMinutes(60), stat.idealFocus)
    assertEquals(66, stat.focusScorePercent)
  }

  /** Courses always use 45-minute focus / 15-minute break regardless of user preferences. */
  @Test
  fun sessionStatsUsesFixedCourseScheduleRegardlessOfPreferences() {
    val input =
        input(
            listOf(analysisCourse),
            exampleLogs.take(1),
            prefs = UserPreferences(breakLengthMinutes = 5, breakFrequencyMinutes = 30),
        )

    val stat = StudyStatisticsCalculator.sessionStats(input, weekRange(), afterWeek).single()

    assertEquals(Duration.ofMinutes(45), stat.idealFocus)
    assertEquals(88, stat.focusScorePercent)
  }

  /** S16: focus is summed at full precision: 1499.5 s + 1500.5 s is the full 50 minutes. */
  @Test
  fun sessionStatsSumsFocusAtFullPrecision() {
    val logs =
        listOf(
            log(
                analysisCourse,
                "2026-11-23T09:00:00" to "2026-11-23T09:24:59.500",
                "2026-11-23T09:30:00" to "2026-11-23T09:55:00.500",
            )
        )

    val stat =
        StudyStatisticsCalculator.sessionStats(
                input(listOf(analysisCourse), logs),
                weekRange(),
                afterWeek,
            )
            .single()

    assertEquals(Duration.ofMinutes(50), stat.actualFocus)
    assertEquals(100, stat.focusScorePercent)
  }

  // ---------- Slice 2: weeks ----------

  /** W1: any day of the week, Monday to Sunday, gives the same week. */
  @Test
  fun weekRangeIsTheSameFromMondayToSunday() {
    val expected = StatsRange(at("2026-11-23T00:00"), at("2026-11-30T00:00"))

    assertEquals(expected, StudyStatisticsCalculator.weekRange(LocalDate.of(2026, 11, 23), zone))
    assertEquals(expected, StudyStatisticsCalculator.weekRange(LocalDate.of(2026, 11, 29), zone))
  }

  /** W2: weeks with a clock change start and end at local midnight (167 h and 169 h long). */
  @Test
  fun weekRangeFollowsLocalMidnightAcrossClockChanges() {
    val spring = StudyStatisticsCalculator.weekRange(LocalDate.of(2026, 3, 25), zone)
    val autumn = StudyStatisticsCalculator.weekRange(LocalDate.of(2026, 10, 21), zone)

    assertEquals(StatsRange(at("2026-03-23T00:00"), at("2026-03-30T00:00")), spring)
    assertEquals(Duration.ofHours(167), Duration.between(spring.start, spring.end))
    assertEquals(StatsRange(at("2026-10-19T00:00"), at("2026-10-26T00:00")), autumn)
    assertEquals(Duration.ofHours(169), Duration.between(autumn.start, autumn.end))
  }

  /** W4: during the week, the daily average divides by the days so far (Mon to Wed = 3). */
  @Test
  fun weeklyStatsDividesByTheDaysElapsedInTheCurrentWeek() {
    val longCourse =
        event("long", "Analysis", EventType.COURSE, "2026-11-23T09:00", "2026-11-23T12:00")
    val logs = listOf(log(longCourse, "2026-11-23T09:00" to "2026-11-23T12:00"))
    // analysisStudy (Wed 14:00) has not happened yet at Wed 10:00.
    val input = input(listOf(longCourse, analysisStudy), logs)

    val stats = StudyStatisticsCalculator.weeklyStats(input, week, at("2026-11-25T10:00"), zone)

    assertEquals(1, stats.totalSessions)
    assertEquals(Duration.ofHours(1), stats.averageDailyStudyTime)
  }

  /** W5: on Monday, the daily average divides by one day. */
  @Test
  fun weeklyStatsDividesByOneDayOnMonday() {
    val early = event("early", "Analysis", EventType.COURSE, "2026-11-23T06:00", "2026-11-23T07:00")
    val logs = listOf(log(early, "2026-11-23T06:00" to "2026-11-23T06:30"))

    val stats =
        StudyStatisticsCalculator.weeklyStats(
            input(listOf(early), logs),
            week,
            at("2026-11-23T08:00"),
            zone,
        )

    assertEquals(Duration.ofMinutes(30), stats.averageDailyStudyTime)
  }

  /** W6: a week without counted sessions has null averages and zero totals. */
  @Test
  fun weeklyStatsIsEmptyWithoutSessions() {
    val stats = StudyStatisticsCalculator.weeklyStats(input(emptyList()), week, afterWeek, zone)

    assertEquals(WeeklyStats(null, 0, null, null, Duration.ZERO, Duration.ZERO), stats)
  }

  /** W6: a week with only unstarted sessions has zero averages, not null. */
  @Test
  fun weeklyStatsAveragesUnstartedSessionsAsZero() {
    val stats =
        StudyStatisticsCalculator.weeklyStats(input(listOf(analysisStudy)), week, afterWeek, zone)

    assertEquals(
        WeeklyStats(
            averageDailyStudyTime = Duration.ZERO,
            totalSessions = 1,
            averageFocusDuration = Duration.ZERO,
            averageFocusScorePercent = 0,
            plannedTotal = Duration.ofMinutes(30),
            actualFocusTotal = Duration.ZERO,
        ),
        stats,
    )
  }

  /** W7: the average score is rounded to the nearest percent: 100, 0, 0 gives 33. */
  @Test
  fun weeklyStatsRoundsTheAverageScoreDownBelowHalf() {
    val logs = listOf(log(analysisCourse, "2026-11-23T09:00" to "2026-11-23T09:50"))
    val input = input(listOf(analysisCourse, analysisStudy, physicsLab), logs)

    val stats = StudyStatisticsCalculator.weeklyStats(input, week, afterWeek, zone)

    assertEquals(33, stats.averageFocusScorePercent)
  }

  /** W7: a half percent is rounded up: 1 and 2 give 2. */
  @Test
  fun weeklyStatsRoundsTheAverageScoreUpFromHalf() {
    val logs =
        listOf(
            // 30 s of 50 min = 1%; 60 s = 2%.
            log(analysisCourse, "2026-11-23T09:00:00" to "2026-11-23T09:00:30"),
            log(physicsLab, "2026-11-26T10:00" to "2026-11-26T10:01"),
        )
    val input = input(listOf(analysisCourse, physicsLab), logs)

    val stats = StudyStatisticsCalculator.weeklyStats(input, week, afterWeek, zone)

    assertEquals(2, stats.averageFocusScorePercent)
  }

  /** W8: a session starting Sunday 23:30 belongs to its week; Monday 00:30 to the next one. */
  @Test
  fun weeklyStatsSplitsWeeksAtMondayMidnight() {
    val sunday = event("sun", "Physics", EventType.LAB, "2026-11-29T23:30", "2026-11-30T00:15")
    val monday = event("mon", "Physics", EventType.LAB, "2026-11-30T00:30", "2026-11-30T01:00")
    val input = input(listOf(sunday, monday))

    val stats = StudyStatisticsCalculator.weeklyStats(input, week, afterWeek, zone)

    assertEquals(1, stats.totalSessions)
    assertEquals(Duration.ofMinutes(45), stats.plannedTotal)
  }

  /** W9: on clock-change nights, planned time is real elapsed time. */
  @Test
  fun weeklyStatsMeasuresPlannedTimeAcrossClockChanges() {
    val spring = event("s", "Physics", EventType.LAB, "2026-03-29T01:30", "2026-03-29T03:30")
    val autumn = event("f", "Physics", EventType.LAB, "2026-10-25T01:30", "2026-10-25T03:30")

    val springStats =
        StudyStatisticsCalculator.weeklyStats(
            input(listOf(spring)),
            LocalDate.of(2026, 3, 25),
            at("2026-04-01T12:00"),
            zone,
        )
    val autumnStats =
        StudyStatisticsCalculator.weeklyStats(
            input(listOf(autumn)),
            LocalDate.of(2026, 10, 21),
            at("2026-11-01T12:00"),
            zone,
        )

    assertEquals(1, springStats.totalSessions)
    assertEquals(Duration.ofHours(1), springStats.plannedTotal)
    assertEquals(1, autumnStats.totalSessions)
    assertEquals(Duration.ofHours(3), autumnStats.plannedTotal)
  }

  // ---------- Slice 2: per-subject summaries ----------

  /** U2: a tracked subject without sessions this week still gets an empty summary. */
  @Test
  fun subjectSummariesIncludeTrackedSubjectsWithoutSessions() {
    val input =
        input(
            listOf(analysisCourse, physicsLab),
            exampleLogs,
            tracked("Analysis", "Linear Algebra", "Physics"),
        )

    val summaries = StudyStatisticsCalculator.subjectSummaries(input, week, afterWeek, zone)

    assertEquals(listOf("Analysis", "Linear Algebra", "Physics"), summaries.map { it.subject })
    assertEquals(SubjectStatsSummary("Linear Algebra", null, null, 0, emptyList()), summaries[1])
  }

  /** U3: an untracked subject gets no summary, even with sessions. */
  @Test
  fun subjectSummariesSkipUntrackedSubjects() {
    val chemistry =
        event("x", "Chemistry", EventType.STUDY_SESSION, "2026-11-28T15:00", "2026-11-28T16:00")
    val input =
        input(
            listOf(analysisCourse, chemistry),
            decisions = decisions(listOf("Analysis" to true, "Chemistry" to false)),
        )

    val summaries = StudyStatisticsCalculator.subjectSummaries(input, week, afterWeek, zone)

    assertEquals(listOf("Analysis"), summaries.map { it.subject })
  }

  /** U4: sessions are grouped ignoring case and spaces, under the decision's spelling. */
  @Test
  fun subjectSummariesUseTheDecisionSpelling() {
    val lower = event("l", " analysis i ", EventType.COURSE, "2026-11-23T09:00", "2026-11-23T10:00")

    val summary =
        StudyStatisticsCalculator.subjectSummaries(
                input(listOf(lower), decisions = tracked("Analysis I")),
                week,
                afterWeek,
                zone,
            )
            .single()

    assertEquals("Analysis I", summary.subject)
    assertEquals(listOf("l"), summary.weeklySessions.map { it.eventId })
  }

  /** U5: summaries follow the tracked subjects' order, alphabetical ignoring case. */
  @Test
  fun subjectSummariesAreOrderedLikeTrackedSubjects() {
    val summaries =
        StudyStatisticsCalculator.subjectSummaries(
            input(emptyList(), decisions = tracked("physics", "Analysis")),
            week,
            afterWeek,
            zone,
        )

    assertEquals(listOf("Analysis", "physics"), summaries.map { it.subject })
  }

  /** U6: only sessions of the selected week appear in a summary. */
  @Test
  fun subjectSummariesOnlyIncludeTheSelectedWeek() {
    val lastWeek =
        event("old", "Analysis", EventType.COURSE, "2026-11-16T09:00", "2026-11-16T10:00")
    val input = input(listOf(lastWeek, analysisCourse), exampleLogs.take(1), tracked("Analysis"))

    val summary = StudyStatisticsCalculator.subjectSummaries(input, week, afterWeek, zone).single()

    assertEquals(listOf("a"), summary.weeklySessions.map { it.eventId })
    assertEquals(1, summary.sessionCount)
  }

  /** U7: without tracked subjects there are no summaries. */
  @Test
  fun subjectSummariesAreEmptyWithoutTrackedSubjects() {
    val summaries =
        StudyStatisticsCalculator.subjectSummaries(
            input(listOf(analysisCourse), exampleLogs, SubjectDecisions()),
            week,
            afterWeek,
            zone,
        )

    assertEquals(emptyList<SubjectStatsSummary>(), summaries)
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

  // Decisions with an explicit tracked flag per subject.
  private fun decisions(entries: List<Pair<String, Boolean>>): SubjectDecisions =
      SubjectDecisions(
          entries.associate { (subject, isTracked) ->
            SubjectCatalogFirestoreMapper.key(subject) to SubjectDecision(subject, isTracked)
          }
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
