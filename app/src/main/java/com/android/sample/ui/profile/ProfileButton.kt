// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Opus 5.5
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
import com.android.sample.ui.sharedComponents.UserAvatar
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens

object ProfileButtonTestTags {
  const val PROFILE_BUTTON = "profileButton"
}

/**
 * What the profile buttons below show of the signed-in user. The app provides it around its
 * screens; the default, with nobody signed in, makes the buttons show the person icon.
 */
val LocalProfileButtonState = compositionLocalOf { ProfileButtonUiState() }

/**
 * Circular avatar button shown at the end of the top app bar that opens the user's profile.
 *
 * @param onClick called when the user taps the button.
 * @param modifier modifier applied to the button.
 * @param state who is signed in: with a user, the button shows their picture, or their initial
 *   without one; with nobody signed in, the person icon.
 */
@Composable
fun ProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: ProfileButtonUiState = ProfileButtonUiState(),
) {
  // On the button, so it is read out whether it shows the icon or the hidden avatar.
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
    val userId = state.userId
    if (userId == null) {
      Icon(
          imageVector = Icons.Outlined.Person,
          contentDescription = null,
          modifier = Modifier.size(Dimens.profileButtonIconSize),
      )
    } else {
      UserAvatar(
          userId = userId,
          username = state.username,
          pictureUrl = state.pictureUrl,
          size = Dimens.profileButtonSize,
      )
    }
  }
}

/** The button with nobody signed in: the person icon. */
@Preview(showBackground = true)
@Composable
fun ProfileButtonPreview() {
  DidYouStudyTheme(dynamicColor = false) { ProfileButton(onClick = {}) }
}

/** The button of a signed-in user without a picture: their initial, in the light theme. */
@Preview(showBackground = true)
@Composable
fun ProfileButtonInitialPreview() {
  DidYouStudyTheme(dynamicColor = false) { ProfileButton(onClick = {}, state = PREVIEW_STATE) }
}

/** The button of a signed-in user without a picture: their initial, in the dark theme. */
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun ProfileButtonInitialDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
    ProfileButton(onClick = {}, state = PREVIEW_STATE)
  }
}

/** A signed-in user without a picture, for the previews. */
private val PREVIEW_STATE = ProfileButtonUiState(userId = "preview-user", username = "Ann")
