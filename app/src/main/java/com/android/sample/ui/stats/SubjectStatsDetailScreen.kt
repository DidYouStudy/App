// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.stats

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.R
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.EventType
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.stats.SessionFocusStat
import com.android.sample.ui.dashboard.formatStatDuration
import com.android.sample.ui.sharedComponents.SecondaryMediumTopAppBar
import com.android.sample.ui.sharedComponents.rememberIsOffline
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.eventColor
import com.android.sample.ui.theme.label
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Test tags of the subject detail statistics screen. */
object SubjectStatsDetailTestTags {
  const val LOADING = "subjectStats_loading"
  const val ERROR = "subjectStats_error"
  const val RETRY_BUTTON = "subjectStats_retry"
  const val SIGNED_OUT = "subjectStats_signedOut"
  const val WEEK_CHIPS = "subjectStats_weekChips"
  const val EMPTY_WEEK = "subjectStats_emptyWeek"
  const val SESSIONS = "subjectStats_sessions"
  const val OVERVIEW = "subjectStats_overview"
  const val OVERVIEW_PERCENT = "subjectStats_overviewPercent"
  const val OVERVIEW_STUDIED = "subjectStats_overviewStudied"
  const val OVERVIEW_PLANNED = "subjectStats_overviewPlanned"

  /** Tag of the chip of the week starting on [monday]. */
  fun weekChip(monday: LocalDate) = "subjectStats_weekChip_$monday"

  /** Tag of the focus ring (top row) of the session with [eventId]. */
  fun sessionRing(eventId: String) = "subjectStats_ring_$eventId"

  /** Tag of the card of the session with [eventId]. */
  fun sessionCard(eventId: String) = "subjectStats_card_$eventId"

  /** Tag of the feedback text of the session with [eventId]. */
  fun sessionFeedback(eventId: String) = "subjectStats_feedback_$eventId"
}

/** Progress of a full ring. */
private const val FULL_PERCENT = 100f

/**
 * Stateful entry point of the subject detail statistics screen. Observes the
 * [SubjectStatsDetailViewModel] of [subject].
 *
 * @param subject the tracked subject to show.
 * @param onBackClick called when the user taps the back button.
 * @param viewModel ViewModel providing the screen state, scoped to the navigation entry so the
 *   selected week survives rotation.
 * @param onEventClick called with the event id of the tapped session card.
 */
@Composable
fun SubjectStatsDetailScreen(
    subject: String,
    onBackClick: () -> Unit,
    viewModel: SubjectStatsDetailViewModel = subjectStatsDetailViewModel(subject),
    onEventClick: (String) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  SubjectStatsDetailContent(
      uiState = uiState,
      onBackClick = onBackClick,
      onSelectWeek = viewModel::selectWeek,
      onRetry = viewModel::retry,
      isOffline = rememberIsOffline(),
      onEventClick = onEventClick,
  )
}

/** Returns the subject detail ViewModel of [subject], backed by the app's shared repositories. */
@Composable
fun subjectStatsDetailViewModel(subject: String): SubjectStatsDetailViewModel =
    viewModel(
        key = "$SUBJECT_VIEW_MODEL_KEY_PREFIX$subject",
        factory =
            SubjectStatsDetailViewModelFactory(
                subject = subject,
                authRepository = AuthRepositoryProvider.getRepository(LocalContext.current),
                preferencesRepository = PreferencesRepositoryProvider.getRepository(),
            ),
    )

private const val SUBJECT_VIEW_MODEL_KEY_PREFIX = "subject_stats_detail_"

/**
 * Stateless subject detail statistics screen: a top bar with the subject, the week chips, the
 * overview of the selected week, and one clickable card per session with its focus ring and the
 * student's text feedback, or a placeholder when none was left.
 *
 * @param uiState what to show.
 * @param onBackClick called when the user taps the back button.
 * @param onSelectWeek called with the Monday of the tapped week chip.
 * @param onRetry called when the user taps Retry after a load error.
 * @param isOffline whether to show the offline banner under the top bar.
 * @param zoneId time zone used to show the day of each session.
 * @param onEventClick called with the event id of the tapped session card.
 */
