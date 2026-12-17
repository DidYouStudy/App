// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.isSpecified
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.sharedComponents.CompactParticipantsPill
import com.android.sample.ui.sharedComponents.TaskCheckRow
import com.android.sample.ui.theme.CardTitleTextStyle
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.color
import com.android.sample.ui.theme.label
import com.android.sample.ui.theme.pluralLabel
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val TRACKING_TOGGLE_COOLDOWN_MS = 600L
private const val WEIGHT_FULL = 1f
private const val PREVIEW_STUDY_PROGRESS = 0.4f
private const val PREVIEW_BREAK_PROGRESS = 0.7f
private const val PREVIEW_UNTRACKED_PROGRESS = 0.5f
private const val PREVIEW_OVERTIME_PROGRESS = 1.0f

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
    val participantCount: Int? = null,
    val eventKind: EventKind = EventKind.PERSONAL,
    val canStartNow: Boolean = false,
) {
  /** Formatted time range displayed as "start_time - end_time". */
  val timeRange: String
    get() = "$startTime - $endTime"
}

/**
 * Placeholder-friendly stats; null values are shown as an em dash.
 *
 * [focusScoreProgress] is the focus score from 0 to 1, used to fill the ring.
 */
data class DashboardStats(
    val averageDailyStudyTime: String? = null,
    val totalSessions: String? = null,
    val averageFocusDuration: String? = null,
    val focusScorePercent: String? = null,
    val focusScoreProgress: Float? = null,
)

/** Formats a duration as hours and minutes, dropping seconds and a zero hour or minute part. */
@Composable
internal fun formatStatDuration(duration: Duration): String {
  val hours = duration.toHours().toInt()
  val minutes = (duration.toMinutes() % Duration.ofHours(1).toMinutes()).toInt()
  return when {
    hours == 0 -> stringResource(R.string.dashboard_stat_duration_minutes, minutes)
    minutes == 0 -> stringResource(R.string.dashboard_stat_duration_hours, hours)
    else -> stringResource(R.string.dashboard_stat_duration_hours_minutes, hours, minutes)
  }
}

/** Turns weekly or per-subject values into the localized texts shown in the stats card. */
@Composable
internal fun DashboardStatsValues.toDisplayStats(): DashboardStats =
    DashboardStats(
        averageDailyStudyTime = averageDailyStudyTime?.let { formatStatDuration(it) },
        totalSessions =
            totalSessions?.let { pluralStringResource(R.plurals.dashboard_stat_sessions, it, it) },
        averageFocusDuration = averageFocusDuration?.let { formatStatDuration(it) },
        focusScorePercent =
            focusScorePercent?.let { stringResource(R.string.dashboard_stat_percent, it) },
        focusScoreProgress = focusScorePercent?.let { it / FULL_SCORE_PERCENT },
    )

