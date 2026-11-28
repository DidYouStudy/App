// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.session

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tests the pure study-ring segment calculation. */
class StudyRingCalculatorTest {
  private val frequency = Duration.ofMinutes(45)
  private val length = Duration.ofMinutes(10)
  private val start = Instant.parse("2026-10-28T13:00:00Z") // 14:00 in Zurich.
  private val end = Instant.parse("2026-10-28T14:00:00Z") // 15:00 in Zurich.
  private val zone = ZoneId.of("Europe/Zurich")

  /** The first study segment starts at zero progress. */
  @Test
  fun atSessionStartIsStudying() {
    assertState(instant("14:00"), RingMode.STUDYING, 0f, 45, 60)
  }

  /** Study progress advances through the first segment. */
  @Test
  fun halfwayThroughStudySegment() {
    assertState(instant("14:30"), RingMode.STUDYING, 0.6667f, 15, 30)
  }

  /** A break begins at the configured frequency. */
  @Test
  fun atBreakStartIsBreak() {
    assertState(instant("14:45"), RingMode.BREAK, 0f, 10, 15)
  }

  /** Break progress is measured within the break segment. */
  @Test
  fun halfwayThroughBreak() {
    assertState(instant("14:50"), RingMode.BREAK, 0.5f, 5, 10)
  }

  /** Study resumes after a break. */
  @Test
  fun studyResumesAfterBreak() {
    assertState(instant("14:55"), RingMode.STUDYING, 0f, 5, 5)
  }

  /** The last study segment reaches eighty percent at 14:59. */
  @Test
  fun nearSessionEndHasExpectedProgress() {
    assertState(instant("14:59"), RingMode.STUDYING, 0.8f, 1, 1)
  }

  /** At and after the end the session is overtime. */
  @Test
  fun atAndAfterEndAreOvertime() {
    assertState(instant("15:00"), RingMode.STUDYING, 1f, 0, 0, overtime = true)
    assertState(instant("15:30"), RingMode.STUDYING, 1f, 0, 0, overtime = true)
  }

