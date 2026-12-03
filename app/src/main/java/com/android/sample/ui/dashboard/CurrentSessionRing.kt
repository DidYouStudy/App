// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.eventColor
import java.time.Duration
import java.time.Instant

private const val RING_START_ANGLE_DEG = -90f
private const val RING_FULL_SWEEP_DEG = 360f
private const val RING_TRACK_OPACITY = 0.70f
private const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_MINUTE = 60L
private const val PERCENTAGE_FACTOR = 100
private const val ARC_HALF_DIVISOR = 2f
private const val DASH_PHASE_ZERO = 0f
private const val ZERO_SECONDS = 0L
private const val ZERO_MILLIS = 0L
private const val MIN_DURATION_MILLIS = 1L
private const val ZERO_SWEEP_ANGLE = 0f
private const val LARGE_FONT_SCALE_THRESHOLD = 1.1f

/** Data class representing a single arc segment on the 360-degree study ring. */
data class RingArcSegment(
    val startAngle: Float,
    val sweepAngle: Float,
    val isFocus: Boolean,
)

/** Formats [duration] as `H:MM:SS` or `M:SS` using localized string resources. */
fun formatDuration(duration: Duration, context: Context): String {
  val totalSeconds = maxOf(ZERO_SECONDS, duration.seconds)
  val hours = totalSeconds / SECONDS_PER_HOUR
  val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
  val seconds = totalSeconds % SECONDS_PER_MINUTE
  return if (hours > ZERO_SECONDS) {
    context.getString(R.string.dashboard_duration_format_hms, hours, minutes, seconds)
  } else {
    context.getString(R.string.dashboard_duration_format_ms, minutes, seconds)
  }
}

/**
 * Computes arc segments around the session ring based on logged intervals or active status.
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

  val totalMillis = Duration.between(startsAt, endsAt).toMillis().coerceAtLeast(MIN_DURATION_MILLIS)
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
    intervals.isNotEmpty() -> buildIntervalSegments(intervals, startsAt, effectiveNow, ::addSegment)
    isRecording -> addSegment(startsAt, effectiveNow, true)
    canRecord -> addSegment(startsAt, effectiveNow, false)
    else -> buildScheduledSegments(ring, startsAt, effectiveNow, ::addSegment)
  }

  return segments
}

/** Calculates arc segments based on logged focus intervals. */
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

/** Calculates arc segments based on planned focus and break frequencies. */
private fun buildScheduledSegments(
    ring: RingState,
    startsAt: Instant,
    effectiveNow: Instant,
    addSegment: (from: Instant, to: Instant, isFocus: Boolean) -> Unit,
) {
  var segStart = startsAt
  var mode = RingMode.STUDYING
  var segDuration = ring.breakFrequency

  while (segStart.isBefore(effectiveNow)) {
    val nextEnd = segStart.plus(segDuration)
    val segEnd = if (nextEnd.isAfter(effectiveNow)) effectiveNow else nextEnd
    addSegment(segStart, segEnd, mode == RingMode.STUDYING)

    segStart = segEnd
    if (mode == RingMode.STUDYING) {
      mode = RingMode.BREAK
      segDuration = ring.breakLength
    } else {
      mode = RingMode.STUDYING
      segDuration = ring.breakFrequency
    }
  }
}