/**
 * Displays today's planned sessions, active current event and a card of weekly or per-subject study
 * statistics.
 *
 * @param sessions Sessions planned for today, in display order.
 * @param modifier Modifier applied to the scrollable content column.
 * @param currentSessions Active current events covering the current time.
 * @param stats Weekly statistics shown in the stats card when no subject is selected.
 * @param onEventCardClick Called when the user taps an event card.
 * @param onMoreStatsClick Called when the user taps "View More Options" in the stats card, with the
 *   selected subject.
 * @param subjectStats Tracked subjects that can be selected in the stats card.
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
    onEventCardClick: (String, EventKind) -> Unit = { _, _ -> },
    onParticipantsClick: (String) -> Unit = {},
    onMoreStatsClick: (String) -> Unit = {},
    subjectStats: List<DashboardSubjectStat> = emptyList(),
    onStartTracking: (String) -> Unit = {},
    onPauseTracking: (String) -> Unit = {},
    onEndEvent: (String) -> Unit = {},
    onToggleTask: (String, Int) -> Unit = { _, _ -> },
    onStartEventNow: (String) -> Unit = {},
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
    DashboardDayCard(
        sessions = sessions,
        onEventCardClick = onEventCardClick,
        onParticipantsClick = onParticipantsClick,
        onStartEventNow = onStartEventNow,
    )
    DashboardStatsCard(
        stats = stats,
        subjectStats = subjectStats,
        onMoreClick = onMoreStatsClick,
    )
  }
}

/** Outer card section containing the "Current event" header and inner swipeable cards. */
@Composable
private fun DashboardCurrentEventSection(
    currentSessions: List<CurrentSession>,
    modifier: Modifier = Modifier,
    onCardClick: (String, EventKind) -> Unit = { _, _ -> },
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
        key = { page -> currentSessions[page].session.id.ifEmpty { page } },
        modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.CURRENT_EVENT_PAGER),
    ) { page ->
      val session = currentSessions[page]
      CurrentSessionCard(
          currentSession = session,
          modifier = Modifier.testTag(DashboardContentTestTags.currentEventCard(page)),
          onCardClick =
              if (session.session.isClickable)
                  ({ onCardClick(session.session.id, session.session.eventKind) })
              else null,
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
                  .semantics { selected = isSelected }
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
  var isTrackingToggleCoolingDown by remember(currentSession.session.id) { mutableStateOf(false) }

  LaunchedEffect(currentSession.ring.sessionEndsAt, currentSession.ring.segmentEndsAt) {
    while (isActive) {
      now = Instant.now()
      delay(1.seconds)
    }
  }

  LaunchedEffect(isTrackingToggleCoolingDown) {
    if (isTrackingToggleCoolingDown) {
      delay(TRACKING_TOGGLE_COOLDOWN_MS)
      isTrackingToggleCoolingDown = false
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
      CurrentSessionHeader(session = currentSession.session)

      CurrentSessionRing(
          ring = currentSession.ring,
          eventType = currentSession.session.eventType,
          isRecording = currentSession.isRecording,
          intervals = currentSession.intervals,
          now = now,
          canRecord = currentSession.canRecord,
          modifier = Modifier.padding(vertical = Spacing.small),
      )

      CurrentSessionRemainingText(
          isOvertime = currentSession.ring.isOvertime,
          liveSessionRemaining = liveSessionRemaining,
      )

      CurrentSessionControls(
          currentSession = currentSession,
          isTrackingToggleCoolingDown = isTrackingToggleCoolingDown,
          onStartTracking = {
            isTrackingToggleCoolingDown = true
            onStartTracking()
          },
          onPauseTracking = {
            isTrackingToggleCoolingDown = true
            onPauseTracking()
          },
          onEndEvent = onEndEvent,
      )

      if (!currentSession.canRecord && currentSession.session.eventKind == EventKind.PERSONAL) {
        val helperText =
            when (currentSession.untrackedReason) {
              UntrackedReason.EVENT_TYPE ->
                  stringResource(
                      R.string.dashboard_untracked_event_type_helper,
                      currentSession.session.eventType.pluralLabel(),
                  )
              UntrackedReason.SUBJECT,
              null -> stringResource(R.string.dashboard_untracked_helper)
            }
        Text(
            text = helperText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT),
        )
      }

      if (currentSession.tasks.isNotEmpty()) {
        CurrentSessionTasksSection(
            tasks = currentSession.tasks,
            onToggleTask = onToggleTask,
        )
      }
    }
  }
}