@Composable
fun SubjectStatsDetailContent(
    uiState: SubjectStatsDetailUiState,
    onBackClick: () -> Unit,
    onSelectWeek: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    isOffline: Boolean = false,
    zoneId: ZoneId = ZoneId.systemDefault(),
    onEventClick: (String) -> Unit = {},
) {
  Scaffold(
      topBar = {
        SecondaryMediumTopAppBar(
            title = uiState.subject,
            onBackClick = onBackClick,
            isOffline = isOffline,
        )
      },
      content = { padding ->
        if (uiState.isSignedOut) {
          CenteredText(
              text = stringResource(R.string.subject_stats_signed_out),
              tag = SubjectStatsDetailTestTags.SIGNED_OUT,
              modifier = Modifier.padding(padding),
          )
        } else {
          Column(
              modifier =
                  Modifier.padding(padding)
                      .fillMaxSize()
                      .verticalScroll(rememberScrollState())
                      .padding(Spacing.large),
              verticalArrangement = Arrangement.spacedBy(Spacing.large),
          ) {
            if (uiState.error != null) ErrorBlock(onRetry)
            WeekChips(uiState.weeks, uiState.selectedWeek, onSelectWeek)
            if (uiState.sessions.isNotEmpty() && !uiState.isLoading) {
              WeeklyOverviewCard(uiState.sessions)
            }
            SessionsSection(uiState, zoneId, onEventClick)
          }
        }
      },
  )
}

/** Shows [text] in the middle of the screen. */
@Composable
private fun CenteredText(text: String, tag: String, modifier: Modifier = Modifier) {
  Box(
      modifier = modifier.fillMaxSize().padding(Spacing.large),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(tag),
    )
  }
}

/** Explains that loading failed and offers to try again; the last sessions stay visible below. */
@Composable
private fun ErrorBlock(onRetry: () -> Unit) {
  Column(
      modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.ERROR),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(Spacing.medium),
  ) {
    Text(
        text = stringResource(R.string.subject_stats_load_error),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    Button(
        onClick = onRetry,
        modifier = Modifier.testTag(SubjectStatsDetailTestTags.RETRY_BUTTON),
    ) {
      Text(text = stringResource(R.string.subject_stats_retry_button))
    }
  }
}

/** Horizontally scrollable chips, one per offered week, with [selectedWeek] highlighted. */
@Composable
private fun WeekChips(
    weeks: List<LocalDate>,
    selectedWeek: LocalDate,
    onSelectWeek: (LocalDate) -> Unit,
) {
  val locale = LocalConfiguration.current.locales[0]
  LazyRow(
      modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.WEEK_CHIPS),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small),
  ) {
    items(weeks, key = { it.toString() }) { monday ->
      val range = weekRangeLabel(monday, locale)
      val description = stringResource(R.string.subject_stats_week_chip_description, range)
      FilterChip(
          selected = monday == selectedWeek,
          onClick = { onSelectWeek(monday) },
          label = { Text(text = range) },
          modifier =
              Modifier.testTag(SubjectStatsDetailTestTags.weekChip(monday)).semantics {
                contentDescription = description
              },
      )
    }
  }
}

/** Formats the days of the week starting on [monday], for example "26 Oct – 1 Nov". */
@Composable
private fun weekRangeLabel(monday: LocalDate, locale: Locale): String {
  val format = DateTimeFormatter.ofPattern(DAY_MONTH_PATTERN, locale)
  return stringResource(
      R.string.subject_stats_week_range,
      format.format(monday),
      format.format(monday.plusDays(DAYS_TO_SUNDAY)),
  )
}

private const val DAY_MONTH_PATTERN = "d MMM"
private const val DAY_WITH_NAME_PATTERN = "EEE d MMM"
private const val DAYS_TO_SUNDAY = 6L

/**
 * The loading indicator, the empty-week message, or the session cards of the selected week. Tapping
 * a card calls [onEventClick] with its event id.
 */
