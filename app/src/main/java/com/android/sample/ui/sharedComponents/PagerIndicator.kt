// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.sharedComponents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/**
 * Row of circular page indicator dots showing which page is active in a horizontal pager.
 *
 * @param pageCount Total number of pages to represent.
 * @param currentPage Zero-based index of the currently active page.
 * @param modifier Modifier applied to the indicator row.
 */
@Composable
fun PagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(pageCount) { page ->
      val isSelected = page == currentPage
      Box(
          modifier =
              Modifier.size(
                      if (isSelected) Dimens.pagerIndicatorActiveDotSize
                      else Dimens.pagerIndicatorInactiveDotSize
                  )
                  .clip(CircleShape)
                  .background(
                      if (isSelected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant
                  )
                  .semantics { selected = isSelected }
      )
    }
  }
}
