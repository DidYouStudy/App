// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.theme.CardTitleTextStyle
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.color
import com.android.sample.ui.theme.label
import com.android.sample.ui.theme.onColor
import java.time.Duration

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
  const val STAT_FOCUS_SCORE = "dashboard_statFocusScore"
  const val LOADING_INDICATOR = "dashboard_loadingIndicator"
  const val ERROR_CONTAINER = "dashboard_errorContainer"
  const val ERROR_TEXT = "dashboard_errorText"
  const val RETRY_BUTTON = "dashboard_retryButton"
  const val STATS_SELECTOR = "dashboard_statsSelector"
  const val STATS_OPTION_WEEK = "dashboard_statsOptionWeek"
  const val STATS_MORE_OPTIONS = "dashboard_statsMoreOptions"
  const val SUBJECT_STATS = "dashboard_subjectStats"
  const val SUBJECT_PRIORITY = "dashboard_subjectPriority"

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

  /** Tag of the dropdown option of the tracked subject at [index]. */
  fun statsSubjectOption(index: Int) = "dashboard_statsSubjectOption_$index"
}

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
 * Displays today's planned sessions and a card of weekly or per-subject study statistics.
 *
 * @param sessions Sessions planned for today, in display order.
 * @param modifier Modifier applied to the scrollable content column.
 * @param stats Weekly statistics shown in the stats card when no subject is selected.
 * @param onEventCardClick Called when the user taps an event card.
 * @param onMoreStatsClick Called when the user taps "View More Options" in the stats card.
 * @param subjectStats Tracked subjects that can be selected in the stats card.
 * @param onSubjectCardClick Called with the subject when the user taps its statistics.
 */
@Composable
fun DashboardContent(
    sessions: List<DashboardSession>,
    modifier: Modifier = Modifier,
    stats: DashboardStats = DashboardStats(),
    onEventCardClick: (String) -> Unit = {},
    onMoreStatsClick: () -> Unit = {},
    subjectStats: List<DashboardSubjectStat> = emptyList(),
    onSubjectCardClick: (String) -> Unit = {},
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
    DashboardDayCard(sessions, onEventCardClick = onEventCardClick)
    DashboardStatsCard(
        stats = stats,
        subjectStats = subjectStats,
        onSubjectClick = onSubjectCardClick,
        onMoreClick = onMoreStatsClick,
    )
  }
}

/** Displays the planned sessions for the day. */
@Composable
private fun DashboardDayCard(
    sessions: List<DashboardSession>,
    modifier: Modifier = Modifier,
    onEventCardClick: (String) -> Unit = {},
) {
  DashboardCard(testTag = DashboardContentTestTags.YOUR_DAY_CARD, modifier = modifier) {
    DashboardCardTitle(R.string.dashboard_your_day, DashboardContentTestTags.YOUR_DAY_TITLE)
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

/**
 * Displays the study statistics card. A dropdown switches between the whole week and one tracked
 * subject; "View More Options" leads to the detailed statistics.
 *
 * The week is shown by default, and again if the selected subject stops being tracked.
 *
 * @param stats Statistics of the whole week.
 * @param subjectStats Tracked subjects offered by the dropdown.
 * @param onSubjectClick Called with the subject when the user taps its statistics.
 * @param onMoreClick Called when the user taps "View More Options".
 * @param modifier Modifier applied to the card.
 * @param initialSelectedSubject Subject selected when the card first appears, or null for the week.
 */
@Composable
private fun DashboardStatsCard(
    stats: DashboardStats,
    subjectStats: List<DashboardSubjectStat>,
    onSubjectClick: (String) -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialSelectedSubject: String? = null,
) {
  var selectedSubject by rememberSaveable { mutableStateOf(initialSelectedSubject) }
  val selected = subjectStats.firstOrNull { it.subject == selectedSubject }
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
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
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
      DashboardSubjectStats(selected, onClick = { onSubjectClick(selected.subject) })
    }
    FilledTonalButton(
        onClick = onMoreClick,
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
          modifier = Modifier.weight(1f, fill = false),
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
          modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      DashboardStatTile(
          label = stringResource(R.string.dashboard_stat_total_sessions),
          value = stats.totalSessions.orEmptyValue(),
          testTag = DashboardContentTestTags.STAT_TOTAL_SESSIONS,
          modifier = Modifier.weight(1f).fillMaxHeight(),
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
private fun DashboardSubjectStats(subjectStat: DashboardSubjectStat, onClick: () -> Unit) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(onClickLabel = subjectStat.subject, onClick = onClick)
              .testTag(DashboardContentTestTags.SUBJECT_STATS),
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

/** Previews the dashboard populated with sessions, weekly statistics and tracked subjects. */
@Preview(showBackground = true, heightDp = 1000)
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
private fun DashboardStatsCardSubjectSelectedPreview() {
  val subjectStat = DashboardPreviewData.mathematics
  DidYouStudyTheme(dynamicColor = false) {
    DashboardStatsCard(
        stats = DashboardStats(),
        subjectStats = listOf(subjectStat),
        onSubjectClick = {},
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