/** Displays the subject, event type, and optional location in the current-session card header. */
@Composable
private fun CurrentSessionHeader(session: DashboardSession) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small),
      verticalAlignment = Alignment.Top,
  ) {
    Column(
        modifier = Modifier.weight(WEIGHT_FULL),
        verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
    ) {
      Text(
          text = session.subject ?: stringResource(R.string.event_type_other),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = session.eventType.label(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (!session.location.isNullOrBlank()) {
      Row(
          modifier = Modifier.weight(WEIGHT_FULL, fill = false),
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
            text = session.location,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** Displays the remaining session duration or Overtime label below the ring. */
@Composable
private fun CurrentSessionRemainingText(
    isOvertime: Boolean,
    liveSessionRemaining: Duration,
) {
  val context = LocalContext.current
  val remainingText =
      if (isOvertime) {
        stringResource(R.string.dashboard_overtime)
      } else {
        val formattedTime = formatDuration(liveSessionRemaining, context)
        "$formattedTime ${stringResource(R.string.dashboard_until_session_ends)}"
      }
  Text(
      text = remainingText,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
  )
}

/** Displays wrapping tracking and end-event control buttons for personal current sessions. */
@Composable
private fun CurrentSessionControls(
    currentSession: CurrentSession,
    isTrackingToggleCoolingDown: Boolean,
    onStartTracking: () -> Unit,
    onPauseTracking: () -> Unit,
    onEndEvent: () -> Unit,
) {
  val canEndEvent = currentSession.session.eventKind == EventKind.PERSONAL
  val showTrackingToggle = currentSession.canRecord || currentSession.isRecording
  if (!showTrackingToggle && !canEndEvent) return

  FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(Spacing.small),
  ) {
    if (showTrackingToggle) {
      TrackingToggleButton(
          isRecording = currentSession.isRecording,
          isBlockedByOtherRunning = currentSession.isBlockedByOtherRunning,
          isCoolingDown = isTrackingToggleCoolingDown,
          onStartTracking = onStartTracking,
          onPauseTracking = onPauseTracking,
      )
    }
    if (canEndEvent) {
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
            textAlign = TextAlign.Center,
        )
      }
    }
  }
}

/** Displays the Start or Pause time-tracking button with double-tap cooldown protection. */
@Composable
private fun TrackingToggleButton(
    isRecording: Boolean,
    isBlockedByOtherRunning: Boolean,
    isCoolingDown: Boolean,
    onStartTracking: () -> Unit,
    onPauseTracking: () -> Unit,
) {
  if (isRecording) {
    Button(
        onClick = { if (!isCoolingDown) onPauseTracking() },
        enabled = !isCoolingDown,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        shape = RoundedCornerShape(Dimens.cornerMedium),
        contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
        modifier = Modifier.testTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON),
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
          textAlign = TextAlign.Center,
      )
    }
  } else {
    Button(
        onClick = { if (!isCoolingDown) onStartTracking() },
        enabled = !isBlockedByOtherRunning && !isCoolingDown,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.small),
        modifier = Modifier.testTag(DashboardContentTestTags.START_TRACKING_BUTTON),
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
          textAlign = TextAlign.Center,
      )
    }
  }
}

