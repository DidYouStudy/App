// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.sample.R
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.groupsession.GroupSessionParticipantsSheet
import com.android.sample.ui.navigation.BottomNavigationMenu
import com.android.sample.ui.navigation.NavigationActions
import com.android.sample.ui.navigation.NavigationTestTags
import com.android.sample.ui.navigation.Screen
import com.android.sample.ui.navigation.Tab
import com.android.sample.ui.sharedComponents.AddFabMenu
import com.android.sample.ui.sharedComponents.MainTopAppBar
import com.android.sample.ui.sharedComponents.rememberIsOffline
import com.android.sample.ui.sharedComponents.rememberNotImplementedToast
import com.android.sample.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Stateful dashboard entry point. Observes [DashboardViewModel] state and updates today's sessions
 * at midnight.
 *
 * @param navigationActions optional navigation controller to handle route changes.
 * @param viewModel ViewModel providing the study sessions state.
 * @param onEventClick invoked when selecting the Event option in the floating add menu.
 * @param onGroupSessionClick invoked when selecting the Group Session option in the floating add
 *   menu.
 * @param onEventCardClick invoked when selecting an event card.
 * @param onMoreStatsClick invoked by "View More Options" in the stats card with the selected
 *   subject; when null, a "not implemented" toast is shown.
 */
@Composable
fun DashboardScreen(
    navigationActions: NavigationActions? = null,
    viewModel: DashboardViewModel = dashboardViewModel(),
    onEventClick: () -> Unit = { navigationActions?.navigateTo(Screen.AddEvent) },
    onGroupSessionClick: () -> Unit = { navigationActions?.navigateTo(Screen.AddGroupSession) },
    onEventCardClick: (String, EventKind) -> Unit = { eventId, kind ->
      navigationActions?.navigateTo(Screen.EventDetails(eventId, kind))
    },
    onMoreStatsClick: ((String) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isOffline = rememberIsOffline()
  val lifecycleOwner = LocalLifecycleOwner.current

  // Refresh preferences and schedule midnight date updates whenever the screen is resumed
  DisposableEffect(lifecycleOwner, viewModel) {
    val refreshJob =
        lifecycleOwner.lifecycleScope.launch {
          lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshPreferences()
            while (isActive) {
              delay(uiState.midnightDelay)
              viewModel.updateToday()
            }
          }
        }
    onDispose { refreshJob.cancel() }
  }

  DashboardScreen(
      uiState = uiState,
      onRetry = viewModel::retry,
      navigationActions = navigationActions,
      onEventClick = onEventClick,
      onGroupSessionClick = onGroupSessionClick,
      onEventCardClick = onEventCardClick,
      onStartTracking = viewModel::startRecording,
      onPauseTracking = viewModel::pauseRecording,
      onEndEvent = viewModel::endEvent,
      onStartEventNow = viewModel::startEventNow,
      onToggleTask = viewModel::toggleTask,
      onActionErrorShown = viewModel::clearActionError,
      onParticipantsClick = viewModel::openParticipants,
      onDismissParticipants = viewModel::dismissParticipants,
      onRetryParticipants = viewModel::retryParticipants,
      isOffline = isOffline,
      onMoreStatsClick = onMoreStatsClick,
  )
}

