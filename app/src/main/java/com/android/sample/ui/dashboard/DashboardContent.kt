// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.ui.sharedComponents.TaskCheckRow
import com.android.sample.ui.theme.CardTitleTextStyle
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.color
import com.android.sample.ui.theme.eventColor
import com.android.sample.ui.theme.label
import com.android.sample.ui.theme.onColor
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * One planned study slot shown in 'Your day' (display model with preformatted times, not a domain
 * model).
 */
data class DashboardSession(
    val startTime: String,
    val endTime: String,
    val subject: String? = null,
    val eventType: EventType = EventType.STUDY_SESSION,
    val location: String? = null,
    val id: String = "",
    val isClickable: Boolean = true,
) {
  /** Formatted time range displayed as "start_time - end_time". */
  val timeRange: String
    get() = "$startTime - $endTime"
}

/** Placeholder-friendly stats; null values are shown as an em dash. */
data class DashboardStats(
    val averageDailyStudyTime: String? = null,
    val totalSessions: String? = null,
    val averageFocusDuration: String? = null,
)

/** Test tags for the dashboard content, shared by the UI and its tests. */
object DashboardContentTestTags {
  const val CONTENT = "dashboard_content"
  const val YOUR_DAY_CARD = "dashboard_yourDayCard"
  const val YOUR_DAY_TITLE = "dashboard_yourDayTitle"
  const val EMPTY_DAY = "dashboard_emptyDay"
  const val STATS_CARD = "dashboard_statsCard"
  const val STATS_TITLE = "dashboard_statsTitle"
  const val ADD_BUTTON = "dashboard_addButton"
  const val FAB_MENU_EVENT_BUTTON = "dashboard_fabMenuEventButton"
  const val FAB_MENU_GROUP_SESSION_BUTTON = "dashboard_fabMenuGroupSessionButton"
  const val STAT_AVERAGE_DAILY = "dashboard_statAverageDaily"
  const val STAT_TOTAL_SESSIONS = "dashboard_statTotalSessions"
  const val STAT_AVERAGE_FOCUS = "dashboard_statAverageFocus"
  const val STATS_HINT = "dashboard_statsHint"
  const val LOADING_INDICATOR = "dashboard_loadingIndicator"
  const val ERROR_CONTAINER = "dashboard_errorContainer"
  const val ERROR_TEXT = "dashboard_errorText"
  const val RETRY_BUTTON = "dashboard_retryButton"

  const val CURRENT_EVENT_CARD_SECTION = "dashboard_currentEventCardSection"
  const val CURRENT_EVENT_TITLE = "dashboard_currentEventTitle"
  const val CURRENT_EVENT_PAGER = "dashboard_currentEventPager"
  const val CURRENT_EVENT_PAGER_INDICATOR = "dashboard_currentEventPagerIndicator"
  const val CURRENT_EVENT_CARD = "dashboard_currentEventCard"
  const val CURRENT_EVENT_RING = "dashboard_currentEventRing"
  const val START_TRACKING_BUTTON = "dashboard_startTrackingButton"
  const val PAUSE_TRACKING_BUTTON = "dashboard_pauseTrackingButton"
  const val END_EVENT_BUTTON = "dashboard_endEventButton"
  const val END_EVENT_DIALOG = "dashboard_endEventDialog"
  const val END_EVENT_DIALOG_CONFIRM = "dashboard_endEventDialogConfirm"
  const val END_EVENT_DIALOG_CANCEL = "dashboard_endEventDialogCancel"
  const val UNTRACKED_HELPER_TEXT = "dashboard_untrackedHelperText"
  const val TASKS_CONTAINER = "dashboard_tasksContainer"

  /** Tag for current event card at [index]. */
  fun currentEventCard(index: Int) = "dashboard_currentEventCard_$index"

  /**
   * Tag of the session row at [index], one per row, so tests can target and order individual rows.
   */
  fun sessionItem(index: Int) = "dashboard_sessionItem_$index"

  /** Tag for the time range text within the session row at [index]. */
  fun sessionTime(index: Int) = "dashboard_sessionTime_$index"