/** Displays the scrollable task checklist section on a current-session card. */
@Composable
private fun CurrentSessionTasksSection(
    tasks: List<EventTask>,
    onToggleTask: (Int) -> Unit,
) {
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
      tasks.forEachIndexed { index, task ->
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

/**
 * Empty state of the "Your day" card: a rounded surface box saying that no events are planned and
 * hinting at the "+" button. Grows vertically with large font scales instead of clipping.
 */
@Composable
private fun DashboardEmptyDayBox(modifier: Modifier = Modifier) {
  Column(
      modifier =
          modifier
              .fillMaxWidth()
              .heightIn(min = Dimens.yourDayEmptyMinHeight)
              .clip(RoundedCornerShape(Dimens.cornerMedium))
              .background(MaterialTheme.colorScheme.surfaceContainer)
              .padding(Spacing.medium)
              .testTag(DashboardContentTestTags.EMPTY_DAY),
      verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        text = stringResource(R.string.dashboard_no_sessions),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(DashboardContentTestTags.EMPTY_DAY_TITLE),
    )
    Text(
        text = stringResource(R.string.dashboard_no_sessions_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(DashboardContentTestTags.EMPTY_DAY_HINT),
    )
  }
}

/** Displays the planned sessions for the day in a vertical timeline layout. */
@Composable
internal fun DashboardDayCard(
    sessions: List<DashboardSession>,
    modifier: Modifier = Modifier,
    onEventCardClick: (String, EventKind) -> Unit = { _, _ -> },
    onParticipantsClick: (String) -> Unit = {},
    onStartEventNow: (String) -> Unit = {},
) {
  DashboardCard(testTag = DashboardContentTestTags.YOUR_DAY_CARD, modifier = modifier) {
    DashboardCardTitle(R.string.dashboard_your_day, DashboardContentTestTags.YOUR_DAY_TITLE)
    // Empty day: a rounded info box instead of timeline rows.
    if (sessions.isEmpty()) {
      DashboardEmptyDayBox()
    } else {
      // Inter-row spacing lives on non-last cards so the vertical timeline rail stays continuous.
      Column(modifier = Modifier.fillMaxWidth()) {
        sessions.forEachIndexed { index, session ->
          val trailingSlot: (@Composable () -> Unit)? =
              when {
                session.participantCount != null -> ({
                      CompactParticipantsPill(
                          participantCount = session.participantCount,
                          onClick = { onParticipantsClick(session.id) },
                          height = Dimens.sessionParticipantsPillHeight,
                          modifier =
                              Modifier.testTag(
                                  DashboardContentTestTags.sessionParticipantsPill(index)
                              ),
                      )
                    })
                session.canStartNow -> ({
                      StartNowPillButton(
                          onClick = { onStartEventNow(session.id) },
                          modifier =
                              Modifier.testTag(
                                  DashboardContentTestTags.sessionStartNowButton(index)
                              ),
                      )
                    })
                else -> null
              }
          DashboardSessionRow(
              session = session,
              index = index,
              isFirst = index == 0,
              isLast = index == sessions.lastIndex,
              onClick =
                  if (session.isClickable) ({ onEventCardClick(session.id, session.eventKind) })
                  else null,
              trailingContent = trailingSlot,
          )
        }
      }
    }
  }
}

/** Compact primary pill button shown on upcoming personal events to start them immediately. */
@Composable
private fun StartNowPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      onClick = onClick,
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      modifier = modifier.heightIn(min = Dimens.cornerPill).semantics { role = Role.Button },
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
    ) {
      Text(
          text = stringResource(R.string.dashboard_start_now),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          softWrap = false,
      )
    }
  }
}

/**
 * Applies the shared dashboard card surface and content spacing. Elements inside the card handle
 * their own clicks.
 *
 * @param testTag Tag applied to the card container.
 */
@Composable
private fun DashboardCard(
    testTag: String,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.medium),
    content: @Composable ColumnScope.() -> Unit,
) {
  val cardShape = RoundedCornerShape(Dimens.cornerLarge)
  Column(
      modifier =
          modifier
              .fillMaxWidth()
              .testTag(testTag)
              .background(MaterialTheme.colorScheme.surfaceContainerLowest, cardShape)
              .border(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant, cardShape)
              .padding(Spacing.large),
      verticalArrangement = verticalArrangement,
      content = content,
  )
}

/** Displays the title of a dashboard card. */
@Composable
private fun DashboardCardTitle(@StringRes title: Int, testTag: String) {
  Text(
      text = stringResource(title),
      style = CardTitleTextStyle,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.testTag(testTag),
  )
}

/** Returns the value, or the localized em dash when it is missing. */
@Composable
private fun String?.orEmptyValue(): String =
    this ?: stringResource(R.string.dashboard_stat_empty_value)

/**
 * Shows one planned session as a timeline row: stacked start/end times on the left, a continuous
 * vertical timeline rail with an event-type colored dot in the middle, and a neutral outlined
 * session card on the right with an optional bottom-right [trailingContent] slot.
 */
