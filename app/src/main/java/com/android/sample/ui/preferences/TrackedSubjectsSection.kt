// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.theme.Spacing

/**
 * The "Choose subjects to track" section of the Preferences screen: an add field, a counter and one
 * checkbox card per subject.
 *
 * It only displays [subjects] and reports taps; the owner keeps the unsaved draft.
 *
 * @param subjects Subjects to show, already sorted.
 * @param onAdd Called with the typed name when Add is tapped; returns true if the subject was
 *   accepted, in which case the field is cleared.
 * @param onToggle Called with a subject's spelling when its checkbox is tapped.
 * @param saveFailed Whether saving the subjects failed, which shows an error under the list.
 * @param modifier Modifier applied to the section.
 */
@Composable
internal fun TrackedSubjectsSection(
    subjects: List<TrackedSubjectItem>,
    onAdd: (String) -> Boolean,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    saveFailed: Boolean = false,
) {
  // Survives rotation, like the draft held by the ViewModel.
  var name by rememberSaveable { mutableStateOf("") }
  val limitReached = subjects.size >= MAX_SUBJECTS

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
    SectionLabel(stringResource(R.string.preferences_subjects_label), Tags.SUBJECTS_LABEL)
    Text(
        text = stringResource(R.string.preferences_subjects_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(Tags.SUBJECTS_SUBTITLE),
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(MAX_SUBJECT_LENGTH) },
          placeholder = { Text(stringResource(R.string.preferences_subjects_input_hint)) },
          singleLine = true,
          enabled = !limitReached,
          modifier = Modifier.weight(1f).testTag(Tags.SUBJECT_INPUT),
      )
      FilledTonalButton(
          onClick = { if (onAdd(name)) name = "" },
          enabled = name.isNotBlank() && !limitReached,
          modifier = Modifier.testTag(Tags.SUBJECT_ADD_BUTTON),
      ) {
        Text(stringResource(R.string.preferences_subjects_add_button))
      }
    }

    if (limitReached) {
      Text(
          text = stringResource(R.string.preferences_subjects_limit_reached, MAX_SUBJECTS),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(Tags.SUBJECTS_LIMIT_MESSAGE),
      )
    }

    if (subjects.isNotEmpty()) {
      Text(
          text =
              pluralStringResource(
                  R.plurals.preferences_subjects_counter,
                  subjects.size,
                  subjects.count { it.tracked },
                  subjects.size,
              ),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.testTag(Tags.SUBJECTS_COUNTER),
      )
      subjects.forEach { SubjectCard(it, onToggle) }
    }

    if (saveFailed) {
      Text(
          text = stringResource(R.string.preferences_subjects_save_failed),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(Tags.SUBJECTS_SAVE_ERROR),
      )
    }
  }
}

/** One subject: a checkbox, its name (two lines at most) and "Not tracked" when unticked. */
@Composable
private fun SubjectCard(
    item: TrackedSubjectItem,
    onToggle: (String) -> Unit,
) {
  Card(
      shape = MaterialTheme.shapes.large,
      modifier = Modifier.fillMaxWidth(),
  ) {
    // The whole row is the checkbox, so the name and the box act as one control for TalkBack.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        modifier =
            Modifier.fillMaxWidth()
                .testTag(Tags.subjectCard(item.spelling))
                .toggleable(
                    value = item.tracked,
                    role = Role.Checkbox,
                    onValueChange = { onToggle(item.spelling) },
                )
                .padding(horizontal = Spacing.medium, vertical = Spacing.small),
    ) {
      Checkbox(checked = item.tracked, onCheckedChange = null)
      Text(
          text = item.spelling,
          style = MaterialTheme.typography.bodyLarge,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
      )
      if (!item.tracked) {
        Text(
            text = stringResource(R.string.preferences_subjects_not_tracked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Preview
@Composable
private fun TrackedSubjectsSectionPreview() {
  MaterialTheme {
    TrackedSubjectsSection(
        subjects =
            listOf(
                TrackedSubjectItem("Algebra", tracked = true),
                TrackedSubjectItem("Analysis", tracked = false),
            ),
        onAdd = { true },
        onToggle = {},
        modifier = Modifier.padding(Spacing.large),
    )
  }
}

@Preview
@Composable
private fun TrackedSubjectsSectionEmptyPreview() {
  MaterialTheme {
    TrackedSubjectsSection(
        subjects = emptyList(),
        onAdd = { true },
        onToggle = {},
        modifier = Modifier.padding(Spacing.large),
    )
  }
}