  /** Tag for the optional location text within the session row at [index]. */
  fun sessionLocation(index: Int) = "dashboard_sessionLocation_$index"

  /** Tag for the subject text within the session row at [index]. */
  fun sessionSubject(index: Int) = "dashboard_sessionSubject_$index"

  /** Tag for the event type label within the session row at [index]. */
  fun sessionType(index: Int) = "dashboard_sessionType_$index"

  /** Tag for task item at [index]. */
  fun taskItem(index: Int) = "dashboard_taskItem_$index"

  /** Tag for task checkbox at [index]. */
  fun taskCheckbox(index: Int) = "dashboard_taskCheckbox_$index"
}

/**
 * Displays today's planned sessions, active current event card, and study statistics.
 *
 * @param sessions Sessions planned for today, in display order.
 * @param modifier Modifier applied to the scrollable content column.
 * @param currentSessions Active current events covering the current time.
 * @param stats Study statistics shown in the stats card.
 * @param onEventCardClick Called when the user taps an event card.
 * @param onStatsCardClick Called when the user taps the stats card.
 * @param onStartTracking Called when the user taps 'Start tracking time'.
 * @param onPauseTracking Called when the user taps 'Pause tracking time'.
 * @param onEndEvent Called when the user confirms ending an event.
 * @param onToggleTask Called when a task completion checkbox is toggled.
 */
@Composable
fun DashboardContent(
    sessions: List<DashboardSession>,
    modifier: Modifier = Modifier,
    currentSessions: List<CurrentSession> = emptyList(),
    stats: DashboardStats = DashboardStats(),
    onEventCardClick: (String) -> Unit = {},
    onStatsCardClick: () -> Unit = {},
    onStartTracking: (String) -> Unit = {},
    onPauseTracking: (String) -> Unit = {},
    onEndEvent: (String) -> Unit = {},
    onToggleTask: (String, Int) -> Unit = { _, _ -> },
) {
  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = Spacing.large, vertical = Spacing.large)
              // Keep the last scrollable content clear of the overlaid add button.
              .padding(bottom = Dimens.fabClearance)
              .testTag(DashboardContentTestTags.CONTENT),
      verticalArrangement = Arrangement.spacedBy(Spacing.large),
  ) {
    if (currentSessions.isNotEmpty()) {
      DashboardCurrentEventSection(
          currentSessions = currentSessions,
          onCardClick = onEventCardClick,
          onStartTracking = onStartTracking,
          onPauseTracking = onPauseTracking,
          onEndEvent = onEndEvent,
          onToggleTask = onToggleTask,
      )
    }
    DashboardDayCard(sessions, onEventCardClick = onEventCardClick)
    DashboardStatsCard(stats, onClick = onStatsCardClick)
  }
}

/** Outer card section containing the "Current event" header and inner swipeable cards. */
@Composable
private fun DashboardCurrentEventSection(
    currentSessions: List<CurrentSession>,
    modifier: Modifier = Modifier,
    onCardClick: (String) -> Unit = {},
    onStartTracking: (String) -> Unit = {},
    onPauseTracking: (String) -> Unit = {},
    onEndEvent: (String) -> Unit = {},
    onToggleTask: (String, Int) -> Unit = { _, _ -> },
) {
  val outerShape = RoundedCornerShape(Dimens.cornerLarge)
  Column(
      modifier =
          modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainerLowest, outerShape)
              .border(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant, outerShape)
              .padding(Spacing.large)
              .testTag(DashboardContentTestTags.CURRENT_EVENT_CARD_SECTION),
      verticalArrangement = Arrangement.spacedBy(Spacing.medium),
  ) {
    Text(
        text = stringResource(R.string.dashboard_current_event),
        style = CardTitleTextStyle,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(DashboardContentTestTags.CURRENT_EVENT_TITLE),
    )

    val pagerState = rememberPagerState(pageCount = { currentSessions.size })
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.CURRENT_EVENT_PAGER),
    ) { page ->
      val session = currentSessions[page]
      CurrentSessionCard(
          currentSession = session,
          modifier = Modifier.testTag(DashboardContentTestTags.currentEventCard(page)),
          onCardClick =
              if (session.session.isClickable) ({ onCardClick(session.session.id) }) else null,
          onStartTracking = { onStartTracking(session.session.id) },
          onPauseTracking = { onPauseTracking(session.session.id) },
          onEndEvent = { onEndEvent(session.session.id) },
          onToggleTask = { taskIdx -> onToggleTask(session.session.id, taskIdx) },
      )
    }

    if (currentSessions.size > 1) {
      PagerIndicator(
          pageCount = currentSessions.size,
          currentPage = pagerState.currentPage,
          modifier =
              Modifier.align(Alignment.CenterHorizontally)
                  .testTag(DashboardContentTestTags.CURRENT_EVENT_PAGER_INDICATOR),
      )
    }
  }
}

