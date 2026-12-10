// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.android.sample.ui.sharedComponents.SegmentedChoiceRow
import com.android.sample.ui.sharedComponents.segmentShape as sharedSegmentShape
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/**
 * Consumes pointer events so controls behind a pinned surface cannot receive them.
 *
 * @return This modifier with pointer input consumed.
 */
internal fun Modifier.consumePointerEvents(): Modifier =
    pointerInput(Unit) {
      awaitPointerEventScope {
        while (true) {
          awaitPointerEvent().changes.forEach { it.consume() }
        }
      }
    }

// ---------------------------------------------------------------------------
// Building blocks / Helper methods
// ---------------------------------------------------------------------------

/**
 * Displays a bold label for a preference section.
 *
 * @param text Text shown as the section label.
 * @param testTag Test tag applied to the label for UI tests.
 * @param modifier Modifier applied to the label.
 */
@Composable
internal fun SectionLabel(text: String, testTag: String, modifier: Modifier = Modifier) {
  Text(
      text = text,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      modifier = modifier.padding(top = Spacing.small).testTag(testTag),
  )
}

/**
 * Displays a full-width pill-shaped button.
 *
 * The disabled container is fully opaque: Material's default disabled container is translucent,
 * which lets anything scrolled behind a floating button show through. The default disabled color is
 * therefore composited over the screen background, which keeps the usual grayed-out Material 3 look
 * (in light and dark themes) while hiding what is behind the button.
 *
 * @param text Text shown inside the button.
 * @param onClick Action invoked when the button is clicked.
 * @param testTag Test tag applied to the button for UI tests.
 * @param modifier Modifier applied to the button.
 * @param enabled Whether the button accepts taps. A disabled button keeps an opaque container.
 * @param emphasized Whether the button uses the primary container color, for the main action of a
 *   screen, instead of the tonal one used by secondary actions.
 */
@Composable
internal fun WidePillButton(
    text: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
) {
  val background = MaterialTheme.colorScheme.background
  val defaultColors =
      if (emphasized) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
  val opaqueDisabledContainer = defaultColors.disabledContainerColor.compositeOver(background)
  val colors =
      if (emphasized) ButtonDefaults.buttonColors(disabledContainerColor = opaqueDisabledContainer)
      else ButtonDefaults.filledTonalButtonColors(disabledContainerColor = opaqueDisabledContainer)
  FilledTonalButton(
      onClick = onClick,
      enabled = enabled,
      colors = colors,
      shape = CircleShape,
      modifier =
          modifier.fillMaxWidth().height(Dimens.preferencesWideButtonHeight).testTag(testTag),
  ) {
    Text(text)
  }
}

/**
 * Displays a row of selectable options that may be selected independently.
 *
 * @param options Options shown in the row.
 * @param selected Currently selected options.
 * @param onToggle Called with an option when it is toggled.
 * @param modifier Modifier applied to the row.
 */
@Composable
internal fun <T : PreferenceOption> MultiChoiceRow(
    options: List<T>,
    selected: Set<T>,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
) =
    ChoiceRow(
        options = options,
        isSelected = { it in selected },
        onClick = onToggle,
        role = Role.Checkbox,
        modifier = modifier,
    )

/**
 * Displays a row of options where only one option may be selected.
 *
 * @param options Options shown in the row.
 * @param selected Currently selected option.
 * @param onSelect Called with an option when it is selected.
 * @param modifier Modifier applied to the row.
 */
@Composable
internal fun <T : PreferenceOption> SingleChoiceRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) =
    ChoiceRow(
        options = options,
        isSelected = { it == selected },
        onClick = onSelect,
        role = Role.RadioButton,
        modifier = modifier,
    )

/**
 * Returns the shape for an option segment based on its position and selection state.
 *
 * @param index Zero-based position of the segment in the row.
 * @param count Number of segments in the row.
 * @param selected Whether the segment is selected.
 * @return A circular shape for selected segments, or a shape with rounded outer corners otherwise.
 */
@Composable
internal fun segmentShape(index: Int, count: Int, selected: Boolean): Shape =
    sharedSegmentShape(index, count, selected)

/**
 * Displays selectable options with selection semantics and a role.
 *
 * @param options Options shown in the row.
 * @param isSelected Returns whether an option is currently selected.
 * @param onClick Called with an option when it is selected.
 * @param role Accessibility role assigned to each option.
 * @param modifier Modifier applied to the row.
 */
@Composable
internal fun <T : PreferenceOption> ChoiceRow(
    options: List<T>,
    isSelected: (T) -> Boolean,
    onClick: (T) -> Unit,
    role: Role,
    modifier: Modifier = Modifier,
) {
  SegmentedChoiceRow(
      items = options,
      isSelected = isSelected,
      onClick = onClick,
      label = { it.label },
      testTag = { it.testTag },
      role = role,
      modifier = modifier,
  )
}