/**
 * Stateless dashboard screen. Displays study sessions and weekly statistics with loading, error,
 * and empty states.
 *
 * @param uiState current dashboard state including sessions, statistics, loading flag, and any
 *   error.
 * @param onRetry invoked when the retry button is pressed in the error state.
 * @param navigationActions optional navigation controller to handle route changes.
 * @param onEventClick invoked when selecting the Event option in the floating add menu.
 * @param onGroupSessionClick invoked when selecting the Group Session option in the floating add
 *   menu.
 * @param onEventCardClick invoked when selecting an event card.
 * @param onStartTracking invoked when starting time tracking for an event.
 * @param onPauseTracking invoked when pausing time tracking for an event.
 * @param onEndEvent invoked when ending an event.
 * @param onToggleTask invoked when toggling task completion status.
 * @param onActionErrorShown invoked after an action error snackbar has finished displaying.
 * @param onRetryParticipants invoked by the roster's Retry button to read failed usernames again.
 * @param snackbarHostState state backing the dashboard's action error snackbar host.
 * @param isOffline whether to show the offline banner under the top bar.
 * @param onMoreStatsClick invoked by "View More Options" in the stats card with the selected
 *   subject; when null, a "not implemented" toast is shown.
 */
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onRetry: () -> Unit = {},
    navigationActions: NavigationActions? = null,
    onEventClick: () -> Unit = { navigationActions?.navigateTo(Screen.AddEvent) },
    onGroupSessionClick: () -> Unit = { navigationActions?.navigateTo(Screen.AddGroupSession) },
    onEventCardClick: (String, EventKind) -> Unit = { eventId, kind ->
      navigationActions?.navigateTo(Screen.EventDetails(eventId, kind))
    },
    onStartTracking: (String) -> Unit = {},
    onPauseTracking: (String) -> Unit = {},
    onEndEvent: (String) -> Unit = {},
    onStartEventNow: (String) -> Unit = {},
    onToggleTask: (String, Int) -> Unit = { _, _ -> },
    onActionErrorShown: () -> Unit = {},
    onParticipantsClick: (String) -> Unit = {},
    onDismissParticipants: () -> Unit = {},
    onRetryParticipants: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    isOffline: Boolean = false,
    onMoreStatsClick: ((String) -> Unit)? = null,
) {
  var pendingEndEventId by remember { mutableStateOf<String?>(null) }
  var pendingStartNowEventId by remember { mutableStateOf<String?>(null) }
  val actionErrorMessage = uiState.actionError?.let { stringResource(it.toMessageRes()) }

  LaunchedEffect(uiState.actionError, actionErrorMessage) {
    if (uiState.actionError != null && actionErrorMessage != null) {
      snackbarHostState.showSnackbar(actionErrorMessage)
      onActionErrorShown()
    }
  }

  Scaffold(
      snackbarHost = {
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.testTag(DashboardContentTestTags.ACTION_ERROR_SNACKBAR),
        )
      },
      topBar = {
        MainTopAppBar(
            isOffline = isOffline,
            title = stringResource(R.string.dashboard_title),
            onProfileClick = { navigationActions?.navigateTo(Screen.Settings) },
        )
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = Tab.Dashboard,
            onTabSelected = { tab -> navigationActions?.navigateTo(tab.destination) },
            modifier = Modifier.testTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU),
        )
      },
      floatingActionButton = {
        AddFabMenu(
            onEventClick = onEventClick,
            onGroupSessionClick = onGroupSessionClick,
            modifier = Modifier.testTag(DashboardContentTestTags.ADD_BUTTON),
        )
      },
      content = { pd ->
        when {
          uiState.isLoading -> {
            Box(
                modifier =
                    Modifier.padding(pd)
                        .fillMaxSize()
                        .testTag(DashboardContentTestTags.LOADING_INDICATOR),
                contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
          uiState.error != null -> {
            Column(
                modifier =
                    Modifier.padding(pd)
                        .fillMaxSize()
                        .testTag(DashboardContentTestTags.ERROR_CONTAINER),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                  text = stringResource(R.string.dashboard_load_sessions_error),
                  style = MaterialTheme.typography.bodyLarge,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag(DashboardContentTestTags.ERROR_TEXT),
              )
              Spacer(modifier = Modifier.height(Spacing.medium))
              Button(
                  onClick = onRetry,
                  modifier = Modifier.testTag(DashboardContentTestTags.RETRY_BUTTON),
              ) {
                Text(text = stringResource(R.string.dashboard_retry_button))
              }
            }
          }
          else -> {
            val notImplemented = rememberNotImplementedToast()
            DashboardContent(
                sessions = uiState.sessions,
                currentSessions = uiState.currentSessions,
                modifier = Modifier.padding(pd),
                onEventCardClick = onEventCardClick,
                onParticipantsClick = onParticipantsClick,
                stats = uiState.stats.toDisplayStats(),
                onMoreStatsClick = { subject ->
                  if (onMoreStatsClick != null) {
                    onMoreStatsClick(subject)
                  } else {
                    notImplemented()
                  }
                },
                subjectStats = uiState.subjectStats,
                onStartTracking = onStartTracking,
                onPauseTracking = onPauseTracking,
                onEndEvent = { eventId -> pendingEndEventId = eventId },
                onStartEventNow = { eventId -> pendingStartNowEventId = eventId },
                onToggleTask = onToggleTask,
            )
          }
        }
      },
  )

  uiState.participantsSheet?.let { sheet ->
    GroupSessionParticipantsSheet(
        state = sheet,
        onDismiss = onDismissParticipants,
        onRetry = onRetryParticipants,
    )
  }

  pendingEndEventId?.let { eventId ->
    AlertDialog(
        onDismissRequest = { pendingEndEventId = null },
        title = { Text(text = stringResource(R.string.dashboard_end_event_dialog_title)) },
        text = { Text(text = stringResource(R.string.dashboard_end_event_dialog_message)) },
        confirmButton = {
          TextButton(
              onClick = {
                onEndEvent(eventId)
                pendingEndEventId = null
              },
              modifier = Modifier.testTag(DashboardContentTestTags.END_EVENT_DIALOG_CONFIRM),
          ) {
            Text(text = stringResource(R.string.dashboard_end_event_dialog_confirm))
          }
        },
        dismissButton = {
          TextButton(
              onClick = { pendingEndEventId = null },
              modifier = Modifier.testTag(DashboardContentTestTags.END_EVENT_DIALOG_CANCEL),
          ) {
            Text(text = stringResource(R.string.dashboard_end_event_dialog_cancel))
          }
        },
        modifier = Modifier.testTag(DashboardContentTestTags.END_EVENT_DIALOG),
    )
  }

  pendingStartNowEventId?.let { eventId ->
    AlertDialog(
        onDismissRequest = { pendingStartNowEventId = null },
        title = { Text(text = stringResource(R.string.dashboard_start_now_dialog_title)) },
        text = {
          Text(
              text =
                  stringResource(
                      R.string.dashboard_start_now_dialog_message,
                      stringResource(R.string.dashboard_current_event),
                  )
          )
        },
        confirmButton = {
          TextButton(
              onClick = {
                onStartEventNow(eventId)
                pendingStartNowEventId = null
              },
              modifier = Modifier.testTag(DashboardContentTestTags.START_NOW_DIALOG_CONFIRM),
          ) {
            Text(text = stringResource(R.string.confirm))
          }
        },
        dismissButton = {
          TextButton(
              onClick = { pendingStartNowEventId = null },
              modifier = Modifier.testTag(DashboardContentTestTags.START_NOW_DIALOG_CANCEL),
          ) {
            Text(text = stringResource(R.string.cancel))
          }
        },
        modifier = Modifier.testTag(DashboardContentTestTags.START_NOW_DIALOG),
    )
  }
}

/** Maps a [DashboardActionError] to its localized user-facing string resource. */
@StringRes
private fun DashboardActionError.toMessageRes(): Int =
    when (this) {
      DashboardActionError.START_RECORDING_FAILED -> R.string.dashboard_error_start_recording
      DashboardActionError.PAUSE_RECORDING_FAILED -> R.string.dashboard_error_pause_recording
      DashboardActionError.END_EVENT_FAILED -> R.string.dashboard_error_end_event
      DashboardActionError.SAVE_TASKS_FAILED -> R.string.dashboard_error_save_tasks
      DashboardActionError.START_EVENT_NOW_FAILED -> R.string.dashboard_error_start_event_now
    }

/** Previews the dashboard screen with sessions, weekly statistics and a tracked subject. */
@Preview(showBackground = true, heightDp = 900)
@Composable
fun DashBoardScreenPreview() {
  DashboardScreen(
      uiState =
          DashboardUiState(
              sessions = DashboardPreviewData.sessions,
              isLoading = false,
              stats = DashboardPreviewData.weekStats,
              subjectStats = DashboardPreviewData.subjects,
          ),
      onEventClick = {},
      onGroupSessionClick = {},
      onEventCardClick = { _, _ -> },
  )
}