/** Page indicator dots for the current session carousel. */
@Composable
private fun PagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(pageCount) { page ->
      val isSelected = page == currentPage
      Box(
          modifier =
              Modifier.size(
                      if (isSelected) Dimens.pagerIndicatorActiveDotSize
                      else Dimens.pagerIndicatorInactiveDotSize
                  )
                  .clip(CircleShape)
                  .background(
                      if (isSelected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant
                  )
      )
    }
  }
}

/**
 * Displays one active Current Event inner card with surfaceBright background, ring, controls, and
 * tasks.
 */
@Composable
fun CurrentSessionCard(
    currentSession: CurrentSession,
    modifier: Modifier = Modifier,
    onCardClick: (() -> Unit)? = null,
    onStartTracking: () -> Unit = {},
    onPauseTracking: () -> Unit = {},
    onEndEvent: () -> Unit = {},
    onToggleTask: (Int) -> Unit = {},
) {
  val cardShape = RoundedCornerShape(Dimens.cornerMedium)

  // Synchronized ticker for both ring timer and remaining session duration
  var now by remember { mutableStateOf(Instant.now()) }

  LaunchedEffect(currentSession.ring.sessionEndsAt, currentSession.ring.segmentEndsAt) {
    while (isActive) {
      now = Instant.now()
      delay(1.seconds)
    }
  }

  val liveSessionRemaining =
      Duration.between(now, currentSession.ring.sessionEndsAt).coerceAtLeast(Duration.ZERO)

  Box(
      modifier =
          modifier
              .fillMaxWidth()
              .clip(cardShape)
              .then(
                  if (onCardClick != null) Modifier.clickable(onClick = onCardClick) else Modifier
              )
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceBright, cardShape)
                .border(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant, cardShape)
                .padding(Spacing.large)
                .testTag(DashboardContentTestTags.CURRENT_EVENT_CARD),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Header: Subject, Event Type, and Location
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
      ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
        ) {
          Text(
              text = currentSession.session.subject ?: stringResource(R.string.event_type_other),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
              text = currentSession.session.eventType.label(),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (!currentSession.session.location.isNullOrBlank()) {
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
          ) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.iconSizeSmall),
            )
            Text(
                text = currentSession.session.location,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Single Ring Visualization
      CurrentSessionRing(
          ring = currentSession.ring,
          eventType = currentSession.session.eventType,
          isRecording = currentSession.isRecording,
          intervals = currentSession.intervals,
          now = now,
          modifier = Modifier.padding(vertical = Spacing.small),
      )

      // Remaining Session Duration or Overtime Text below ring
      val remainingText =
          if (currentSession.ring.isOvertime) {
            stringResource(R.string.dashboard_overtime)
          } else {
            val formattedTime = formatDuration(liveSessionRemaining)
            "$formattedTime ${stringResource(R.string.dashboard_until_session_ends)}"
          }
      Text(
          text = remainingText,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
      )

      // Tracking Control Buttons
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(Spacing.small, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (currentSession.canRecord) {
          if (currentSession.isRecording) {
            Button(
                onClick = onPauseTracking,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                shape = RoundedCornerShape(Dimens.cornerMedium),
                contentPadding =
                    PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
                modifier =
                    Modifier.weight(1f, fill = false)
                        .testTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON),
            ) {
              Icon(
                  imageVector = Icons.Default.Pause,
                  contentDescription = null,
                  modifier = Modifier.size(Dimens.iconSizeSmall),
              )
              Spacer(modifier = Modifier.width(Spacing.extraSmall))
              Text(
                  text = stringResource(R.string.dashboard_pause_tracking_time),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            }
          } else {
            Button(
                onClick = onStartTracking,
                enabled = !currentSession.isBlockedByOtherRunning,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                shape = CircleShape,
                contentPadding =
                    PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
                modifier =
                    Modifier.weight(1f, fill = false)
                        .testTag(DashboardContentTestTags.START_TRACKING_BUTTON),
            ) {
              Icon(
                  imageVector = Icons.Default.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(Dimens.iconSizeSmall),
              )
              Spacer(modifier = Modifier.width(Spacing.extraSmall))
              Text(
                  text = stringResource(R.string.dashboard_start_tracking_time),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Button(
            onClick = onEndEvent,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
            modifier = Modifier.testTag(DashboardContentTestTags.END_EVENT_BUTTON),
        ) {
          Text(
              text = stringResource(R.string.dashboard_end_event),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Untracked Helper Message for untracked personal sessions
      if (!currentSession.canRecord && currentSession.session.isClickable) {
        Text(
            text = stringResource(R.string.dashboard_untracked_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT),
        )
      }

      // Tasks Checklist Section (if tasks exist)
      if (currentSession.tasks.isNotEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.TASKS_CONTAINER),
            verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
            horizontalAlignment = Alignment.Start,
        ) {
          Text(
              text = stringResource(R.string.dashboard_tasks_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
          )
          Column(
              modifier =
                  Modifier.fillMaxWidth()
                      .heightIn(max = Dimens.currentSessionTasksMaxHeight)
                      .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(Spacing.small),
          ) {
            currentSession.tasks.forEachIndexed { index, task ->
              TaskCheckRow(
                  text = task.text,
                  isCompleted = task.isCompleted,
                  onToggle = { onToggleTask(index) },
                  checkboxTag = DashboardContentTestTags.taskCheckbox(index),
                  modifier = Modifier.testTag(DashboardContentTestTags.taskItem(index)),
              )
            }
          }
        }
      }
    }
  }
}

/** Describes a calculated arc segment around the session ring. */
private data class RingArcSegment(
    val startAngle: Float,
    val sweepAngle: Float,
    val isFocus: Boolean,
)

/** Computes arc segments around the session ring based on logged intervals or active status. */
private fun calculateRingSegments(
    ring: RingState,
    now: Instant,
    isRecording: Boolean,
    intervals: List<StudyInterval>,
): List<RingArcSegment> {
  val startsAt = ring.sessionStartsAt
  val endsAt = ring.sessionEndsAt
  if (!endsAt.isAfter(startsAt)) return emptyList()

  val totalMillis =
      Duration.between(startsAt, endsAt).toMillis().coerceAtLeast(Dimens.MIN_DURATION_MILLIS)
  val effectiveNow = minOf(now, endsAt)
  if (effectiveNow.isBefore(startsAt)) return emptyList()

  val segments = mutableListOf<RingArcSegment>()

  fun addSegment(from: Instant, to: Instant, isFocus: Boolean) {
    val clampedFrom = maxOf(from, startsAt)
    val clampedTo = minOf(to, effectiveNow)
    if (clampedTo.isAfter(clampedFrom)) {
      val startOffsetMillis =
          Duration.between(startsAt, clampedFrom).toMillis().coerceAtLeast(Dimens.ZERO_MILLIS)
      val durationMillis =
          Duration.between(clampedFrom, clampedTo).toMillis().coerceAtLeast(Dimens.ZERO_MILLIS)
      val startAngle =
          Dimens.RING_START_ANGLE_DEG +
              (Dimens.RING_FULL_SWEEP_DEG * startOffsetMillis.toFloat() / totalMillis.toFloat())
      val sweepAngle = Dimens.RING_FULL_SWEEP_DEG * durationMillis.toFloat() / totalMillis.toFloat()
      if (sweepAngle > Dimens.ZERO_SWEEP_ANGLE) {
        segments.add(RingArcSegment(startAngle, sweepAngle, isFocus))
      }
    }
  }

  if (intervals.isNotEmpty()) {
    var lastTime = startsAt
    for (interval in intervals) {
      val intStart = interval.startedAt
      val intEnd = interval.endedAt ?: effectiveNow

      if (intStart.isAfter(lastTime)) {
        addSegment(lastTime, intStart, isFocus = false)
      }
      if (intEnd.isAfter(intStart)) {
        addSegment(intStart, intEnd, isFocus = true)
      }
      lastTime = maxOf(lastTime, intEnd)
    }
    if (effectiveNow.isAfter(lastTime)) {
      addSegment(lastTime, effectiveNow, isFocus = false)
    }
  } else {
    if (isRecording) {
      addSegment(startsAt, effectiveNow, isFocus = true)
    } else {
      var segStart = startsAt
      var mode = RingMode.STUDYING
      var segDuration = ring.breakFrequency

      while (segStart.isBefore(effectiveNow)) {
        val segEnd = minOf(segStart.plus(segDuration), effectiveNow)
        addSegment(segStart, segEnd, isFocus = false)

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
  }

  return segments
}

/**
 * Single Ring visualization composable.
 *
 * Renders focus periods (solid arcs) and break/paused periods (dashed/striped arcs) around the
 * single session ring based on logged study intervals.
 */
@Composable
fun CurrentSessionRing(
    ring: RingState,
    eventType: EventType,
    isRecording: Boolean,
    modifier: Modifier = Modifier,
    intervals: List<StudyInterval> = emptyList(),
    now: Instant = Instant.now(),
) {
  val isDarkTheme = isSystemInDarkTheme()
  val progressArcColor = eventColor(eventType, darkTheme = !isDarkTheme)
  val trackBackgroundColor =
      eventColor(eventType, darkTheme = isDarkTheme).copy(alpha = Dimens.RING_TRACK_OPACITY)
  val accessibilityLabel =
      "${ring.mode.name}, ${(ring.progress * Dimens.PERCENTAGE_FACTOR).toInt()}%"

  val liveSegmentRemaining =
      if (ring.isOvertime) {
        Duration.between(ring.sessionEndsAt, now).coerceAtLeast(Duration.ZERO)
      } else {
        Duration.between(now, ring.segmentEndsAt).coerceAtLeast(Duration.ZERO)
      }

  Box(
      modifier =
          modifier
              .size(Dimens.currentSessionRingSize)
              .testTag(DashboardContentTestTags.CURRENT_EVENT_RING)
              .semantics { contentDescription = accessibilityLabel },
      contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokeWidthPx = Dimens.currentSessionRingStrokeWidth.toPx()
      val dashLengthPx = Dimens.currentSessionRingDashLength.toPx()
      val arcSize = size.minDimension - strokeWidthPx
      val topLeftOffset = strokeWidthPx / Dimens.ARC_HALF_DIVISOR

      // Draw outer background track arc
      drawArc(
          color = trackBackgroundColor,
          startAngle = Dimens.RING_START_ANGLE_DEG,
          sweepAngle = Dimens.RING_FULL_SWEEP_DEG,
          useCenter = false,
          topLeft = Offset(topLeftOffset, topLeftOffset),
          size = Size(arcSize, arcSize),
          style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
      )

      // Draw each focus / break segment around the single session ring
      val segments = calculateRingSegments(ring, now, isRecording, intervals)
      segments.forEach { segment ->
        val pathEffect =
            if (segment.isFocus) null
            else
                PathEffect.dashPathEffect(
                    floatArrayOf(dashLengthPx, dashLengthPx),
                    Dimens.DASH_PHASE_ZERO,
                )

        drawArc(
            color = progressArcColor,
            startAngle = segment.startAngle,
            sweepAngle = segment.sweepAngle,
            useCenter = false,
            topLeft = Offset(topLeftOffset, topLeftOffset),
            size = Size(arcSize, arcSize),
            style =
                Stroke(
                    width = strokeWidthPx,
                    cap = StrokeCap.Butt,
                    pathEffect = pathEffect,
                ),
        )
      }
    }

    // Center timer content
    Column(
        modifier = Modifier.widthIn(max = Dimens.currentSessionRingCenterTextMaxWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
      if (ring.isOvertime) {
        Text(
            text = stringResource(R.string.dashboard_overtime),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = formatDuration(liveSegmentRemaining),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.dashboard_past_planned_end),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = Dimens.MAX_SUBTITLE_LINES,
        )
      } else {
        val titleText =
            if (ring.mode == RingMode.BREAK) stringResource(R.string.dashboard_break_time)
            else stringResource(R.string.dashboard_time_to_focus)
        val subtitleText =
            if (ring.mode == RingMode.BREAK)
                stringResource(R.string.dashboard_until_next_focus_period)
            else stringResource(R.string.dashboard_until_next_break)

        Text(
            text = titleText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = formatDuration(liveSegmentRemaining),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = Dimens.MAX_SUBTITLE_LINES,
        )
      }
    }
  }
}

/** Formats java.time.Duration into MM:SS or H:MM:SS format. */
private fun formatDuration(duration: Duration): String {
  val totalSeconds = duration.seconds.coerceAtLeast(Dimens.ZERO_MILLIS)
  val hours = totalSeconds / Dimens.SECONDS_PER_HOUR
  val minutes = (totalSeconds % Dimens.SECONDS_PER_HOUR) / Dimens.SECONDS_PER_MINUTE
  val seconds = totalSeconds % Dimens.SECONDS_PER_MINUTE
  return if (hours > Dimens.ZERO_MILLIS) {
    String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
  }
}

/** Displays the planned sessions for the day. */
@Composable
private fun DashboardDayCard(
    sessions: List<DashboardSession>,
    modifier: Modifier = Modifier,
    onEventCardClick: (String) -> Unit = {},
) {
  DashboardCard(
      testTag = DashboardContentTestTags.YOUR_DAY_CARD,
      clickLabel = stringResource(R.string.dashboard_your_day),
      onClick = null,
      modifier = modifier,
  ) {
    Text(
        text = stringResource(R.string.dashboard_your_day),
        style = CardTitleTextStyle,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(DashboardContentTestTags.YOUR_DAY_TITLE),
    )
    // Empty day: a centred message instead of session rows.
    if (sessions.isEmpty()) {
      Text(
          text = stringResource(R.string.dashboard_no_sessions),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.EMPTY_DAY),
      )
    } else {
      // One outlined row per session, in the order received.
      Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        sessions.forEachIndexed { index, session ->
          DashboardSessionRow(
              session = session,
              index = index,
              onClick = if (session.isClickable) ({ onEventCardClick(session.id) }) else null,
          )
        }
      }
    }
  }
}

/** Applies the shared dashboard card surface and content spacing. */
@Composable
private fun DashboardCard(
    testTag: String,
    clickLabel: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.medium),
    content: @Composable ColumnScope.() -> Unit,
) {
  val cardShape = RoundedCornerShape(Dimens.cornerLarge)
  Box(modifier = modifier.fillMaxWidth().testTag(testTag)) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest, cardShape)
                .border(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant, cardShape)
                .padding(Spacing.large),
        verticalArrangement = verticalArrangement,
        content = content,
    )
    if (onClick != null) {
      // Tap layer over the content; clipped so the ripple follows the rounded corners.
      Box(
          modifier =
              Modifier.matchParentSize().clip(cardShape).clickable(onClick = onClick).semantics {
                contentDescription = clickLabel
              },
      )
    }
  }
}

