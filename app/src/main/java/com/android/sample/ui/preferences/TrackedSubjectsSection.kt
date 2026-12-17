// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.model.event.applyTextLimit
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.sharedComponents.DeleteItemButton
import com.android.sample.ui.sharedComponents.SegmentedChoiceRow
import com.android.sample.ui.sharedComponents.TextLimitMessage
import com.android.sample.ui.theme.Spacing

/**
 * The "Choose subjects to track" section of the Preferences screen: an add field, a counter and one
 * card per subject. Every card has a trash can to delete its subject. A tracked subject's card also
 * shows its priority and a row of buttons to change it.
 *
 * It only displays [subjects] and reports taps; the owner keeps the unsaved draft.
 *
 * @param subjects Subjects to show, already sorted.
 * @param onAdd Called with the typed name when Add is tapped; returns true if the subject was
 *   accepted, in which case the field is cleared.
 * @param onToggle Called with a subject's spelling when its checkbox is tapped.
 * @param onPriorityChange Called with a tracked subject's spelling and the priority button the
 *   student tapped.
 * @param modifier Modifier applied to the section.
 * @param onDelete Called with a subject's spelling when its trash can is tapped.
 */
@Composable
internal fun TrackedSubjectsSection(
    subjects: List<TrackedSubjectItem>,
    onAdd: (String) -> Boolean,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPriorityChange: (String, SubjectPriority) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
) {
  val focusManager = LocalFocusManager.current
  // Survives rotation, like the draft held by the ViewModel.
  var name by rememberSaveable { mutableStateOf("") }
  var wasCut by rememberSaveable { mutableStateOf(false) }
  val limitReached = subjects.size >= MAX_SUBJECTS
  // Shared by the Add button and the keyboard's Done key; blank input is ignored.
  val submit = {
    if (name.isNotBlank() && !limitReached && onAdd(name)) {
      name = ""
      wasCut = false
    }
  }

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
          onValueChange = {
            val limited = applyTextLimit(current = name, newValue = it, limit = MAX_SUBJECT_LENGTH)
            // After a cut, moving the cursor can report the same text again: keep the message.
            if (it != name) wasCut = limited != it
            name = limited
          },
          // A label (not a placeholder) so TalkBack still reads it once the student has typed.
          label = { Text(stringResource(R.string.preferences_subjects_input_hint)) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { submit() }),
          enabled = !limitReached,
          modifier = Modifier.weight(1f).testTag(Tags.SUBJECT_INPUT),
      )
      FilledTonalButton(
          onClick = submit,
          enabled = name.isNotBlank() && !limitReached,
          modifier = Modifier.testTag(Tags.SUBJECT_ADD_BUTTON),
      ) {
        Text(stringResource(R.string.preferences_subjects_add_button))
      }
    }
    TextLimitMessage(length = name.length, limit = MAX_SUBJECT_LENGTH, wasCut = wasCut)

    if (limitReached) {
      Text(
          text =
              pluralStringResource(
                  R.plurals.preferences_subjects_limit_reached,
                  MAX_SUBJECTS,
                  MAX_SUBJECTS,
              ),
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
      subjects.forEach { item ->
        key(item.spelling) {
          SubjectCard(
              item = item,
              onToggle = onToggle,
              onPriorityChange = onPriorityChange,
              onDelete = {
                focusManager.clearFocus()
                onDelete(it)
              },
          )
        }
      }
    }
  }
}

/**
 * One subject: a checkbox, its name (two lines at most) and, on the right, "Priority N of 5" when
 * tracked or "Not tracked" when unticked, followed by a trash can. A tracked subject also shows a
 * row of buttons, one per [SubjectPriority.ALL], below the header; an unticked one hides them.
 *
 * @param item Subject to show.
 * @param onToggle Called with the subject's spelling when the header is tapped.
 * @param onPriorityChange Called with the subject's spelling and the tapped priority.
 * @param onDelete Called with the subject's spelling when the trash can is tapped.
 */
@Composable
private fun SubjectCard(
    item: TrackedSubjectItem,
    onToggle: (String) -> Unit,
    onPriorityChange: (String, SubjectPriority) -> Unit,
    onDelete: (String) -> Unit,
) {
  Card(
      shape = MaterialTheme.shapes.large,
      modifier = Modifier.fillMaxWidth(),
  ) {
    // The header is the checkbox, so the name and the box act as one control for TalkBack. The
    // trash can and the priority buttons sit outside it, so tapping one never flips the checkbox.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(end = Spacing.extraSmall),
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(Spacing.small),
          modifier =
              Modifier.weight(1f)
                  .testTag(Tags.subjectCard(item.spelling))
                  .toggleable(
                      value = item.tracked,
                      role = Role.Checkbox,
                      onValueChange = { onToggle(item.spelling) },
                  )
                  .padding(
                      start = Spacing.medium,
                      end = Spacing.extraSmall,
                      top = Spacing.medium,
                      bottom = Spacing.medium,
                  ),
      ) {
        Checkbox(checked = item.tracked, onCheckedChange = null)
        Text(
            text = item.spelling,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.tracked) {
          Text(
              text =
                  stringResource(
                      R.string.preferences_subjects_priority_label,
                      item.priority.value,
                      SubjectPriority.MAX,
                  ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(Tags.subjectPriorityLabel(item.spelling)),
          )
        } else {
          Text(
              text = stringResource(R.string.preferences_subjects_not_tracked),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(Tags.subjectNotTrackedLabel(item.spelling)),
          )
        }
      }
      DeleteItemButton(
          onClick = { onDelete(item.spelling) },
          contentDescription =
              stringResource(R.string.preferences_subjects_delete_description, item.spelling),
          modifier = Modifier.testTag(Tags.subjectDeleteButton(item.spelling)),
      )
    }
    if (item.tracked) {
      SegmentedChoiceRow(
          items = SubjectPriority.ALL,
          isSelected = { it == item.priority },
          onClick = { onPriorityChange(item.spelling, it) },
          label = { it.value.toString() },
          testTag = { Tags.subjectPriorityButton(item.spelling, it.value) },
          role = Role.RadioButton,
          contentDescription = {
            stringResource(
                R.string.preferences_subjects_priority_option_description,
                it.value,
                SubjectPriority.MAX,
            )
          },
          modifier =
              Modifier.padding(
                      start = Spacing.medium,
                      end = Spacing.medium,
                      bottom = Spacing.medium,
                  )
                  .testTag(Tags.subjectPriorityRow(item.spelling)),
      )
    }
  }
}

/**
 * Design-time preview with tracked subjects at different priorities and untracked ones, like the
 * Figma mockup; internal so a test can render it too.
 */
@Preview
@Composable
internal fun TrackedSubjectsSectionPreview() {
  MaterialTheme {
    TrackedSubjectsSection(
        subjects =
            listOf(
                TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(5)),
                TrackedSubjectItem("Analysis", tracked = false),
                TrackedSubjectItem("CompSec", tracked = true, priority = SubjectPriority(4)),
                TrackedSubjectItem("ModStoch", tracked = true),
                TrackedSubjectItem("SwEnt", tracked = false),
            ),
        onAdd = { true },
        onToggle = {},
        modifier = Modifier.padding(Spacing.large),
    )
  }
}