  /** Times before the session are rejected. */
  @Test
  fun beforeStartIsRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, end, instant("13:59"), frequency, length)
    }
  }

  /** A session shorter than a study period never schedules a break. */
  @Test
  fun shortSessionHasNoBreak() {
    val shortEnd = instant("14:30")
    assertState(
        instant("14:29"),
        RingMode.STUDYING,
        29f / 30f,
        1,
        1,
        sessionEnd = shortEnd,
    )
  }

  /** A break starting exactly at the end is not scheduled. */
  @Test
  fun breakAtEndIsNotScheduled() {
    val shortEnd = instant("14:45")
    assertState(
        instant("14:44"),
        RingMode.STUDYING,
        0.9778f,
        1,
        1,
        sessionEnd = shortEnd,
    )
  }

  /** A break extending beyond the session is cut at the session end. */
  @Test
  fun breakIsCutAtSessionEnd() {
    val cutEnd = instant("14:50")
    assertState(
        instant("14:45"),
        RingMode.BREAK,
        0f,
        5,
        5,
        sessionEnd = cutEnd,
    )
    val half = StudyRingCalculator.compute(start, cutEnd, instant("14:47:30"), frequency, length)
    assertEquals(RingMode.BREAK, half.mode)
    assertEquals(0.5f, half.progress, 1e-4f)
    assertEquals(Duration.ofSeconds(150), half.segmentRemaining)
    assertEquals(Duration.ofSeconds(150), half.sessionRemaining)
    assertEquals(false, half.isOvertime)
  }

  /** Segment and session end instants remain exact across study and break periods. */
  @Test
  fun endInstantsAreExact() {
    val atStart = StudyRingCalculator.compute(start, end, instant("14:00"), frequency, length)
    assertEquals(
        Instant.parse("2026-10-28T13:45:00Z"), // 14:45 in Zurich.
        atStart.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        atStart.sessionEndsAt,
    )

    val inBreak = StudyRingCalculator.compute(start, end, instant("14:47"), frequency, length)
    assertEquals(
        Instant.parse("2026-10-28T13:55:00Z"), // 14:55 in Zurich.
        inBreak.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        inBreak.sessionEndsAt,
    )

    val beforeEnd = StudyRingCalculator.compute(start, end, instant("14:59"), frequency, length)
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        beforeEnd.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        beforeEnd.sessionEndsAt,
    )

    val overtime = StudyRingCalculator.compute(start, end, instant("15:30"), frequency, length)
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        overtime.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T14:00:00Z"), // 15:00 in Zurich.
        overtime.sessionEndsAt,
    )

    val cutBreak =
        StudyRingCalculator.compute(
            start,
            instant("14:50"),
            instant("14:47:30"),
            frequency,
            length,
        )
    assertEquals(
        Instant.parse("2026-10-28T13:50:00Z"), // 14:50 in Zurich.
        cutBreak.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T13:50:00Z"), // 14:50 in Zurich.
        cutBreak.sessionEndsAt,
    )

    val lateBreak =
        StudyRingCalculator.compute(
            start,
            instant("16:00"),
            instant("15:45"),
            frequency,
            length,
        )
    assertEquals(
        Instant.parse("2026-10-28T14:50:00Z"), // 15:50 in Zurich.
        lateBreak.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T15:00:00Z"), // 16:00 in Zurich.
        lateBreak.sessionEndsAt,
    )

    val afterLateBreak =
        StudyRingCalculator.compute(
            start,
            instant("16:00"),
            instant("15:50"),
            frequency,
            length,
        )
    assertEquals(
        Instant.parse("2026-10-28T15:00:00Z"), // 16:00 in Zurich.
        afterLateBreak.segmentEndsAt,
    )
    assertEquals(
        Instant.parse("2026-10-28T15:00:00Z"), // 16:00 in Zurich.
        afterLateBreak.sessionEndsAt,
    )
  }

  /** A second cycle schedules another break and then study time. */
  @Test
  fun secondCycleIsComputed() {
    val longEnd = instant("16:00")
    assertState(
        instant("15:45"),
        RingMode.BREAK,
        0.5f,
        5,
        15,
        sessionEnd = longEnd,
    )
    assertState(
        instant("15:50"),
        RingMode.STUDYING,
        0f,
        10,
        10,
        sessionEnd = longEnd,
    )
  }

  /** Custom settings change the segment boundaries. */
  @Test
  fun customSettingsScheduleBreak() {
    val state =
        StudyRingCalculator.compute(
            start,
            end,
            instant("14:30"),
            Duration.ofMinutes(30),
            Duration.ofMinutes(5),
        )
    assertEquals(RingMode.BREAK, state.mode)
    assertEquals(0f, state.progress, 1e-4f)
  }

  /** Non-positive settings and invalid intervals are rejected. */
  @Test
  fun invalidInputsAreRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, end, start, Duration.ZERO, length)
    }
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, end, start, Duration.ofMinutes(-1), length)
    }
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, end, start, frequency, Duration.ZERO)
    }
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, end, start, frequency, Duration.ofMinutes(-1))
    }
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, start, start, frequency, length)
    }
    assertThrows(IllegalArgumentException::class.java) {
      StudyRingCalculator.compute(start, start.minusSeconds(1), start, frequency, length)
    }
  }

  /** R1: a 60 minute session holds one full 10 minute break (45 study, 10 break, 5 study). */
  @Test
  fun suggestedBreakTimeCountsOneFullBreak() {
    assertEquals(Duration.ofMinutes(10), suggestedBreak(minutes = 60))
  }

  /** R2: a break cut off by the session end only counts the part that fits. */
  @Test
  fun suggestedBreakTimeCountsTruncatedBreak() {
    assertEquals(Duration.ofMinutes(5), suggestedBreak(minutes = 50))
  }

  /** R4: longer sessions repeat the study/break cycle. */
  @Test
  fun suggestedBreakTimeRepeatsTheCycle() {
    assertEquals(Duration.ofMinutes(10), suggestedBreak(minutes = 100))
    assertEquals(Duration.ofMinutes(20), suggestedBreak(minutes = 110))
    assertEquals(Duration.ofMinutes(20), suggestedBreak(minutes = 120))
  }

  /** R3: a session no longer than one focus period has no break. */
  @Test
  fun suggestedBreakTimeIsZeroForShortSessions() {
    assertEquals(Duration.ZERO, suggestedBreak(minutes = 45))
    assertEquals(Duration.ZERO, suggestedBreak(minutes = 30))
  }

  /** R5: zero or negative settings or session length give no break instead of throwing. */
  @Test
  fun suggestedBreakTimeIsZeroForInvalidSettings() {
    val hour = Duration.ofMinutes(60)
    assertEquals(Duration.ZERO, StudyRingCalculator.suggestedBreakTime(hour, Duration.ZERO, length))
    assertEquals(
        Duration.ZERO,
        StudyRingCalculator.suggestedBreakTime(hour, frequency, Duration.ZERO),
    )
    assertEquals(
        Duration.ZERO,
        StudyRingCalculator.suggestedBreakTime(hour, Duration.ofMinutes(-45), length),
    )
    assertEquals(
        Duration.ZERO,
        StudyRingCalculator.suggestedBreakTime(hour, frequency, Duration.ofMinutes(-10)),
    )
    assertEquals(
        Duration.ZERO,
        StudyRingCalculator.suggestedBreakTime(Duration.ZERO, frequency, length),
    )
  }

  /** Huge break preferences (any Int minutes) neither overflow nor throw. */
  @Test
  fun suggestedBreakTimeHandlesHugePreferences() {
    val hour = Duration.ofMinutes(60)
    val huge = Duration.ofMinutes(Int.MAX_VALUE.toLong())

    // 45 min study, then the break runs until the end of the session.
    assertEquals(
        Duration.ofMinutes(15),
        StudyRingCalculator.suggestedBreakTime(hour, frequency, huge),
    )
    // The first study segment never ends, so there is no break.
    assertEquals(Duration.ZERO, StudyRingCalculator.suggestedBreakTime(hour, huge, length))
  }

  /**
   * The suggested break time equals the BREAK segments [StudyRingCalculator.compute] draws, for
   * every session length from 1 to 240 minutes, including breaks as long as the focus period.
   */
  @Test
  fun suggestedBreakTimeMatchesTheBreaksTheRingDraws() {
    for ((focus, pause) in listOf(30L to 5L, 45L to 20L)) {
      for (minutes in 1L..240L) {
        val sessionEnd = start.plus(Duration.ofMinutes(minutes))
        assertEquals(
            "$focus/$pause, $minutes min",
            drawnBreakTime(sessionEnd, Duration.ofMinutes(focus), Duration.ofMinutes(pause)),
            StudyRingCalculator.suggestedBreakTime(
                Duration.ofMinutes(minutes),
                Duration.ofMinutes(focus),
                Duration.ofMinutes(pause),
            ),
        )
      }
    }
  }

  // Walks the ring from segment to segment and adds up the BREAK segments up to [sessionEnd].
  private fun drawnBreakTime(sessionEnd: Instant, focus: Duration, pause: Duration): Duration {
    var total = Duration.ZERO
    var now = start
    while (now.isBefore(sessionEnd)) {
      val state = StudyRingCalculator.compute(start, sessionEnd, now, focus, pause)
      if (state.mode == RingMode.BREAK)
          total = total.plus(Duration.between(now, state.segmentEndsAt))
      now = state.segmentEndsAt
    }
    return total
  }

  // Suggested break time for a session of [minutes] with the 45/10 settings of this class.
  private fun suggestedBreak(minutes: Long): Duration =
      StudyRingCalculator.suggestedBreakTime(Duration.ofMinutes(minutes), frequency, length)

  private fun assertState(
      now: Instant,
      mode: RingMode,
      progress: Float,
      segmentMinutes: Long,
      sessionMinutes: Long,
      sessionEnd: Instant = end,
      overtime: Boolean = false,
  ) {
    val state =
        StudyRingCalculator.compute(
            start,
            sessionEnd,
            now,
            frequency,
            length,
        )
    assertEquals(mode, state.mode)
    assertEquals(progress, state.progress, 1e-4f)
    assertEquals(Duration.ofMinutes(segmentMinutes), state.segmentRemaining)
    assertEquals(Duration.ofMinutes(sessionMinutes), state.sessionRemaining)
    assertEquals(overtime, state.isOvertime)
  }

  private fun instant(localTime: String): Instant =
      LocalDateTime.parse("2026-10-28T$localTime").atZone(zone).toInstant()
}