/** Shows one planned session with its time range, location, subject, and event type. */
@Composable
private fun DashboardSessionRow(
    session: DashboardSession,
    index: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
  val tileShape = RoundedCornerShape(Dimens.cornerMedium)
  val backgroundColor = session.eventType.color
  val contentColor = session.eventType.onColor
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .clip(tileShape)
              .let { if (onClick != null) it.clickable(onClick = onClick) else it }
              .background(backgroundColor, tileShape)
              .padding(Spacing.medium)
              .testTag(DashboardContentTestTags.sessionItem(index)),
      horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // Left: time range displayed as start_time - end_time, and location with pin icon under the
    // times.
    Column(
        modifier = Modifier.width(Dimens.sessionTimeRangeColumnWidth),
        verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
    ) {
      Text(
          text = session.timeRange,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = contentColor,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionTime(index)),
      )
      if (!session.location.isNullOrBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
        ) {
          Icon(
              imageVector = Icons.Outlined.LocationOn,
              contentDescription = null,
              tint = contentColor,
              modifier = Modifier.size(Dimens.iconSizeSmall),
          )
          Text(
              text = session.location,
              style = MaterialTheme.typography.bodySmall,
              color = contentColor,
              modifier = Modifier.testTag(DashboardContentTestTags.sessionLocation(index)),
          )
        }
      }
    }
    // Right: subject in bold and event type label, left-aligned in the remaining row space.
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
    ) {
      Text(
          text = session.subject ?: stringResource(R.string.event_type_other),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = contentColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionSubject(index)),
      )
      Text(
          text = session.eventType.label(),
          style = MaterialTheme.typography.labelSmall,
          color = contentColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionType(index)),
      )
    }
  }
}

