// Co-authored-by: Gemini AI Agent
// Co-authored-by: Copilot
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.sharedComponents

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/**
 * Returns the shape for a segment in a [SegmentedChoiceRow] based on its position index, total item
 * count, and whether it is currently selected.
 *
 * @param index Zero-based position of the segment in the row.
 * @param count Total number of segments in the row.
 * @param selected Whether the segment is selected.
 * @return A circular shape if selected; otherwise a shape with rounded outer corners.
 */
@Composable
fun segmentShape(index: Int, count: Int, selected: Boolean): Shape {
  if (selected) return CircleShape

  val full = CornerSize(50)
  val small = CornerSize(Dimens.cornerExtraSmall)
  val isFirst = index == 0
  val isLast = index == count - 1

  return RoundedCornerShape(
      topStart = if (isFirst) full else small,
      bottomStart = if (isFirst) full else small,
      topEnd = if (isLast) full else small,
      bottomEnd = if (isLast) full else small,
  )
}

/**
 * Displays a segmented row of selectable options with Material 3 styling and selection semantics.
 * Chips keep their label on one line and grow as needed, and the row scrolls horizontally only when
 * its chips do not fit in the available width.
 *
 * @param T The type of option items.
 * @param items List of option items to display in the row.
 * @param isSelected Returns whether an item is currently selected.
 * @param onClick Called when an item is tapped.
 * @param label Provides the text label for an item.
 * @param testTag Provides the test tag for an item.
 * @param role Accessibility role assigned to each option (e.g. [Role.RadioButton] or
 *   [Role.Checkbox]).
 * @param modifier Modifier applied to the outer container.
 * @param height Minimum height of each segment choice.
 * @param itemWidth Optional minimum width for each item. When omitted, the available width is split
 *   between the chips.
 * @param enabled Whether the items can be selected; when false, taps are ignored.
 * @param contentDescription Optional accessibility description of an item, for labels that are not
 *   meaningful on their own (such as a bare number). When it returns a non-null text, screen
 *   readers announce that text instead of the visible label, together with the selected state.
 */
@Composable
fun <T> SegmentedChoiceRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    onClick: (T) -> Unit,
    label: @Composable (T) -> String,
    testTag: (T) -> String,
    role: Role,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.preferencesChoiceHeight,
    itemWidth: Dp? = null,
    enabled: Boolean = true,
    contentDescription: @Composable (T) -> String? = { null },
) {
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val equalWidthItemWidths =
        if (itemWidth == null) {
          with(LocalDensity.current) {
            val gapPx = Spacing.extraExtraSmall.roundToPx()
            val itemCount = items.size.coerceAtLeast(1)
            val remainingWidthPx = maxWidth.roundToPx() - gapPx * (itemCount - 1)
            val baseWidthPx = remainingWidthPx / itemCount
            val extraPixels = remainingWidthPx % itemCount
            List(items.size) { index -> (baseWidthPx + if (index < extraPixels) 1 else 0).toDp() }
          }
        } else emptyList()

    val scrollState = rememberScrollState()
    Row(
        modifier =
            Modifier.horizontalScroll(scrollState, enabled = scrollState.maxValue > 0)
                .then(if (itemWidth == null) Modifier.widthIn(min = maxWidth) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(Spacing.extraExtraSmall),
    ) {
      items.forEachIndexed { index, item ->
        val selected = isSelected(item)
        val description = contentDescription(item)
        Box(
            modifier =
                (if (itemWidth == null) Modifier.widthIn(min = equalWidthItemWidths[index])
                    else Modifier.widthIn(min = itemWidth))
                    .heightIn(min = height)
                    .clip(segmentShape(index, items.size, selected))
                    .background(
                        if (selected) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.secondaryContainer
                    )
                    .selectable(
                        selected = selected,
                        enabled = enabled,
                        role = role,
                        onClick = { onClick(item) },
                    )
                    .then(
                        if (description == null) Modifier
                        else Modifier.semantics { this.contentDescription = description }
                    )
                    .then(
                        if (itemWidth == null) Modifier
                        else Modifier.padding(horizontal = Spacing.small)
                    )
                    .testTag(testTag(item)),
            contentAlignment = Alignment.Center,
        ) {
          Text(
              text = label(item),
              maxLines = 1,
              softWrap = false,
              style = MaterialTheme.typography.labelLarge,
              color =
                  if (selected) MaterialTheme.colorScheme.onSecondary
                  else MaterialTheme.colorScheme.onSecondaryContainer,
              // The description replaces the label for screen readers, which must not read both.
              modifier = if (description == null) Modifier else Modifier.clearAndSetSemantics {},
          )
        }
      }
    }
  }
}
