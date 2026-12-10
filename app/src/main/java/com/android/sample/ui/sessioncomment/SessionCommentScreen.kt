// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.sample.R
import com.android.sample.model.studylog.StudyLogLimits
import com.android.sample.ui.eventplanning.EVENT_DATE_PATTERN
import com.android.sample.ui.eventplanning.EVENT_TIME_PATTERN
import com.android.sample.ui.sharedComponents.PillActionButton
import com.android.sample.ui.sharedComponents.SecondaryMediumTopAppBar
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Test tags for the Session comment screen. */
object SessionCommentScreenTestTags {
  const val SCREEN = "sessionCommentScreen"
  const val TITLE = "sessionCommentTitle"
  const val BACK_BUTTON = "sessionCommentBackButton"
  const val LOADING = "sessionCommentLoading"
  const val CONTEXT_LINE = "sessionCommentContextLine"
  const val FOCUS_CARD = "sessionCommentFocusCard"
  const val FOCUS_TIME = "sessionCommentFocusTime"
  const val PLANNED_TIME = "sessionCommentPlannedTime"
  const val NO_FOCUS_TIME = "sessionCommentNoFocusTime"
  const val FIELD = "sessionCommentField"
  const val COUNTER = "sessionCommentCounter"
  const val DICTATE_BUTTON = "sessionCommentDictateButton"
  const val SAVE_BUTTON = "sessionCommentSaveButton"
  const val CANCEL_BUTTON = "sessionCommentCancelButton"
  const val SAVE_ERROR = "sessionCommentSaveError"
  const val LOAD_ERROR = "sessionCommentLoadError"
  const val DISCARD_DIALOG = "sessionCommentDiscardDialog"
  const val DISCARD_CONFIRM = "sessionCommentDiscardConfirm"
  const val DISCARD_KEEP_EDITING = "sessionCommentDiscardKeepEditing"
  const val SNACKBAR = "sessionCommentSnackbar"
}

/**
 * Session comment screen: loads [eventId], shows its focus time, and lets the user write or dictate
 * a comment. Leaving with unsaved changes asks for confirmation first.
 *
 * @param eventId ID of the personal event to comment on.
 * @param onNavigateBack invoked when the user leaves without saving.
 * @param onSaved invoked once after a successful save.
 * @param viewModel loads the event and saves the comment.
 * @param zone time zone used to format the event's date and times.
 */
@Composable
fun SessionCommentScreen(
    eventId: String,
    onNavigateBack: () -> Unit = {},
    onSaved: () -> Unit = {},
    viewModel: SessionCommentViewModel = sessionCommentViewModel(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
  // While a save runs, leaving is ignored: the write may still land, so "Discard" would be wrong.
  val leave: () -> Unit = {
    when {
      state.isSaving -> Unit
      state.hasUnsavedChanges -> showDiscardDialog = true
      else -> onNavigateBack()
    }
  }
  BackHandler(onBack = leave)

  val snackbarHostState = remember { SnackbarHostState() }
  val unavailableMessage = stringResource(R.string.session_comment_dictation_unavailable)
  val scope = rememberCoroutineScope()
  // Replaces the visible message instead of queueing: repeated taps show one snackbar, not a chain.
  val showMessage: (String) -> Unit = { message ->
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message)
    }
  }
  val dictate =
      rememberDictationLauncher(
          onText = viewModel::onDictationResult,
          onUnavailable = { showMessage(unavailableMessage) },
      )

  LaunchedEffect(eventId) { viewModel.load(eventId) }
  val truncatedMessage =
      pluralStringResource(
          R.plurals.session_comment_dictation_truncated,
          StudyLogLimits.COMMENT,
          StudyLogLimits.COMMENT,
      )
  LaunchedEffect(state.isDictationTruncated) {
    if (state.isDictationTruncated) {
      viewModel.onDictationTruncationShown()
      // Shown in the screen scope: clearing the flag restarts this effect, which would cancel it.
      showMessage(truncatedMessage)
    }
  }
  LaunchedEffect(state.isSaved) {
    if (state.isSaved) {
      viewModel.onSavedHandled()
      onSaved()
    }
  }

  SessionCommentStateless(
      state = state,
      zone = zone,
      showDiscardDialog = showDiscardDialog,
      snackbarHostState = snackbarHostState,
      onDraftChange = viewModel::onDraftChange,
      onDictate = dictate,
      onSave = viewModel::save,
      onBack = leave,
      onDiscardConfirm = {
        showDiscardDialog = false
        onNavigateBack()
      },
      onDiscardDismiss = { showDiscardDialog = false },
  )
}