@Composable
private fun SessionsSection(
    uiState: SubjectStatsDetailUiState,
    zoneId: ZoneId,
    onEventClick: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
    Text(
        text = stringResource(R.string.subject_stats_sessions_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    when {
      uiState.isLoading ->
          Box(
              modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.LOADING),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
      uiState.isEmptyWeek ->
          Text(
              text = stringResource(R.string.subject_stats_empty_week),
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.testTag(SubjectStatsDetailTestTags.EMPTY_WEEK),
          )
      else ->
          Column(
              modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.SESSIONS),
              verticalArrangement = Arrangement.spacedBy(Spacing.medium),
          ) {
            uiState.sessions.forEach {
              SessionCard(
                  session = it,
                  feedback = uiState.sessionFeedback[it.eventId],
                  zoneId = zoneId,
                  onClick = { onEventClick(it.eventId) },
              )
            }
          }
    }
  }
}

/**
 * Overview of the week: a ring of the total actual focus over the total ideal focus, the time
 * studied, the time planned and the number of sessions.
 */
@Composable
private fun WeeklyOverviewCard(sessions: List<SessionFocusStat>) {
  val studied = sessions.fold(Duration.ZERO) { total, it -> total + it.actualFocus }
  val planned = sessions.fold(Duration.ZERO) { total, it -> total + it.idealFocus }
  val percent = overviewPercent(studied, planned)
  val count = sessions.size
  Card(
      modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.OVERVIEW),
      shape = RoundedCornerShape(Dimens.subjectStatsCardCorner),
      colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
  ) {
    Row(
        modifier = Modifier.padding(Spacing.large),
        horizontalArrangement = Arrangement.spacedBy(Spacing.large),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      FocusRing(
          percent = percent,
          color = MaterialTheme.colorScheme.primary,
          size = Dimens.statsFocusRingSize,
          stroke = Dimens.statsFocusRingStroke,
          textStyle = MaterialTheme.typography.titleMedium,
          textTag = SubjectStatsDetailTestTags.OVERVIEW_PERCENT,
      )
      Column(verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
        Text(
            text = stringResource(R.string.subject_stats_overview_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text =
                stringResource(
                    R.string.subject_stats_overview_studied,
                    formatStatDuration(studied),
                ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(SubjectStatsDetailTestTags.OVERVIEW_STUDIED),
        )
        Text(
            text =
                stringResource(
                    R.string.subject_stats_overview_planned,
                    formatStatDuration(planned),
                    pluralStringResource(R.plurals.dashboard_stat_sessions, count, count),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(SubjectStatsDetailTestTags.OVERVIEW_PLANNED),
        )
      }
    }
  }
}

/** Percentage of [planned] that was [studied], from 0 to 100, or 0 when nothing was planned. */
internal fun overviewPercent(studied: Duration, planned: Duration): Int =
    if (planned.isZero) 0
    else (studied.toMillis() * FULL_PERCENT.toLong() / planned.toMillis()).toInt().coerceIn(0, 100)

/**
 * One session: its ring, day, actual and planned focus and event type, then its feedback block
 * below a divider. The feedback is the student's text [feedback], or a placeholder when none was
 * left. Tapping anywhere on the card calls [onClick].
 */
@Composable
private fun SessionCard(
    session: SessionFocusStat,
    feedback: String?,
    zoneId: ZoneId,
    onClick: () -> Unit,
) {
  val locale = LocalConfiguration.current.locales[0]
  val day =
      DateTimeFormatter.ofPattern(DAY_WITH_NAME_PATTERN, locale)
          .withZone(zoneId)
          .format(session.startsAt)
  val focus =
      stringResource(
          R.string.subject_stats_focus_of_planned,
          formatStatDuration(session.actualFocus),
          formatStatDuration(session.idealFocus),
      )
  val description =
      stringResource(R.string.subject_stats_ring_description, session.focusScorePercent, day, focus)
  val color = eventColor(session.eventType)
  OutlinedCard(
      onClick = onClick,
      modifier =
          Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.sessionCard(session.eventId)),
      shape = RoundedCornerShape(Dimens.subjectStatsCardCorner),
      colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      border =
          BorderStroke(Dimens.subjectStatsCardBorder, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
        modifier =
            Modifier.padding(Spacing.large)
                .testTag(SubjectStatsDetailTestTags.sessionRing(session.eventId))
                .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      FocusRing(
          percent = session.focusScorePercent,
          color = color,
          size = Dimens.subjectStatsSessionRingSize,
          stroke = Dimens.subjectStatsSessionRingStroke,
          textStyle = MaterialTheme.typography.labelLarge,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = day,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = focus,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(shape = CircleShape, color = color.copy(alpha = PILL_ALPHA)) {
        Text(
            text = session.eventType.label(),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
        )
      }
    }
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = Spacing.large),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA),
    )
    Column(
        modifier = Modifier.padding(horizontal = Spacing.large, vertical = Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
    ) {
      Text(
          text = stringResource(R.string.subject_stats_feedback_label).uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
          text = feedback ?: stringResource(R.string.subject_stats_feedback_placeholder),
          style = MaterialTheme.typography.bodyMedium,
          color =
              if (feedback == null) MaterialTheme.colorScheme.onSurfaceVariant
              else MaterialTheme.colorScheme.onSurface,
          // Kept as its own semantics node, so the clickable card does not absorb it.
          modifier =
              Modifier.testTag(SubjectStatsDetailTestTags.sessionFeedback(session.eventId))
                  .semantics(mergeDescendants = true) {},
      )
    }
  }
}

