// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.dashboard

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.ui.sharedComponents.TaskCheckRow
import com.android.sample.ui.theme.CardTitleTextStyle
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.color
import com.android.sample.ui.theme.label
import com.android.sample.ui.theme.onColor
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
        key = { page -> currentSessions[page].session.id.ifEmpty { page } },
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

      if (!currentSession.canRecord && currentSession.session.isClickable) {
        Text(
            text = stringResource(R.string.dashboard_untracked_helper),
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
  val canEndEvent = currentSession.session.isClickable
  if (!currentSession.canRecord && !canEndEvent) return

  FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(Spacing.small),
  ) {
    if (currentSession.canRecord) {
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

/**
 * Applies the shared dashboard card surface and content spacing, and makes the whole card tappable
 * when [onClick] is provided.
 *
 * The tap target is a separate layer drawn over the content rather than a `clickable` on the
 * column: `clickable` merges every descendant into one accessibility node, which would make
 * TalkBack read the whole card (every session row) as a single button and hide the inner nodes.
 *
 * @param testTag Tag applied to the card container.
 * @param clickLabel Accessibility label announced for the card's tap target.
 * @param onClick Called when the user taps anywhere on the card, or null if individual elements
 *   handle their own clicks.
 */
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
        modifier = Modifier.weight(WEIGHT_FULL),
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
          modifier = Modifier.weight(WEIGHT_FULL).fillMaxHeight(),
      )
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_total_sessions),
          value = stats.totalSessions ?: emptyValue,
          testTag = DashboardContentTestTags.STAT_TOTAL_SESSIONS,
          modifier = Modifier.weight(WEIGHT_FULL).fillMaxHeight(),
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