@Composable
internal fun DashboardSessionRow(
    session: DashboardSession,
    index: Int,
    modifier: Modifier = Modifier,
    isFirst: Boolean = true,
    isLast: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
  val timeStyle = MaterialTheme.typography.bodyMedium
  val dotColor = session.eventType.color
  val lineColor = MaterialTheme.colorScheme.outlineVariant
  val density = LocalDensity.current

  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .height(IntrinsicSize.Min)
              .testTag(DashboardContentTestTags.sessionItem(index)),
      verticalAlignment = Alignment.Top,
  ) {
    // Left: startTime stacked directly above endTime, right-aligned next to the rail.
    Column(
        modifier =
            Modifier.widthIn(min = Dimens.sessionTimelineTimeMinWidth)
                .padding(top = Spacing.extraSmall, end = Spacing.small)
                .testTag(DashboardContentTestTags.sessionTime(index)),
        horizontalAlignment = Alignment.End,
    ) {
      Text(
          text = session.startTime,
          style = timeStyle,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionStartTime(index)),
      )
      Text(
          text = session.endTime,
          style = timeStyle,
          fontWeight = FontWeight.Normal,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionEndTime(index)),
      )
    }

    // Middle: continuous vertical timeline line + darker event-type colored dot centered on times.
    Canvas(
        modifier =
            Modifier.width(Dimens.sessionTimelineRailWidth)
                .fillMaxHeight()
                .testTag(DashboardContentTestTags.sessionTimelineRail(index)),
    ) {
      val centerX = size.width / 2f
      val dotRadius = Dimens.sessionTimelineDotSize.toPx() / 2f
      val strokeWidth = Dimens.sessionTimelineLineWidth.toPx()
      val gap = Dimens.sessionTimelineDotGap.toPx()
      val lineHeight = timeStyle.lineHeight.takeIf { it.isSpecified } ?: timeStyle.fontSize
      val dotCenterY =
          with(density) { Spacing.extraSmall.toPx() + lineHeight.toPx() }
              .coerceIn(dotRadius, (size.height - dotRadius).coerceAtLeast(dotRadius))

      // Line segment above the dot (omitted on the first row).
      if (!isFirst) {
        val topEndY = (dotCenterY - dotRadius - gap).coerceAtLeast(0f)
        if (topEndY > 0f) {
          drawLine(
              color = lineColor,
              start = Offset(centerX, 0f),
              end = Offset(centerX, topEndY),
              strokeWidth = strokeWidth,
              cap = StrokeCap.Butt,
          )
        }
      }

      // Line segment below the dot extending across inter-row spacing and down the last card.
      val bottomStartY = dotCenterY + dotRadius + gap
      if (bottomStartY < size.height) {
        drawLine(
            color = lineColor,
            start = Offset(centerX, bottomStartY),
            end = Offset(centerX, size.height),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
      }

      drawCircle(
          color = dotColor,
          radius = dotRadius,
          center = Offset(centerX, dotCenterY),
      )
    }

    // Right: neutral outlined session card; inter-row spacing is applied below non-last cards.
    val tileShape = RoundedCornerShape(Dimens.cornerMedium)
    Column(
        modifier =
            Modifier.weight(WEIGHT_FULL)
                .padding(
                    start = Spacing.small,
                    bottom = if (isLast) Dimens.noPadding else Spacing.small,
                )
                .clip(tileShape)
                .let { if (onClick != null) it.clickable(onClick = onClick) else it }
                .background(MaterialTheme.colorScheme.surfaceContainer, tileShape)
                .border(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant, tileShape)
                .padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
    ) {
      // Subject spans full card width, single line with ellipsis on overflow.
      Text(
          text = session.subject ?: stringResource(R.string.event_type_other),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Start,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag(DashboardContentTestTags.sessionSubject(index)),
      )
      // Event type + optional location on the left; optional trailing slot anchored bottom-right.
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(Spacing.small),
      ) {
        Column(
            modifier = Modifier.weight(WEIGHT_FULL),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
        ) {
          Text(
              text = session.eventType.label(),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Start,
              modifier = Modifier.testTag(DashboardContentTestTags.sessionType(index)),
          )
          if (!session.location.isNullOrBlank()) {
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
                  text = session.location,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.testTag(DashboardContentTestTags.sessionLocation(index)),
              )
            }
          }
        }
        if (trailingContent != null) {
          trailingContent()
        }
      }
    }
  }
}

/**
 * Displays the study statistics card. A dropdown switches between the whole week and one tracked
 * subject; when a subject is selected, "View More Options" leads to its detailed statistics.
 *
 * The week is shown by default, and again if the selected subject stops being tracked; the
 * selection is then forgotten, even if the subject is tracked again later.
 *
 * @param stats Statistics of the whole week.
 * @param subjectStats Tracked subjects offered by the dropdown.
 * @param onMoreClick Called when the user taps "View More Options" with the selected subject.
 * @param modifier Modifier applied to the card.
 * @param initialSelectedSubject Subject selected when the card first appears, or null for the week.
 */
