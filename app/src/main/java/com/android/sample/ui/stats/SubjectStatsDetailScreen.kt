// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.stats

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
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
  const val DIFFICULTY = "subjectStats_difficulty"
  const val DIFFICULTY_VALUE = "subjectStats_difficultyValue"
  const val FEEDBACK = "subjectStats_feedback"
  const val FEEDBACK_VALUE = "subjectStats_feedbackValue"

  /** Tag of the chip of the week starting on [monday]. */
  fun weekChip(monday: LocalDate) = "subjectStats_weekChip_$monday"

  /** Tag of the focus ring of the session with [eventId]. */
  fun sessionRing(eventId: String) = "subjectStats_ring_$eventId"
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
 */
@Composable
fun SubjectStatsDetailScreen(
    subject: String,
    onBackClick: () -> Unit,
    viewModel: SubjectStatsDetailViewModel = subjectStatsDetailViewModel(subject),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  SubjectStatsDetailContent(
      uiState = uiState,
      onBackClick = onBackClick,
      onSelectWeek = viewModel::selectWeek,
      onRetry = viewModel::retry,
      isOffline = rememberIsOffline(),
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
 * Stateless subject detail statistics screen: a top bar with the subject, the week chips, the focus
 * rings of the selected week, and the perceived difficulty and text feedback sections.
 *
 * @param uiState what to show.
 * @param onBackClick called when the user taps the back button.
 * @param onSelectWeek called with the Monday of the tapped week chip.
 * @param onRetry called when the user taps Retry after a load error.
 * @param isOffline whether to show the offline banner under the top bar.
 * @param zoneId time zone used to show the day of each session.
 */
@Composable
fun SubjectStatsDetailContent(
    uiState: SubjectStatsDetailUiState,
    onBackClick: () -> Unit,
    onSelectWeek: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    isOffline: Boolean = false,
    zoneId: ZoneId = ZoneId.systemDefault(),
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
            SessionsSection(uiState, zoneId)
            InfoCard(
                title = stringResource(R.string.subject_stats_difficulty_title),
                value = uiState.perceivedDifficulty,
                placeholder = stringResource(R.string.subject_stats_difficulty_placeholder),
                cardTag = SubjectStatsDetailTestTags.DIFFICULTY,
                valueTag = SubjectStatsDetailTestTags.DIFFICULTY_VALUE,
            )
            InfoCard(
                title = stringResource(R.string.subject_stats_feedback_title),
                value = uiState.aiFeedback,
                placeholder = stringResource(R.string.subject_stats_feedback_placeholder),
                cardTag = SubjectStatsDetailTestTags.FEEDBACK,
                valueTag = SubjectStatsDetailTestTags.FEEDBACK_VALUE,
            )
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

/** The loading indicator, the empty-week message, or the rings of the selected week. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionsSection(uiState: SubjectStatsDetailUiState, zoneId: ZoneId) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
    Text(
        text = stringResource(R.string.subject_stats_sessions_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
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
          FlowRow(
              modifier = Modifier.fillMaxWidth().testTag(SubjectStatsDetailTestTags.SESSIONS),
              horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
              verticalArrangement = Arrangement.spacedBy(Spacing.large),
          ) {
            uiState.sessions.forEach { SessionRing(it, zoneId) }
          }
    }
  }
}

/** One session: a ring filled to its focus score, the day, and its actual and planned focus. */
@Composable
private fun SessionRing(session: SessionFocusStat, zoneId: ZoneId) {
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
  Column(
      modifier =
          Modifier.width(Dimens.subjectStatsRingItemWidth)
              .testTag(SubjectStatsDetailTestTags.sessionRing(session.eventId))
              .semantics(mergeDescendants = true) { contentDescription = description },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
  ) {
    Box(contentAlignment = Alignment.Center) {
      CircularProgressIndicator(
          progress = { session.focusScorePercent / FULL_PERCENT },
          modifier = Modifier.size(Dimens.statsFocusRingSize),
          color = eventColor(session.eventType),
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
          strokeWidth = Dimens.statsFocusRingStroke,
      )
      Text(
          text = stringResource(R.string.dashboard_stat_percent, session.focusScorePercent),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
      )
    }
    Text(text = day, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    Text(
        text = focus,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** A titled card showing [value], or [placeholder] while there is none yet. */
@Composable
private fun InfoCard(
    title: String,
    value: String?,
    placeholder: String,
    cardTag: String,
    valueTag: String,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(cardTag),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
  ) {
    Column(
        modifier = Modifier.padding(Spacing.large),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(Spacing.extraSmall))
      Text(
          text = value ?: placeholder,
          style = MaterialTheme.typography.bodyLarge,
          modifier = Modifier.testTag(valueTag),
      )
    }
  }
}

/** Sample state for the previews: a week with two sessions and no AI output yet. */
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
