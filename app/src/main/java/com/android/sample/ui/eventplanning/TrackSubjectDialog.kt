// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.eventplanning

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.sharedComponents.FormContentTestTags
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Spacing

/** Caps the dialog title so long subject names at large font sizes cannot crowd out actions. */
private const val TRACK_SUBJECT_TITLE_MAX_LINES = 4

/**
 * Displays [TrackSubjectDialog] whenever [uiState] holds an active subject-tracking prompt, wiring
 * its actions directly to [viewModel].
 *
 * Shared by [AddEventScreen] and [EditEventScreen] so neither screen duplicates the dialog wiring
 * and [EventPlanningScreen] stays decoupled from [EventPlanningViewModel].
 *
 * @param uiState Current event-planning UI state carrying the optional tracking prompt.
 * @param viewModel ViewModel that handles confirm, decline, and dismiss actions.
 */
@Composable
internal fun SubjectTrackingPromptHost(
    uiState: EventPlanningUiState,
    viewModel: EventPlanningViewModel,
) {
  uiState.subjectTrackingPrompt?.let { prompt ->
    TrackSubjectDialog(
        prompt = prompt,
        onConfirm = viewModel::confirmTrackSubject,
        onDecline = viewModel::declineTrackSubject,
        onDismiss = viewModel::dismissTrackSubjectPrompt,
    )
  }
}

/**
 * Confirmation dialog shown after saving a personal event whose subject has not been decided yet.
 *
 * Lets the student choose to track the subject at [DEFAULT_TRACKED_SUBJECT_PRIORITY], decline
 * tracking, or dismiss the dialog without recording a decision. The body scrolls vertically so the
 * dialog stays readable at the largest font sizes.
 *
 * @param prompt Active prompt state carrying the subject name, saving flag, and optional error.
 * @param onConfirm Invoked when the student chooses to start tracking the subject.
 * @param onDecline Invoked when the student chooses not to track the subject.
 * @param onDismiss Invoked when the student dismisses the dialog (e.g., via system Back).
 */
@Composable
internal fun TrackSubjectDialog(
    prompt: SubjectTrackingPromptState,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_DIALOG),
      onDismissRequest = { if (!prompt.isSaving) onDismiss() },
      title = {
        Text(
            text = stringResource(R.string.event_planning_track_subject_title, prompt.subject),
            maxLines = TRACK_SUBJECT_TITLE_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_TITLE),
        )
      },
      text = {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
          Text(
              text =
                  stringResource(
                      R.string.event_planning_track_subject_message,
                      DEFAULT_TRACKED_SUBJECT_PRIORITY,
                  ),
              modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_MESSAGE),
          )
          prompt.error?.let { error ->
            Text(
                text = stringResource(error.stringResource),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_ERROR),
            )
          }
        }
      },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            enabled = !prompt.isSaving,
            modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_CONFIRM_BUTTON),
        ) {
          Text(text = stringResource(R.string.event_planning_track_subject_confirm))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDecline,
            enabled = !prompt.isSaving,
            modifier = Modifier.testTag(FormContentTestTags.TRACK_SUBJECT_DECLINE_BUTTON),
        ) {
          Text(text = stringResource(R.string.event_planning_track_subject_decline))
        }
      },
  )
}

/** Light-mode preview of [TrackSubjectDialog]. */
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
internal fun TrackSubjectDialogLightPreview() {
  DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
    TrackSubjectDialog(
        prompt = SubjectTrackingPromptState(subject = "Linear Algebra", isEditing = false),
        onConfirm = {},
        onDecline = {},
        onDismiss = {},
    )
  }
}

/** Dark-mode preview of [TrackSubjectDialog]. */
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun TrackSubjectDialogDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
    TrackSubjectDialog(
        prompt = SubjectTrackingPromptState(subject = "Linear Algebra", isEditing = false),
        onConfirm = {},
        onDecline = {},
        onDismiss = {},
    )
  }
}