/** A round progress ring filled to [percent] with the percentage written in its middle. */
@Composable
private fun FocusRing(
    percent: Int,
    color: Color,
    size: Dp,
    stroke: Dp,
    textStyle: TextStyle,
    textTag: String? = null,
) {
  Box(contentAlignment = Alignment.Center) {
    CircularProgressIndicator(
        progress = { percent / FULL_PERCENT },
        modifier = Modifier.size(size),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeWidth = stroke,
        strokeCap = StrokeCap.Round,
    )
    Text(
        text = stringResource(R.string.dashboard_stat_percent, percent),
        style = textStyle,
        fontWeight = FontWeight.Bold,
        modifier = if (textTag == null) Modifier else Modifier.testTag(textTag),
    )
  }
}

private const val PILL_ALPHA = 0.25f
private const val DIVIDER_ALPHA = 0.6f

/** Sample state for the previews: a week with two sessions. */
private fun previewState(): SubjectStatsDetailUiState {
  val monday = LocalDate.parse("2026-10-26")
  val start = Instant.parse("2026-10-26T08:00:00Z")
  fun stat(id: String, offsetDays: Long, actualMinutes: Long, score: Int) =
      SessionFocusStat(
          eventId = id,
          subject = "Algebra",
          eventType = EventType.STUDY_SESSION,
          startsAt = start.plus(Duration.ofDays(offsetDays)),
          planned = Duration.ofHours(1),
          idealFocus = Duration.ofMinutes(50),
          actualFocus = Duration.ofMinutes(actualMinutes),
          focusScorePercent = score,
      )
  return SubjectStatsDetailUiState(
      subject = "Algebra",
      weeks = List(4) { monday.minusWeeks(it.toLong()) },
      selectedWeek = monday,
      sessions = listOf(stat("a", 0, 50, 100), stat("b", 1, 25, 50)),
      isLoading = false,
  )
}

/** Light preview of the subject detail screen. */
@Preview(showBackground = true, heightDp = 800)
@Composable
fun SubjectStatsDetailLightPreview() {
  DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
    SubjectStatsDetailContent(
        uiState = previewState(),
        onBackClick = {},
        onSelectWeek = {},
        onRetry = {},
        zoneId = ZoneId.of("UTC"),
    )
  }
}

/** Dark preview of the subject detail screen. */
@Preview(showBackground = true, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SubjectStatsDetailDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
    SubjectStatsDetailContent(
        uiState = previewState(),
        onBackClick = {},
        onSelectWeek = {},
        onRetry = {},
        zoneId = ZoneId.of("UTC"),
    )
  }
}