/**
 * Stateless Session comment layout, driven entirely by its parameters.
 *
 * @param state what to display.
 * @param modifier modifier applied to the screen scaffold.
 * @param zone time zone used to format the event's date and times.
 * @param showDiscardDialog whether the "Discard changes?" dialog is shown.
 * @param snackbarHostState host for transient messages (voice input unavailable).
 * @param onDraftChange called with the new field text.
 * @param onDictate called when the Dictate button is tapped.
 * @param onSave called when Save is tapped.
 * @param onBack called by the back arrow and Cancel.
 * @param onDiscardConfirm called when the user confirms discarding the draft.
 * @param onDiscardDismiss called when the user keeps editing.
 */
@Composable
internal fun SessionCommentStateless(
    state: SessionCommentUiState,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
    showDiscardDialog: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onDraftChange: (String) -> Unit = {},
    onDictate: () -> Unit = {},
    onSave: () -> Unit = {},
    onBack: () -> Unit = {},
    onDiscardConfirm: () -> Unit = {},
    onDiscardDismiss: () -> Unit = {},
) {
  Scaffold(
      // The activity is edge-to-edge: without this, the keyboard covers Save, Cancel and the
      // cursor instead of shrinking the screen.
      modifier = modifier.imePadding().testTag(SessionCommentScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      snackbarHost = {
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.testTag(SessionCommentScreenTestTags.SNACKBAR),
        )
      },
      topBar = {
        SecondaryMediumTopAppBar(
            title = stringResource(R.string.session_comment_title),
            onBackClick = onBack,
            backButtonDescription = stringResource(R.string.session_comment_back_description),
            backButtonTestTag = SessionCommentScreenTestTags.BACK_BUTTON,
            titleTestTag = SessionCommentScreenTestTags.TITLE,
        )
      },
  ) { padding ->
    Column(
        modifier =
            Modifier.padding(padding)
                .fillMaxSize()
                .padding(horizontal = Dimens.screenHorizontalPadding),
    ) {
      Box(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.Center,
      ) {
        when {
          state.isLoading ->
              CircularProgressIndicator(
                  modifier = Modifier.testTag(SessionCommentScreenTestTags.LOADING),
              )
          state.loadError != null ->
              Text(
                  text =
                      stringResource(
                          if (state.loadError == SessionCommentError.NO_SIGNED_IN_USER) {
                            R.string.session_comment_error_signed_out
                          } else {
                            R.string.session_comment_error_load
                          }
                      ),
                  modifier = Modifier.testTag(SessionCommentScreenTestTags.LOAD_ERROR),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
              )
          else -> SessionCommentEditor(state, zone, onDraftChange, onDictate)
        }
      }
      SessionCommentActions(state, onSave, onBack)
    }
  }
  if (showDiscardDialog) {
    AlertDialog(
        onDismissRequest = onDiscardDismiss,
        modifier = Modifier.testTag(SessionCommentScreenTestTags.DISCARD_DIALOG),
        title = { Text(stringResource(R.string.session_comment_discard_title)) },
        text = { Text(stringResource(R.string.session_comment_discard_text)) },
        confirmButton = {
          TextButton(
              onClick = onDiscardConfirm,
              modifier = Modifier.testTag(SessionCommentScreenTestTags.DISCARD_CONFIRM),
          ) {
            Text(stringResource(R.string.session_comment_discard_confirm))
          }
        },
        dismissButton = {
          TextButton(
              onClick = onDiscardDismiss,
              modifier = Modifier.testTag(SessionCommentScreenTestTags.DISCARD_KEEP_EDITING),
          ) {
            Text(stringResource(R.string.session_comment_discard_keep))
          }
        },
    )
  }
}

