// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.model.session

import com.android.sample.model.event.EventType
import com.android.sample.model.studylog.StudyInterval
import java.time.Duration
import java.time.Instant

private const val FULL_PROGRESS = 1f
private const val PERCENTAGE_FACTOR = 100
private const val ZERO_MILLIS = 0L
private const val MIN_DURATION_MILLIS = 1L
private const val ZERO_SWEEP_ANGLE = 0f
private const val COURSE_BREAK_FREQUENCY_MINUTES = 45L
private const val COURSE_BREAK_LENGTH_MINUTES = 15L

/** Identifies whether the current ring segment is study time or break time. */
enum class RingMode {
  /** The session is currently in a study segment. */
  STUDYING,
  /** The session is currently in a break segment. */
  BREAK,
}

/** A single scheduled focus or break period within a timed study session. */
data class RingSegment(
    /** Exact start of this segment. */
    val start: Instant,
    /** Exact end of this segment, clamped to the session end. */
    val end: Instant,
    /** Whether this segment is study time or break time. */
    val mode: RingMode,
)

/** A single arc segment on the 360-degree study ring. */
data class RingArcSegment(
    /** Start angle in degrees (12 o'clock is -90 degrees). */
    val startAngle: Float,
    /** Clockwise sweep angle in degrees. */
    val sweepAngle: Float,
    /** True for solid focus arcs; false for dashed break arcs. */
    val isFocus: Boolean,
)

/** Describes the current segment and overall session progress. */
data class RingState(
    /** Whether the current segment is study time or break time. */
    val mode: RingMode,
    /** Progress from 0 to 1 inside the current segment. */
    val progress: Float,
    /** Time remaining in the current segment. */
    val segmentRemaining: Duration,
    /** Time remaining in the overall session. */
    val sessionRemaining: Duration,
    /** Whether the session has passed its end. */
    val isOvertime: Boolean,
    /**
     * Exact end of the current study or break period. The card uses this to show a countdown with
     * seconds; [segmentRemaining] is computed at the start of the current minute.
     */
    val segmentEndsAt: Instant,
    /**
     * Exact end of the session. The card uses this to show a countdown with seconds;
     * [sessionRemaining] is computed at the start of the current minute.
     */
    val sessionEndsAt: Instant,
    /** Exact start of the session. */
    val sessionStartsAt: Instant,
    /** Configured focus period duration between breaks. */
    val breakFrequency: Duration,
    /** Configured break period duration. */
    val breakLength: Duration,
)

/** Computes the schedule, ring state, arc segments, and progress for timed study sessions. */
object StudyRingCalculator {
  private val courseBreakFrequency: Duration = Duration.ofMinutes(COURSE_BREAK_FREQUENCY_MINUTES)
  private val courseBreakLength: Duration = Duration.ofMinutes(COURSE_BREAK_LENGTH_MINUTES)

  /**
   * Resolves the effective `(breakFrequency, breakLength)` pair for an event of [eventType].
   *
   * Courses always follow the fixed 45-minute focus / 15-minute break schedule regardless of user
   * preferences; all other event types use the provided [breakFrequency] and [breakLength].
   */
  fun breakSettingsFor(
      eventType: EventType,
      breakFrequency: Duration,
      breakLength: Duration,
  ): Pair<Duration, Duration> =
      if (eventType == EventType.COURSE) {
        courseBreakFrequency to courseBreakLength
      } else {
        breakFrequency to breakLength
      }

  /** Start angle in degrees corresponding to 12 o'clock on the study ring. */
  const val RING_START_ANGLE_DEG = -90f

  /** Full clockwise sweep angle in degrees for a complete study ring. */
  const val RING_FULL_SWEEP_DEG = 360f

