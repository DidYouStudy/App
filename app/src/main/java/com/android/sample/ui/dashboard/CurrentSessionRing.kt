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
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingArcSegment
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.session.StudyRingCalculator
import com.android.sample.model.studylog.StudyInterval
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
private const val ARC_HALF_DIVISOR = 2f
private const val DASH_PHASE_ZERO = 0f
private const val ZERO_SECONDS = 0L
private const val LARGE_FONT_SCALE_THRESHOLD = 1.1f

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
  val accessibilityLabel = ringAccessibilityLabel(ring, now)

  val segments =
      StudyRingCalculator.calculateRingSegments(ring, now, isRecording, intervals, canRecord)
  val liveSegmentRemaining = StudyRingCalculator.liveSegmentDuration(ring, now)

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
 * Returns the localized accessibility description combining the active ring mode and overall
 * session progress percentage matching the filled ring.
 */
@Composable
private fun ringAccessibilityLabel(ring: RingState, now: Instant): String {
  val modeLabel =
      when {
        ring.isOvertime -> stringResource(R.string.dashboard_overtime)
        ring.mode == RingMode.BREAK -> stringResource(R.string.dashboard_ring_mode_break)
        else -> stringResource(R.string.dashboard_ring_mode_study)
      }
  val percentage = StudyRingCalculator.sessionProgressPercentage(ring, now)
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