/**
 * Field text and cursor for the comment, kept in step with [draft], the ViewModel's text.
 *
 * Works like the String overload of OutlinedTextField (the field always shows [draft]), with one
 * difference: when [draft] changes from outside the field (dictation), the cursor moves to the end,
 * as after keyboard dictation. The String overload would leave it where it was.
 *
 * @return the value to show and the handler for the field's changes.
 */
@Composable
private fun rememberDraftField(
    draft: String,
    onDraftChange: (String) -> Unit,
): Pair<TextFieldValue, (TextFieldValue) -> Unit> {
  var field by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
  var lastDraft by remember { mutableStateOf(draft) }
  if (draft != lastDraft) {
    lastDraft = draft
    // A change the field did not type itself: show it with the cursor at the end.
    if (draft != field.text) field = TextFieldValue(draft, TextRange(draft.length))
  }
  // An edit the ViewModel rejected (the cap) shows the ViewModel's text; the cursor is coerced.
  val shown = if (field.text == draft) field else field.copy(text = draft)
  return shown to
      { value: TextFieldValue ->
        field = value
        onDraftChange(value.text)
      }
}

/** Shows the scrollable comment editor after the session loads. */
@Composable
private fun SessionCommentEditor(
    state: SessionCommentUiState,
    zone: ZoneId,
    onDraftChange: (String) -> Unit,
    onDictate: () -> Unit,
) {
  val focusManager = LocalFocusManager.current
  Column(
      modifier =
          Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              // Tapping outside the field closes the keyboard, like the event form. A tap detector,
              // unlike clickable, does not turn the whole editor into one button for TalkBack.
              .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
              .padding(top = Dimens.contentTopSpacing),
      verticalArrangement = Arrangement.spacedBy(Dimens.sectionSpacing),
  ) {
    SessionCommentContext(state, zone)
    SessionCommentFocusCard(state.focusedSeconds, state.plannedSeconds)
    Text(
        text = stringResource(R.string.session_comment_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val (fieldValue, onFieldChange) = rememberDraftField(state.draft, onDraftChange)
    OutlinedTextField(
        value = fieldValue,
        onValueChange = onFieldChange,
        modifier = Modifier.fillMaxWidth().testTag(SessionCommentScreenTestTags.FIELD),
        label = { Text(stringResource(R.string.session_comment_field_label)) },
        minLines = 6,
        enabled = !state.isSaving,
        shape = RoundedCornerShape(Dimens.cornerMedium),
        isError = state.saveError != null,
        supportingText =
            if (state.saveError != null) {
              {
                Text(
                    text = stringResource(R.string.session_comment_error_save),
                    modifier =
                        Modifier.testTag(SessionCommentScreenTestTags.SAVE_ERROR).semantics(
                            mergeDescendants = true
                        ) {
                          liveRegion = LiveRegionMode.Polite
                        },
                )
              }
            } else {
              null
            },
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalButton(
          onClick = onDictate,
          modifier = Modifier.testTag(SessionCommentScreenTestTags.DICTATE_BUTTON),
          // A full draft has no room for speech: dictating would only drop it.
          enabled = !state.isSaving && !isAtCommentLimit(state.draft.length),
      ) {
        Icon(imageVector = Icons.Default.Mic, contentDescription = null)
        Text(
            text = stringResource(R.string.session_comment_dictate),
            modifier = Modifier.padding(start = Spacing.extraSmall),
        )
      }
      Text(
          text =
              stringResource(
                  R.string.session_comment_counter,
                  state.draft.length,
                  StudyLogLimits.COMMENT,
              ),
          modifier = Modifier.testTag(SessionCommentScreenTestTags.COUNTER),
          style = MaterialTheme.typography.bodyMedium,
          color =
              if (isAtCommentLimit(state.draft.length)) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
      )
    }
  }
}

/** Shows the session subject and planned times once the event details are available. */
@Composable
private fun SessionCommentContext(state: SessionCommentUiState, zone: ZoneId) {
  val start = state.startsAt ?: return
  val end = state.endsAt ?: return
  val locale = LocalConfiguration.current.locales[0]
  val dateFormatter = DateTimeFormatter.ofPattern(EVENT_DATE_PATTERN, locale).withZone(zone)
  val timeFormatter = DateTimeFormatter.ofPattern(EVENT_TIME_PATTERN, locale).withZone(zone)
  Text(
      text =
          stringResource(
              R.string.session_comment_context,
              state.subject ?: stringResource(R.string.session_comment_subject_fallback),
              dateFormatter.format(start),
              timeFormatter.format(start),
              timeFormatter.format(end),
          ),
      modifier = Modifier.testTag(SessionCommentScreenTestTags.CONTEXT_LINE),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** Shows the focus and planned durations or the message for a missing focus record. */
@Composable
private fun SessionCommentFocusCard(focusedSeconds: Long?, plannedSeconds: Long) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(SessionCommentScreenTestTags.FOCUS_CARD),
      shape = RoundedCornerShape(Dimens.cornerLarge),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
  ) {
    Row(
        modifier = Modifier.padding(Spacing.large),
        horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Outlined.Timer,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
      )
      if (focusedSeconds == null) {
        Text(
            text = stringResource(R.string.session_comment_no_focus),
            modifier = Modifier.testTag(SessionCommentScreenTestTags.NO_FOCUS_TIME),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column {
          Text(
              text =
                  stringResource(R.string.session_comment_focused, focusDuration(focusedSeconds)),
              modifier = Modifier.testTag(SessionCommentScreenTestTags.FOCUS_TIME),
              style = MaterialTheme.typography.titleLarge,
          )
          Text(
              text =
                  stringResource(R.string.session_comment_planned, focusDuration(plannedSeconds)),
              modifier = Modifier.testTag(SessionCommentScreenTestTags.PLANNED_TIME),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** Formats a duration using localized hour and minute labels. */
@Composable
private fun focusDuration(seconds: Long): String {
  val (hours, minutes) = focusDurationParts(seconds)
  return if (hours > 0) {
    stringResource(R.string.session_comment_duration_hours_minutes, hours, minutes)
  } else {
    stringResource(R.string.session_comment_duration_minutes, minutes)
  }
}

/** Keeps the Save and Cancel actions available outside the scrollable content. */
@Composable
private fun SessionCommentActions(
    state: SessionCommentUiState,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
  Column(
      modifier =
          Modifier.padding(top = Dimens.actionsTopPadding, bottom = Dimens.actionsBottomPadding),
      verticalArrangement = Arrangement.spacedBy(Dimens.actionButtonSpacing),
  ) {
    PillActionButton(
        onClick = onSave,
        enabled = state.canSave,
        isInProgress = state.isSaving,
        label = stringResource(R.string.session_comment_save),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        buttonTag = SessionCommentScreenTestTags.SAVE_BUTTON,
        progressTag = SessionCommentScreenTestTags.SAVE_BUTTON + "Progress",
    )
    PillActionButton(
        onClick = onBack,
        enabled = !state.isSaving,
        isInProgress = false,
        label = stringResource(R.string.session_comment_cancel),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        buttonTag = SessionCommentScreenTestTags.CANCEL_BUTTON,
        progressTag = SessionCommentScreenTestTags.CANCEL_BUTTON + "Progress",
    )
  }
}

/** Previews the loaded comment editor in both themes. */
@Preview(name = "Session comment light", showBackground = true, uiMode = UI_MODE_NIGHT_NO)
@Preview(name = "Session comment dark", showBackground = true, uiMode = UI_MODE_NIGHT_YES)
@Composable
internal fun SessionCommentPreview() {
  DidYouStudyTheme(dynamicColor = false) {
    SessionCommentStateless(
        state =
            SessionCommentUiState(
                isLoading = false,
                subject = "Algebra",
                startsAt = Instant.parse("2026-11-02T09:15:00Z"),
                endsAt = Instant.parse("2026-11-02T11:00:00Z"),
                focusedSeconds = 4800,
                plannedSeconds = 6300,
                draft = "Focused well for the first hour. The exercises took longer than planned.",
            ),
        zone = ZoneId.of("Europe/Berlin"),
    )
  }
}