  /**
   * Computes the ordered sequence of scheduled focus and break segments from [start] to [end].
   *
   * Alternates [RingMode.STUDYING] for [breakFrequency] and [RingMode.BREAK] for [breakLength],
   * clamping the final segment to [end]. Returns an empty list if [end] is not after [start] or
   * [breakFrequency] is not positive; if [breakLength] is zero or negative, omits break segments
   * and emits study segments only.
   */
  fun computeSchedule(
      start: Instant,
      end: Instant,
      breakFrequency: Duration,
      breakLength: Duration,
  ): List<RingSegment> {
    if (!end.isAfter(start) || breakFrequency <= Duration.ZERO) return emptyList()

    val safeBreakLength = maxOf(Duration.ZERO, breakLength)
    val segments = mutableListOf<RingSegment>()
    var segmentStart = start
    var mode = RingMode.STUDYING
    var segmentLength = breakFrequency

    while (segmentStart.isBefore(end)) {
      val segmentEnd = minOf(segmentStart.plus(segmentLength), end)
      if (segmentEnd.isAfter(segmentStart)) {
        segments.add(RingSegment(start = segmentStart, end = segmentEnd, mode = mode))
      }
      segmentStart = segmentEnd
      if (mode == RingMode.STUDYING) {
        mode = RingMode.BREAK
        segmentLength = safeBreakLength
      } else {
        mode = RingMode.STUDYING
        segmentLength = breakFrequency
      }
    }
    return segments
  }

  /** Computes the segment containing [now], or overtime after [end]. */
  fun compute(
      start: Instant,
      end: Instant,
      now: Instant,
      breakFrequency: Duration,
      breakLength: Duration,
  ): RingState {
    require(end.isAfter(start))
    require(!breakFrequency.isZero && !breakFrequency.isNegative)
    require(!breakLength.isZero && !breakLength.isNegative)
    require(!now.isBefore(start))

    if (!now.isBefore(end)) {
      return RingState(
          RingMode.STUDYING,
          FULL_PROGRESS,
          Duration.ZERO,
          Duration.ZERO,
          isOvertime = true,
          segmentEndsAt = end,
          sessionEndsAt = end,
          sessionStartsAt = start,
          breakFrequency = breakFrequency,
          breakLength = breakLength,
      )
    }

    val segment =
        computeSchedule(start, end, breakFrequency, breakLength).first { now.isBefore(it.end) }
    val elapsed = Duration.between(segment.start, now)
    val actualSegmentLength = Duration.between(segment.start, segment.end)
    return RingState(
        mode = segment.mode,
        progress = elapsed.toMillis().toFloat() / actualSegmentLength.toMillis().toFloat(),
        segmentRemaining = Duration.between(now, segment.end),
        sessionRemaining = Duration.between(now, end),
        isOvertime = false,
        segmentEndsAt = segment.end,
        sessionEndsAt = end,
        sessionStartsAt = start,
        breakFrequency = breakFrequency,
        breakLength = breakLength,
    )
  }

  /**
   * Computes arc segments around the 360-degree session ring based on logged intervals, active
   * recording status, or the shared planned focus/break schedule from [computeSchedule].
   *
   * When [canRecord] is true and no focus intervals have been logged yet while [isRecording] is
   * false, the elapsed portion renders as a dashed break segment until recording starts. When
   * [canRecord] is false, the ring follows the planned focus/break schedule.
   */
  fun calculateRingSegments(
      ring: RingState,
      now: Instant,
      isRecording: Boolean,
      intervals: List<StudyInterval> = emptyList(),
      canRecord: Boolean = true,
  ): List<RingArcSegment> {
    val startsAt = ring.sessionStartsAt
    val endsAt = ring.sessionEndsAt
    if (!endsAt.isAfter(startsAt)) return emptyList()

    val totalMillis =
        Duration.between(startsAt, endsAt).toMillis().coerceAtLeast(MIN_DURATION_MILLIS)
    val effectiveNow = if (ring.isOvertime || now.isAfter(endsAt)) endsAt else now
    if (effectiveNow.isBefore(startsAt)) return emptyList()

    val segments = mutableListOf<RingArcSegment>()

    fun addSegment(from: Instant, to: Instant, isFocus: Boolean) {
      val clampedFrom = if (from.isBefore(startsAt)) startsAt else from
      val clampedTo = if (to.isAfter(effectiveNow)) effectiveNow else to
      if (!clampedTo.isAfter(clampedFrom)) return

      val startOffsetMillis =
          Duration.between(startsAt, clampedFrom).toMillis().coerceAtLeast(ZERO_MILLIS)
      val durationMillis =
          Duration.between(clampedFrom, clampedTo).toMillis().coerceAtLeast(ZERO_MILLIS)
      val startAngle =
          RING_START_ANGLE_DEG +
              (RING_FULL_SWEEP_DEG * startOffsetMillis.toFloat() / totalMillis.toFloat())
      val sweepAngle = RING_FULL_SWEEP_DEG * durationMillis.toFloat() / totalMillis.toFloat()
      if (sweepAngle > ZERO_SWEEP_ANGLE) {
        segments.add(RingArcSegment(startAngle, sweepAngle, isFocus))
      }
    }

    when {
      intervals.isNotEmpty() ->
          buildIntervalSegments(intervals, startsAt, effectiveNow, ::addSegment)
      isRecording -> addSegment(startsAt, effectiveNow, true)
      canRecord -> addSegment(startsAt, effectiveNow, false)
      else -> {
        for (scheduled in
            computeSchedule(startsAt, effectiveNow, ring.breakFrequency, ring.breakLength)) {
          addSegment(scheduled.start, scheduled.end, scheduled.mode == RingMode.STUDYING)
        }
      }
    }

    return segments
  }