@Composable
private fun DashboardStatsCard(
    stats: DashboardStats,
    subjectStats: List<DashboardSubjectStat>,
    onMoreClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialSelectedSubject: String? = null,
) {
  var selectedSubject by rememberSaveable { mutableStateOf(initialSelectedSubject) }
  val selected = subjectStats.firstOrNull { it.subject == selectedSubject }
  // Forget a subject that is no longer tracked, so tracking it again does not bring it back.
  LaunchedEffect(selected, selectedSubject) { if (selected == null) selectedSubject = null }
  DashboardCard(
      testTag = DashboardContentTestTags.STATS_CARD,
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(Spacing.large),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      DashboardCardTitle(R.string.dashboard_your_stats, DashboardContentTestTags.STATS_TITLE)
      Box(modifier = Modifier.weight(WEIGHT_FULL), contentAlignment = Alignment.CenterEnd) {
        DashboardStatsSelector(
            selectedSubject = selected?.subject,
            subjects = subjectStats.map { it.subject },
            onSelect = { selectedSubject = it },
        )
      }
    }
    if (selected == null) {
      DashboardWeekStats(stats)
    } else {
      DashboardSubjectStats(selected)
      FilledTonalButton(
          onClick = { onMoreClick(selected.subject) },
          modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.STATS_MORE_OPTIONS),
      ) {
        Text(text = stringResource(R.string.dashboard_stats_more_options))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.padding(start = Spacing.small).size(Dimens.iconSizeSmall),
        )
      }
    }
  }
}

/**
 * Dropdown choosing which statistics the card shows.
 *
 * @param selectedSubject The subject shown, or null for the whole week.
 * @param subjects Tracked subjects offered below the week option.
 * @param onSelect Called with the chosen subject, or null for the whole week.
 */
@Composable
private fun DashboardStatsSelector(
    selectedSubject: String?,
    subjects: List<String>,
    onSelect: (String?) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val weekLabel = stringResource(R.string.dashboard_stats_general)
  Box {
    FilledTonalButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(DashboardContentTestTags.STATS_SELECTOR),
    ) {
      Text(
          text = selectedSubject ?: weekLabel,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(WEIGHT_FULL, fill = false),
      )
      Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null)
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      val select: (String?) -> Unit = {
        expanded = false
        onSelect(it)
      }
      DashboardStatsOption(weekLabel, DashboardContentTestTags.STATS_OPTION_WEEK) { select(null) }
      subjects.forEachIndexed { index, subject ->
        DashboardStatsOption(subject, DashboardContentTestTags.statsSubjectOption(index)) {
          select(subject)
        }
      }
    }
  }
}

/** One entry of the statistics dropdown. */
@Composable
private fun DashboardStatsOption(label: String, testTag: String, onClick: () -> Unit) {
  DropdownMenuItem(
      text = { Text(label) },
      onClick = onClick,
      modifier = Modifier.testTag(testTag),
  )
}

/** Displays the statistic tiles, with a hint while there is no counted session this week. */
@Composable
private fun DashboardWeekStats(stats: DashboardStats) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
    DashboardFocusScore(stats)
    // Then: two tiles side by side; intrinsic height keeps them equally tall.
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_average_daily),
          value = stats.averageDailyStudyTime.orEmptyValue(),
          testTag = DashboardContentTestTags.STAT_AVERAGE_DAILY,
          modifier = Modifier.weight(WEIGHT_FULL).fillMaxHeight(),
      )
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_total_sessions),
          value = stats.totalSessions.orEmptyValue(),
          testTag = DashboardContentTestTags.STAT_TOTAL_SESSIONS,
          modifier = Modifier.weight(WEIGHT_FULL).fillMaxHeight(),
      )
    }
    // Below: one full-width tile.
    DashboardStatTile(
        label = stringResource(R.string.dashboard_stat_average_focus),
        value = stats.averageFocusDuration.orEmptyValue(),
        testTag = DashboardContentTestTags.STAT_AVERAGE_FOCUS,
        modifier = Modifier.fillMaxWidth(),
    )
    // Hint explaining why the values are still empty (no session counted this week).
    if (stats.totalSessions == null) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(Spacing.small),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconSizeSmall),
        )
        Text(
            text = stringResource(R.string.dashboard_stats_placeholder),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(DashboardContentTestTags.STATS_HINT),
        )
      }
    }
  }
}