/** 360-degree multi-segment ring visualization with solid focus arcs and fine-dashed break arcs. */
@Composable
fun CurrentSessionRing(
    ring: RingState,
    eventType: EventType,
    isRecording: Boolean,
    modifier: Modifier = Modifier,
    intervals: List<StudyInterval> = emptyList(),
    now: Instant = Instant.now(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    canRecord: Boolean = true,
) {
  val progressArcColor = eventColor(eventType, darkTheme = !darkTheme)
  val trackBackgroundColor =
      eventColor(eventType, darkTheme = darkTheme).copy(alpha = RING_TRACK_OPACITY)
  val accessibilityLabel = ringAccessibilityLabel(ring)

  val segments = calculateRingSegments(ring, now, isRecording, intervals, canRecord)

  val liveSegmentRemaining =
      if (ring.isOvertime) {
        Duration.between(ring.sessionEndsAt, now).coerceAtLeast(Duration.ZERO)
      } else {
        Duration.between(now, ring.segmentEndsAt).coerceAtLeast(Duration.ZERO)
      }

  val context = LocalContext.current
  val formattedTime = formatDuration(liveSegmentRemaining, context)
  val titleText = ringTitleText(ring)
  val subtitleText =
      if (ring.isOvertime) stringResource(R.string.dashboard_past_planned_end)
      else ringSubtitleText(ring)
  val titleFontWeight = if (ring.isOvertime) FontWeight.Bold else FontWeight.SemiBold
  val timerStyle =
      if (ring.isOvertime) MaterialTheme.typography.headlineMedium
      else MaterialTheme.typography.headlineLarge
  val isLargeFont = LocalDensity.current.fontScale > LARGE_FONT_SCALE_THRESHOLD

  if (isLargeFont) {
    Column(
        modifier =
            modifier.testTag(DashboardContentTestTags.CURRENT_EVENT_RING).semantics {
              contentDescription = accessibilityLabel
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
      Box(
          modifier = Modifier.size(Dimens.currentSessionRingSize),
          contentAlignment = Alignment.Center,
      ) {
        RingCanvas(
            segments = segments,
            trackBackgroundColor = trackBackgroundColor,
            progressArcColor = progressArcColor,
        )
      }
      RingTextContent(
          titleText = titleText,
          titleFontWeight = titleFontWeight,
          formattedTime = formattedTime,
          timerStyle = timerStyle,
          subtitleText = subtitleText,
      )
    }
  } else {
    Box(
        modifier =
            modifier
                .size(Dimens.currentSessionRingSize)
                .testTag(DashboardContentTestTags.CURRENT_EVENT_RING)
                .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center,
    ) {
      RingCanvas(
          segments = segments,
          trackBackgroundColor = trackBackgroundColor,
          progressArcColor = progressArcColor,
      )
      RingTextContent(
          titleText = titleText,
          titleFontWeight = titleFontWeight,
          formattedTime = formattedTime,
          timerStyle = timerStyle,
          subtitleText = subtitleText,
          modifier = Modifier.widthIn(max = Dimens.currentSessionRingCenterTextMaxWidth),
      )
    }
  }
}

/** Draws the background track and active focus/break arc segments for the session ring. */
@Composable
private fun RingCanvas(
    segments: List<RingArcSegment>,
    trackBackgroundColor: Color,
    progressArcColor: Color,
) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val strokeWidthPx = Dimens.currentSessionRingStrokeWidth.toPx()
    val dashLengthPx = Dimens.currentSessionRingDashLength.toPx()
    val arcSize = size.minDimension - strokeWidthPx
    val topLeftOffset = strokeWidthPx / ARC_HALF_DIVISOR

    // Background track ring
    drawArc(
        color = trackBackgroundColor,
        startAngle = RING_START_ANGLE_DEG,
        sweepAngle = RING_FULL_SWEEP_DEG,
        useCenter = false,
        topLeft = Offset(topLeftOffset, topLeftOffset),
        size = Size(arcSize, arcSize),
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Butt),
    )

    // Draw active segments
    for (segment in segments) {
      val style =
          if (segment.isFocus) {
            Stroke(width = strokeWidthPx, cap = StrokeCap.Butt)
          } else {
            Stroke(
                width = strokeWidthPx,
                pathEffect =
                    PathEffect.dashPathEffect(
                        floatArrayOf(dashLengthPx, dashLengthPx),
                        DASH_PHASE_ZERO,
                    ),
                cap = StrokeCap.Butt,
            )
          }

      drawArc(
          color = progressArcColor,
          startAngle = segment.startAngle,
          sweepAngle = segment.sweepAngle,
          useCenter = false,
          topLeft = Offset(topLeftOffset, topLeftOffset),
          size = Size(arcSize, arcSize),
          style = style,
      )
    }
  }
}

/** Renders the ring mode title, countdown timer, and subtitle stacked vertically. */
@Composable
private fun RingTextContent(
    titleText: String,
    titleFontWeight: FontWeight,
    formattedTime: String,
    timerStyle: TextStyle,
    subtitleText: String,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier = modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
  ) {
    Text(
        text = titleText,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = titleFontWeight,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Text(
        text = formattedTime,
        style = timerStyle,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Text(
        text = subtitleText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
  }
}

/** Returns the localized primary header label for the current ring state. */
@Composable
private fun ringTitleText(ring: RingState): String =
    when {
      ring.isOvertime -> stringResource(R.string.dashboard_overtime)
      ring.mode == RingMode.BREAK -> stringResource(R.string.dashboard_break_time)
      else -> stringResource(R.string.dashboard_time_to_focus)
    }

/**
 * Returns the localized accessibility description combining the active ring mode and percentage.
 */
@Composable
private fun ringAccessibilityLabel(ring: RingState): String {
  val modeLabel =
      when {
        ring.isOvertime -> stringResource(R.string.dashboard_overtime)
        ring.mode == RingMode.BREAK -> stringResource(R.string.dashboard_ring_mode_break)
        else -> stringResource(R.string.dashboard_ring_mode_study)
      }
  val percentage = (ring.progress * PERCENTAGE_FACTOR).toInt()
  return stringResource(R.string.dashboard_ring_content_description, modeLabel, percentage)
}

/** Returns the localized subtitle describing what follows the current non-overtime segment. */
@Composable
private fun ringSubtitleText(ring: RingState): String =
    when {
      !ring.segmentEndsAt.isBefore(ring.sessionEndsAt) ->
          stringResource(R.string.dashboard_until_session_ends)
      ring.mode == RingMode.BREAK -> stringResource(R.string.dashboard_until_next_focus_period)
      else -> stringResource(R.string.dashboard_until_next_break)
    }

/** Previews CurrentSessionRing with multiple study and break intervals. */
@Preview(showBackground = true, fontScale = 2f)
@Composable
internal fun CurrentSessionRingMultiSegmentPreview() {
  val now = Instant.now()
  val start = now.minus(Duration.ofHours(2))
  val end = now.plus(Duration.ofHours(1))
  val ring =
      RingState(
          mode = RingMode.STUDYING,
          progress = 0.65f,
          segmentRemaining = Duration.ofMinutes(25),
          sessionRemaining = Duration.ofMinutes(60),
          isOvertime = false,
          segmentEndsAt = now.plus(Duration.ofMinutes(25)),
          sessionEndsAt = end,
          sessionStartsAt = start,
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )
  val intervals =
      listOf(
          StudyInterval(startedAt = start, endedAt = start.plus(Duration.ofMinutes(45))),
          StudyInterval(
              startedAt = start.plus(Duration.ofMinutes(60)),
              endedAt = start.plus(Duration.ofMinutes(105)),
          ),
          StudyInterval(startedAt = start.plus(Duration.ofMinutes(120)), endedAt = null),
      )
  DidYouStudyTheme {
    CurrentSessionRing(
        ring = ring,
        eventType = EventType.STUDY_SESSION,
        isRecording = true,
        intervals = intervals,
    )
  }
}