  /** Computes the whole-session completion percentage (0..100) matching the visual ring fill. */
  fun sessionProgressPercentage(ring: RingState, now: Instant): Int {
    if (ring.isOvertime) return PERCENTAGE_FACTOR
    val totalMillis = Duration.between(ring.sessionStartsAt, ring.sessionEndsAt).toMillis()
    if (totalMillis <= ZERO_MILLIS) return ZERO_MILLIS.toInt()
    val elapsedMillis =
        Duration.between(ring.sessionStartsAt, now).toMillis().coerceIn(ZERO_MILLIS, totalMillis)
    return ((elapsedMillis * PERCENTAGE_FACTOR) / totalMillis).toInt()
  }

  /**
   * Returns the live countdown duration for the current segment, or elapsed overtime duration when
   * [ring] is in overtime.
   */
  fun liveSegmentDuration(ring: RingState, now: Instant): Duration =
      if (ring.isOvertime) {
        Duration.between(ring.sessionEndsAt, now).coerceAtLeast(Duration.ZERO)
      } else {
        Duration.between(now, ring.segmentEndsAt).coerceAtLeast(Duration.ZERO)
      }

  /**
   * Returns the total break time the ring schedule suggests in a session lasting [planned].
   *
   * The schedule is the one [compute] draws: study for [breakFrequency], break for [breakLength],
   * repeat, with the last segment cut off at the session end. With 45/10 a 45-minute session has no
   * break, 50 minutes has 5, 60 minutes has 10 and 110 minutes has 20.
   *
   * Unlike [compute], this never throws: it returns [Duration.ZERO] when [planned],
   * [breakFrequency] or [breakLength] is zero or negative, so statistics keep working with invalid
   * preferences.
   */
  fun suggestedBreakTime(
      planned: Duration,
      breakFrequency: Duration,
      breakLength: Duration,
  ): Duration {
    if (breakFrequency <= Duration.ZERO || breakLength <= Duration.ZERO) return Duration.ZERO
    if (planned <= breakFrequency) return Duration.ZERO

    // Break preferences can be any Int minutes, and Int.MAX_VALUE overflows toNanos().
    // The early return and minOf bound both by planned, which is capped at 24 hours.
    val plannedNanos = planned.toNanos()
    val studyNanos = breakFrequency.toNanos()
    val breakNanos = minOf(breakLength, planned).toNanos()
    val cycleNanos = studyNanos + breakNanos
    val fullCycles = plannedNanos / cycleNanos
    val remainder = plannedNanos % cycleNanos
    return Duration.ofNanos(fullCycles * breakNanos + maxOf(0L, remainder - studyNanos))
  }

  /** Converts logged focus intervals and their surrounding gaps into arc segments. */
  private fun buildIntervalSegments(
      intervals: List<StudyInterval>,
      startsAt: Instant,
      effectiveNow: Instant,
      addSegment: (from: Instant, to: Instant, isFocus: Boolean) -> Unit,
  ) {
    var lastTime = startsAt
    for (interval in intervals) {
      val intStart = interval.startedAt
      val intEnd = interval.endedAt ?: effectiveNow

      if (intStart.isAfter(lastTime)) {
        addSegment(lastTime, intStart, false)
      }
      if (intEnd.isAfter(intStart)) {
        addSegment(intStart, intEnd, true)
      }
      lastTime = if (lastTime.isAfter(intEnd)) lastTime else intEnd
    }
    if (effectiveNow.isAfter(lastTime)) {
      addSegment(lastTime, effectiveNow, false)
    }
  }
}
