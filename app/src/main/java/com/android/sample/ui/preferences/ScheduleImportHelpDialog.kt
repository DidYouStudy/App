// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.ui.preferences

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Spacing

private const val ISA_URL = "https://isa.epfl.ch"

/**
 * Displays the instructions for importing a schedule.
 *
 * @param onDismiss Called when the dialog is dismissed or confirmed.
 * @param modifier Modifier applied to the dialog.
 */
@Composable
internal fun ScheduleImportHelpDialog(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val uriHandler = LocalUriHandler.current
  val linkText = stringResource(R.string.preferences_import_help_link)
  val stepOneText =
      stringResource(R.string.preferences_import_help_step_one, linkText).let { text ->
        buildAnnotatedString {
          append(text)
          val linkStart = text.indexOf(linkText)
          // A translation without the %1$s placeholder keeps step 1 clickable but unstyled.
          if (linkStart >= 0) {
            addStyle(
                style =
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                    ),
                start = linkStart,
                end = linkStart + linkText.length,
            )
          }
        }
      }

  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = modifier.testTag(Tags.IMPORT_HELP_DIALOG),
      icon = {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = null,
            modifier = Modifier.testTag(Tags.IMPORT_HELP_ICON),
        )
      },
      title = { Text(stringResource(R.string.preferences_import_help_title)) },
      text = {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag(Tags.IMPORT_HELP_STEPS),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
          ImportHelpStep(
              number = 1,
              text = stepOneText,
              onClick = { uriHandler.openUri(ISA_URL) },
              onClickLabel = stringResource(R.string.preferences_import_help_link_click_label),
          )
          ImportHelpStep(
              number = 2,
              text = AnnotatedString(stringResource(R.string.preferences_import_help_step_two)),
          )
          ImportHelpStep(
              number = 3,
              text = AnnotatedString(stringResource(R.string.preferences_import_help_step_three)),
          )
          ImportHelpStep(
              number = 4,
              text = AnnotatedString(stringResource(R.string.preferences_import_help_step_four)),
          )
          ImportHelpStep(
              number = 5,
              text = AnnotatedString(stringResource(R.string.preferences_import_help_step_five)),
          )
        }
      },
      confirmButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(Tags.IMPORT_HELP_CONFIRM_BUTTON),
        ) {
          Text(stringResource(R.string.preferences_import_help_understood))
        }
      },
  )
}

/** Renders the schedule import help dialog in the light application theme. */
@Preview
@Composable
internal fun ScheduleImportHelpDialogLightPreview() {
  DidYouStudyTheme(darkTheme = false) { ScheduleImportHelpDialog(onDismiss = {}) }
}

/** Renders the schedule import help dialog in the dark application theme. */
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun ScheduleImportHelpDialogDarkPreview() {
  DidYouStudyTheme(darkTheme = true) { ScheduleImportHelpDialog(onDismiss = {}) }
}

/**
 * Displays one numbered schedule import instruction.
 *
 * @param number Number shown before the instruction.
 * @param text Instruction text, optionally containing styled link text.
 * @param onClick Optional action invoked when the instruction is tapped.
 * @param onClickLabel Accessibility label for the optional click action.
 */
@Composable
private fun ImportHelpStep(
    number: Int,
    text: AnnotatedString,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small),
      verticalAlignment = Alignment.Top,
  ) {
    Text(
        text = stringResource(R.string.preferences_import_help_step_number, number),
        style = MaterialTheme.typography.bodyMedium,
    )
    // The whole step is clickable, not only "isa.epfl.ch", because a LinkAnnotation inside a
    // dialog never idles under Robolectric, so the link could not be tested.
    val textModifier =
        if (onClick != null) {
          Modifier.clickable(
              onClickLabel = onClickLabel,
              role = Role.Button,
              onClick = onClick,
          )
        } else {
          Modifier
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = textModifier.testTag(Tags.importHelpStep(number)),
    )
  }
}
