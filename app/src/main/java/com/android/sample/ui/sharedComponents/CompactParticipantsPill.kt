// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.sharedComponents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.android.sample.R
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/**
 * Compact clickable pill displaying a group session's participant count with a chevron indicator.
 *
 * Shared across `GroupSessionCard` and `DashboardDayCard` to open the participant roster sheet.
 *
 * @param participantCount Number of participants currently in the session.
 * @param onClick Called when the user taps the pill.
 * @param modifier Modifier applied to the pill container (for test tags, alignment, etc.).
 * @param height Height of the pill container; defaults to [Dimens.actionButtonHeight].
 */
@Composable
fun CompactParticipantsPill(
    participantCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = Dimens.actionButtonHeight,
) {
  val participantsDescription =
      pluralStringResource(
          R.plurals.group_session_view_participants,
          participantCount,
          participantCount,
      )
  Surface(
      onClick = onClick,
      shape = RoundedCornerShape(Dimens.cornerLarge),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier =
          modifier.height(height).semantics {
            contentDescription = participantsDescription
            role = Role.Button
          },
  ) {
    Row(
        modifier = Modifier.padding(horizontal = Spacing.mediumSmall).clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
    ) {
      Icon(
          Icons.Outlined.Groups,
          contentDescription = null,
          modifier = Modifier.size(Dimens.iconSizeMedium),
      )
      Text(
          stringResource(R.string.group_session_participant_count, participantCount),
          style = MaterialTheme.typography.labelMedium,
      )
      Spacer(Modifier.width(Spacing.extraExtraSmall))
      Icon(
          Icons.Default.ChevronRight,
          contentDescription = null,
          modifier = Modifier.size(Dimens.iconSizeSmall),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