/** Highlights the focus score with a ring filled according to the score. */
@Composable
private fun DashboardFocusScore(stats: DashboardStats) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .background(
                  MaterialTheme.colorScheme.primaryContainer,
                  RoundedCornerShape(Dimens.cornerLarge),
              )
              .padding(Spacing.large)
              .testTag(DashboardContentTestTags.STAT_FOCUS_SCORE),
      horizontalArrangement = Arrangement.spacedBy(Spacing.large),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(contentAlignment = Alignment.Center) {
      CircularProgressIndicator(
          progress = { stats.focusScoreProgress ?: EMPTY_RING_PROGRESS },
          modifier = Modifier.size(Dimens.statsFocusRingSize),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surface,
          strokeWidth = Dimens.statsFocusRingStroke,
      )
      Text(
          text = withSmallUnits(stats.focusScorePercent.orEmptyValue()),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
    Column {
      Text(
          text = stringResource(R.string.dashboard_stat_focus_score),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      Text(
          text = stringResource(R.string.dashboard_stat_focus_score_caption),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

/**
 * Shrinks the units of a formatted value (such as "h", "min" or "%") while keeping the font, so the
 * figures stand out. A value without digits, such as the em dash, is left unchanged.
 */
@Composable
private fun withSmallUnits(value: String): AnnotatedString {
  val unitStyle = SpanStyle(fontSize = MaterialTheme.typography.bodyMedium.fontSize)
  val hasDigits = value.any { it.isDigit() }
  return buildAnnotatedString {
    append(value)
    if (hasDigits) {
      value.forEachIndexed { index, char ->
        if (!char.isDigit()) addStyle(unitStyle, index, index + 1)
      }
    }
  }
}

/** Displays a tracked subject's statistics and priority. */
@Composable
private fun DashboardSubjectStats(subjectStat: DashboardSubjectStat) {
  Column(
      modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.SUBJECT_STATS),
      verticalArrangement = Arrangement.spacedBy(Spacing.medium),
  ) {
    DashboardWeekStats(subjectStat.stats.toDisplayStats())
    DashboardSubjectPriority(subjectStat.priority)
  }
}

/** Shows the subject's saved priority in an outlined label, or an em dash if none was saved. */
@Composable
private fun DashboardSubjectPriority(priority: SubjectPriority?) {
  Row(
      modifier = Modifier.fillMaxWidth().testTag(DashboardContentTestTags.SUBJECT_PRIORITY),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = stringResource(R.string.dashboard_stat_priority),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text =
            priority
                ?.let {
                  stringResource(
                      R.string.dashboard_stat_priority_value,
                      it.value,
                      SubjectPriority.MAX,
                  )
                }
                .orEmptyValue(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.border(
                    Dimens.borderThin,
                    MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(Dimens.cornerSmall),
                )
                .padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
    )
  }
}

/**
 * Displays one dashboard statistic, with its label at the top and its value pinned to the bottom,
 * so values line up across side-by-side tiles even when only one label wraps.
 */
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
                  MaterialTheme.colorScheme.surfaceContainerHighest,
                  RoundedCornerShape(Dimens.cornerMedium),
              )
              .padding(Spacing.medium)
              .testTag(testTag),
      verticalArrangement = Arrangement.SpaceBetween,
  ) {
    // What the statistic is, then its value (or an em dash when missing).
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = Spacing.extraSmall),
    )
    Text(
        text = withSmallUnits(value),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** Value of a full focus score, used to turn a percentage into ring progress. */
private const val FULL_SCORE_PERCENT = 100f

/** Ring progress shown while there is no focus score. */
private const val EMPTY_RING_PROGRESS = 0f

/** Sample values shared by the dashboard previews. */
internal object DashboardPreviewData {
  val sessions =
      listOf(
          DashboardSession("09:00", "10:30", "Mathematics"),
          DashboardSession("14:00", "15:30", "Physics"),
      )
  val weekStats =
      DashboardStatsValues(
          averageDailyStudyTime = Duration.ofMinutes(90),
          totalSessions = 5,
          averageFocusDuration = Duration.ofMinutes(45),
          focusScorePercent = 82,
      )
  val mathematics =
      DashboardSubjectStat(
          subject = "Mathematics",
          stats =
              DashboardStatsValues(
                  averageDailyStudyTime = Duration.ofMinutes(30),
                  totalSessions = 2,
                  averageFocusDuration = Duration.ofMinutes(45),
                  focusScorePercent = 75,
              ),
          priority = SubjectPriority(4),
      )
  val subjects = listOf(mathematics, DashboardSubjectStat("Physics"))
}

/** Previews current session in Study mode. */
@Preview(showBackground = true)
@Composable
internal fun DashboardCurrentSessionStudyPreview() {
  val now = Instant.now()
  val ring =
      RingState(
          mode = RingMode.STUDYING,
          progress = PREVIEW_STUDY_PROGRESS,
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
          progress = PREVIEW_BREAK_PROGRESS,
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
          progress = PREVIEW_UNTRACKED_PROGRESS,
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
          progress = PREVIEW_OVERTIME_PROGRESS,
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

/** Previews the dashboard populated with sessions, weekly statistics and tracked subjects. */
@Preview(showBackground = true)
@Composable
private fun DashboardContentWithSessionsPreview() {
  DidYouStudyTheme(dynamicColor = false) {
    DashboardContent(
        sessions = DashboardPreviewData.sessions,
        stats = DashboardPreviewData.weekStats.toDisplayStats(),
        subjectStats = DashboardPreviewData.subjects,
    )
  }
}

/** Previews the stats card with a tracked subject selected in its dropdown. */
@Preview(showBackground = true)
@Composable
internal fun DashboardStatsCardSubjectSelectedPreview() {
  val subjectStat = DashboardPreviewData.mathematics
  DidYouStudyTheme(dynamicColor = false) {
    DashboardStatsCard(
        stats = DashboardStats(),
        subjectStats = listOf(subjectStat),
        onMoreClick = {},
        initialSelectedSubject = subjectStat.subject,
    )
  }
}

/** Previews the dashboard with no planned sessions. */
@Preview(showBackground = true)
@Composable
private fun DashboardContentWithoutSessionsPreview() {
  DidYouStudyTheme(dynamicColor = false) { DashboardContent(sessions = emptyList()) }
}

private val yourDayPreviewSessions =
    listOf(
        DashboardSession(
            id = "preview-1",
            startTime = "08:15",
            endTime = "10:00",
            subject = "Advanced Statistical Mechanics and Computational Modelling",
            eventType = EventType.COURSE,
            location = "CO 020",
        ),
        DashboardSession(
            id = "preview-2",
            startTime = "10:15",
            endTime = "12:00",
            subject = "Linear Algebra II",
            eventType = EventType.STUDY_SESSION,
            location = "BC 420",
            participantCount = 4,
            eventKind = EventKind.GROUP_SESSION,
        ),
        DashboardSession(
            id = "preview-3",
            startTime = "14:00",
            endTime = "16:00",
            subject = "Software Engineering",
            eventType = EventType.LAB,
            location = null,
        ),
    )

/** Previews the "Your day" timeline card in light and dark mode with mixed session types. */
@Preview(name = "Your day – Light", showBackground = true)
@Preview(
    name = "Your day – Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DashboardDayCardPreview() {
  DidYouStudyTheme(dynamicColor = false) { DashboardDayCard(sessions = yourDayPreviewSessions) }
}

/** Previews the empty "Your day" card in light and dark mode. */
@Preview(name = "Your day empty – Light", showBackground = true)
@Preview(
    name = "Your day empty – Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
internal fun DashboardDayCardEmptyPreview() {
  DidYouStudyTheme(dynamicColor = false) { DashboardDayCard(sessions = emptyList()) }
}
