// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.profile

import android.content.res.Configuration
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.sharedComponents.AvatarPicture
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens

object ProfileButtonTestTags {
  const val PROFILE_BUTTON = "profileButton"
  const val PERSON_ICON = "profileButtonPersonIcon"
}

/**
 * What the profile buttons below show of the signed-in user. The app provides it around its
 * screens; the default, without a picture, makes the buttons show the person icon.
 */
val LocalProfileButtonState = compositionLocalOf { ProfileButtonUiState() }

/**
 * Circular button shown at the end of the top app bar that opens the user's profile. It shows the
 * picture the user uploaded, and the person icon without one, while it loads and if it cannot be
 * loaded.
 *
 * @param onClick called when the user taps the button.
 * @param modifier modifier applied to the button.
 * @param state holds the signed-in user's picture, if there is one.
 */
@Composable
fun ProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: ProfileButtonUiState = ProfileButtonUiState(),
) {
  // On the button, so it is read out whether it shows the icon or the picture.
  val description = stringResource(R.string.profile_button_description)
  FilledIconButton(
      onClick = onClick,
      modifier =
          modifier
              .size(Dimens.profileButtonSize)
              .semantics { contentDescription = description }
              .testTag(ProfileButtonTestTags.PROFILE_BUTTON),
      shape = CircleShape,
      colors =
          IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
  ) {
    AvatarPicture(
        pictureUrl = state.pictureUrl,
        modifier = Modifier.size(Dimens.profileButtonSize),
    ) {
      Icon(
          imageVector = Icons.Outlined.Person,
          contentDescription = null,
          modifier =
              Modifier.size(Dimens.profileButtonIconSize)
                  .testTag(ProfileButtonTestTags.PERSON_ICON),
      )
    }
  }
}

/** The button without a picture, in the light theme. */
@Preview(showBackground = true)
@Composable
fun ProfileButtonPreview() {
  DidYouStudyTheme(dynamicColor = false) { ProfileButton(onClick = {}) }
}

/** The button without a picture, in the dark theme. */
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun ProfileButtonDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) { ProfileButton(onClick = {}) }
}
