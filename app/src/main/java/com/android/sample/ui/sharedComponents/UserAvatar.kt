// Co-authored-by: OpenAI Codex
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sharedComponents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import coil3.compose.SubcomposeAsyncImage
import com.android.sample.ui.theme.Dimens

/** Test tags of [UserAvatar]. */
object UserAvatarTestTags {
  /** The icon shown for a user without a username. */
  const val PERSON_ICON = "userAvatarPersonIcon"
}

/**
 * Shows a user's profile picture cropped to a circle. Without one, while it loads and if it cannot
 * be loaded, shows the initial of [username] with a color that stays stable across updates, or a
 * person icon without a username. Hidden from screen readers, because callers write the name next
 * to it.
 *
 * @param userId picks the initial's color for users other than the host.
 * @param username name the initial is taken from, if known.
 * @param pictureUrl URL of the profile picture. When null or blank, no image is requested.
 * @param isHost gives the initial the host's color.
 * @param size diameter of the avatar; below the default, the initial uses a smaller text style.
 */
@Composable
fun UserAvatar(
    userId: String,
    username: String?,
    pictureUrl: String?,
    modifier: Modifier = Modifier,
    isHost: Boolean = false,
    size: Dp = Dimens.avatarSizeMedium,
) {
  AvatarPicture(pictureUrl = pictureUrl, modifier = modifier.size(size)) {
    AvatarInitial(userId, username, isHost, size)
  }
}

/**
 * Shows the picture at [pictureUrl] cropped to a circle, and [fallback] without one, while it loads
 * and if it cannot be loaded. Hidden from screen readers, unless [contentDescription] is given.
 *
 * @param pictureUrl URL of the picture. When null or blank, no image is requested.
 * @param modifier sets the size of the avatar, which the picture covers.
 * @param contentDescription what screen readers say for the avatar, whether it shows the picture or
 *   the fallback; when null, the avatar is hidden from them and callers describe it themselves.
 * @param onLoadingChanged called with true when the picture starts downloading, and with false once
 *   it has loaded or failed. Never called when there is no picture to request.
 * @param fallback what stands in for the picture, centered in the avatar.
 */
@Composable
internal fun AvatarPicture(
    pictureUrl: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onLoadingChanged: ((Boolean) -> Unit)? = null,
    fallback: @Composable () -> Unit,
) {
  Box(
      modifier =
          modifier.clip(CircleShape).semantics {
            if (contentDescription == null) {
              hideFromAccessibility()
            } else {
              this.contentDescription = contentDescription
              role = Role.Image
            }
          },
      contentAlignment = Alignment.Center,
  ) {
    // The image's slots stretch their content to the avatar's size, so the fallback is wrapped to
    // keep its own size, as it does without a picture.
    val centeredFallback: @Composable () -> Unit = {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { fallback() }
    }
    if (pictureUrl.isNullOrBlank()) {
      centeredFallback()
    } else {
      SubcomposeAsyncImage(
          model = pictureUrl,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
          onLoading = { onLoadingChanged?.invoke(true) },
          onSuccess = { onLoadingChanged?.invoke(false) },
          onError = { onLoadingChanged?.invoke(false) },
          loading = { centeredFallback() },
          error = { centeredFallback() },
      )
    }
  }
}

/**
 * Fills the avatar with a colored background and, centered on it, the user's initial or a person
 * icon. The person icon is shown only when [username] is null or blank.
 *
 * The background tells the cases apart: a neutral color behind the person icon, the host's color
 * behind a host's initial, and otherwise one of two colors picked from [userId], so a user keeps
 * their color when their name changes.
 *
 * @param userId picks the color of the initial for users other than the host.
 * @param username name the initial is taken from, or null when none is known.
 * @param isHost gives the initial the host's color; ignored for the person icon.
 * @param size diameter of the avatar, which only picks the text style: below the default avatar
 *   size, the initial uses a smaller one.
 */
@Composable
private fun AvatarInitial(userId: String, username: String?, isHost: Boolean, size: Dp) {
  // A whole code point, so a character outside the basic plane is not cut in half.
  val initial =
      username
          ?.trimStart()
          ?.takeIf { it.isNotEmpty() }
          ?.let { name ->
            String(Character.toChars(Character.toUpperCase(Character.codePointAt(name, 0))))
          }
  val colors = MaterialTheme.colorScheme
  val (background, foreground) =
      when {
        initial == null -> colors.surfaceVariant to colors.onSurfaceVariant
        isHost -> colors.primaryContainer to colors.onPrimaryContainer
        userId.hashCode() % 2 == 0 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
      }
  val initialStyle =
      if (size < Dimens.avatarSizeMedium) MaterialTheme.typography.labelSmall
      else MaterialTheme.typography.titleMedium

  Box(
      modifier = Modifier.fillMaxSize().background(background),
      contentAlignment = Alignment.Center,
  ) {
    if (initial == null) {
      Icon(
          imageVector = Icons.Outlined.Person,
          contentDescription = null,
          modifier = Modifier.testTag(UserAvatarTestTags.PERSON_ICON),
          tint = foreground,
      )
    } else {
      Text(text = initial, color = foreground, style = initialStyle)
    }
  }
}