/** Displays the dashboard's study statistics and placeholder hint. */
@Composable
private fun DashboardStatsCard(
    stats: DashboardStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val emptyValue = stringResource(R.string.dashboard_stat_empty_value)
  DashboardCard(
      testTag = DashboardContentTestTags.STATS_CARD,
      clickLabel = stringResource(R.string.dashboard_your_stats),
      onClick = onClick,
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(Spacing.large),
  ) {
    Text(
        text = stringResource(R.string.dashboard_your_stats),
        style = CardTitleTextStyle,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(DashboardContentTestTags.STATS_TITLE),
    )
    // Top: two tiles side by side; intrinsic height keeps them equally tall.
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_average_daily),
          value = stats.averageDailyStudyTime ?: emptyValue,
          testTag = DashboardContentTestTags.STAT_AVERAGE_DAILY,
          modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_total_sessions),
          value = stats.totalSessions ?: emptyValue,
          testTag = DashboardContentTestTags.STAT_TOTAL_SESSIONS,
          modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }
    // Below: one full-width tile.
    DashboardStatTile(
        label = stringResource(R.string.dashboard_stat_average_focus),
        value = stats.averageFocusDuration ?: emptyValue,
        testTag = DashboardContentTestTags.STAT_AVERAGE_FOCUS,
        modifier = Modifier.fillMaxWidth(),
    )
    // Hint explaining why the values are still empty (no session data yet).
    Text(
        text = stringResource(R.string.dashboard_stats_placeholder),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(DashboardContentTestTags.STATS_HINT),
    )
    Text(
        text = stringResource(R.string.not_implemented),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Displays one dashboard statistic. */
@Composable
private fun DashboardStatTile(
    label: String,
    value: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
  Column(
      modifier =
          modifier
              .background(
                  MaterialTheme.colorScheme.surfaceContainer,
                  RoundedCornerShape(Dimens.cornerMedium),
              )
              .border(
                  Dimens.borderThin,
                  MaterialTheme.colorScheme.outlineVariant,
                  RoundedCornerShape(Dimens.cornerMedium),
              )
              .padding(Spacing.medium)
              .testTag(testTag),
      verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
  ) {
    // What the statistic is, then its value (or an em dash when missing).
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** Previews current session in Study mode. */
@Preview(showBackground = true)
@Composable
internal fun DashboardCurrentSessionStudyPreview() {
  val now = Instant.now()
  val ring =
      RingState(
          mode = RingMode.STUDYING,
          progress = 0.4f,
          segmentRemaining = Duration.ofMinutes(25),
          sessionRemaining = Duration.ofMinutes(65),
          isOvertime = false,
          segmentEndsAt = now.plus(Duration.ofMinutes(25)),
          sessionEndsAt = now.plus(Duration.ofMinutes(65)),
          sessionStartsAt = now.minus(Duration.ofMinutes(25)),
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )
  val session =
      CurrentSession(
          session = DashboardSession("09:00", "10:30", "Algebra", EventType.STUDY_SESSION, "C01"),
          ring = ring,
          canRecord = true,
          isRecording = true,
          tasks = listOf(EventTask("Solve exercises 12, 13"), EventTask("Read chapter 3")),
      )
  DidYouStudyTheme {
    DashboardContent(
        sessions = emptyList(),
        currentSessions = listOf(session),
    )
  }
}

/** Previews current session in Break mode. */
@Preview(showBackground = true)
@Composable
internal fun DashboardCurrentSessionBreakPreview() {
  val now = Instant.now()
  val ring =
      RingState(
          mode = RingMode.BREAK,
          progress = 0.7f,
          segmentRemaining = Duration.ofMinutes(8),
          sessionRemaining = Duration.ofMinutes(30),
          isOvertime = false,
          segmentEndsAt = now.plus(Duration.ofMinutes(8)),
          sessionEndsAt = now.plus(Duration.ofMinutes(30)),
          sessionStartsAt = now.minus(Duration.ofMinutes(60)),
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )
  val session =
      CurrentSession(
          session =
              DashboardSession("09:00", "10:30", "Physics", EventType.EXERCISE_SESSION, "BC01"),
          ring = ring,
          canRecord = true,
          isRecording = false,
          tasks = listOf(EventTask("Review formulas")),
      )
  DidYouStudyTheme {
    DashboardContent(
        sessions = emptyList(),
        currentSessions = listOf(session),
    )
  }
}

/** Previews current session in Untracked mode. */
@Preview(showBackground = true)
@Composable
internal fun DashboardCurrentSessionUntrackedPreview() {
  val now = Instant.now()
  val ring =
      RingState(
          mode = RingMode.STUDYING,
          progress = 0.5f,
          segmentRemaining = Duration.ofMinutes(15),
          sessionRemaining = Duration.ofMinutes(45),
          isOvertime = false,
          segmentEndsAt = now.plus(Duration.ofMinutes(15)),
          sessionEndsAt = now.plus(Duration.ofMinutes(45)),
          sessionStartsAt = now.minus(Duration.ofMinutes(45)),
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )
  val session =
      CurrentSession(
          session = DashboardSession("14:00", "15:30", "History", EventType.COURSE, "H101"),
          ring = ring,
          canRecord = false,
          isRecording = false,
      )
  DidYouStudyTheme {
    DashboardContent(
        sessions = emptyList(),
        currentSessions = listOf(session),
    )
  }
}

/** Previews current session in Overtime mode. */
@Preview(showBackground = true)
@Composable
internal fun DashboardCurrentSessionOvertimePreview() {
  val now = Instant.now()
  val ring =
      RingState(
          mode = RingMode.STUDYING,
          progress = 1.0f,
          segmentRemaining = Duration.ofMinutes(14),
          sessionRemaining = Duration.ZERO,
          isOvertime = true,
          segmentEndsAt = now,
          sessionEndsAt = now,
          sessionStartsAt = now.minus(Duration.ofHours(1)),
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )
  val session =
      CurrentSession(
          session = DashboardSession("09:00", "10:00", "Analysis I", EventType.STUDY_SESSION),
          ring = ring,
          canRecord = true,
          isRecording = true,
      )
  DidYouStudyTheme {
    DashboardContent(
        sessions = emptyList(),
        currentSessions = listOf(session),
    )
  }
}
