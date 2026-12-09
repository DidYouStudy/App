// Co-authored-by: Claude Ai Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.android.sample.R
import com.android.sample.model.settings.ThemeMode
import com.android.sample.ui.notification.NotificationSettingsIntents
import com.android.sample.ui.preferences.SectionLabel
import com.android.sample.ui.sharedComponents.AvatarPicture
import com.android.sample.ui.sharedComponents.SecondaryMediumTopAppBar
import com.android.sample.ui.sharedComponents.SegmentedChoiceRow
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

// ---------------------------------------------------------------------------
// Building blocks / Helper methods
// ---------------------------------------------------------------------------

/** Test tags for the UI components of the Settings screen. */
object SettingsScreenTestTags {
  // Screen container
  const val SCREEN = "settings_screen"

  // Profile card
  const val PROFILE_CARD = "settings_profile_card"
  const val AVATAR = "settings_avatar"
  const val DEFAULT_AVATAR_ICON = "settings_default_avatar_icon"
  const val GREETING = "settings_greeting"
  const val LOADING_INDICATOR = "settings_loading_indicator"
  const val PICTURE_UPLOADING_INDICATOR = "settings_picture_uploading_indicator"
  const val EDIT_USERNAME_BUTTON = "settings_edit_username_button"
  const val EDIT_PICTURE_BUTTON = "settings_edit_picture_button"
  const val CHANGE_PROFILE_PICTURE_BUTTON = "settings_change_profile_picture_button"
  const val REMOVE_PROFILE_PICTURE_BUTTON = "settings_remove_profile_picture_button"

  // Remove picture confirmation dialog
  const val REMOVE_PICTURE_DIALOG = "settings_remove_picture_dialog"
  const val REMOVE_PICTURE_CONFIRM_BUTTON = "settings_remove_picture_confirm_button"
  const val REMOVE_PICTURE_CANCEL_BUTTON = "settings_remove_picture_cancel_button"

  // Edit username dialog
  const val EDIT_USERNAME_DIALOG = "settings_edit_username_dialog"
  const val EDIT_USERNAME_FIELD = "settings_edit_username_field"
  const val EDIT_USERNAME_ERROR = "settings_edit_username_error"
  const val EDIT_USERNAME_SAVE_BUTTON = "settings_edit_username_save_button"
  const val EDIT_USERNAME_CANCEL_BUTTON = "settings_edit_username_cancel_button"

  // Navigation buttons
  const val PREFERENCES_BUTTON = "settings_preferences_button"

  // Appearance section
  const val APPEARANCE_TITLE = "settings_appearance_title"
  const val THEME_SYSTEM = "settings_theme_system"
  const val THEME_LIGHT = "settings_theme_light"
  const val THEME_DARK = "settings_theme_dark"

  // Notifications & reminders section
  const val NOTIFICATIONS_TITLE = "settings_notifications_title"
  const val REMINDERS_SWITCH = "settings_reminders_switch"
  const val REMINDER_LEAD_AT_START = "settings_reminder_lead_at_start"
  const val REMINDER_LEAD_5_MIN = "settings_reminder_lead_5_min"
  const val REMINDER_LEAD_10_MIN = "settings_reminder_lead_10_min"
  const val REMINDER_LEAD_15_MIN = "settings_reminder_lead_15_min"
  const val CHANNEL_SETTINGS_BUTTON = "settings_channel_settings_button"
  const val REMINDERS_DIALOG = "settings_reminders_dialog"
  const val REMINDERS_DIALOG_CONFIRM_BUTTON = "settings_reminders_dialog_confirm_button"
  const val REMINDERS_DIALOG_CANCEL_BUTTON = "settings_reminders_dialog_cancel_button"

  // Account section
  const val ACCOUNT_TITLE = "settings_account_title"
  const val ACCOUNT_EMAIL = "settings_account_email"

  // System & info section
  const val SYSTEM_INFO_TITLE = "settings_system_info_title"
  const val APP_PERMISSIONS_BUTTON = "settings_app_permissions_button"
  const val VERSION_FOOTER = "settings_version_footer"

  // Log out
  const val LOGOUT_BUTTON = "settings_logout_button"
}

/**
 * Displays the Settings app bar and invokes the supplied back action.
 *
 * @param onBackClick Called when the navigation button is tapped.
 * @param isOffline Whether to show the "You're offline" banner under the bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsHeader(onBackClick: () -> Unit, isOffline: Boolean = false) {
  SecondaryMediumTopAppBar(
      title = stringResource(id = R.string.settings_header),
      onBackClick = onBackClick,
      isOffline = isOffline,
  )
}

/**
 * Displays the user's profile summary and profile-related actions.
 *
 * @param username Name shown in the greeting.
 * @param profilePictureUrl URL of the user's profile picture, if available; the avatar shows the
 *   default icon when it is blank, while the picture loads, and if it cannot be loaded. A progress
 *   indicator surrounds the avatar while the picture loads.
 * @param isLoading Whether the profile information is loading.
 * @param isUploadingPicture Whether the picture is being changed: the avatar then shows a progress
 *   indicator and the profile-picture action is disabled.
 * @param onEditUsernameClick Called when the username edit action is tapped.
 * @param onChangePictureClick Called when "Change profile picture" is chosen in the menu.
 * @param onRemovePictureClick Called when "Remove profile picture" is chosen in the menu, which
 *   offers it only when there is a picture.
 */
@Composable
internal fun ProfileCard(
    username: String,
    profilePictureUrl: String?,
    isLoading: Boolean,
    isUploadingPicture: Boolean,
    onEditUsernameClick: () -> Unit,
    onChangePictureClick: () -> Unit,
    onRemovePictureClick: () -> Unit,
) {
  val avatarSize = Dimens.settingsAvatarSize

  Box(modifier = Modifier.fillMaxWidth()) {
    // The card starts at the vertical middle of the avatar
    OutlinedCard(
        modifier =
            Modifier.fillMaxWidth()
                .padding(top = avatarSize / 2)
                .testTag(SettingsScreenTestTags.PROFILE_CARD),
        shape = RoundedCornerShape(Dimens.cornerMedium),
        border = BorderStroke(Dimens.borderThin, MaterialTheme.colorScheme.outlineVariant),
        colors =
            CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
          modifier =
              Modifier.fillMaxWidth()
                  .padding(top = avatarSize / 2 + Spacing.extraSmall, bottom = Spacing.small),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (isLoading) {
          // loading circle
          CircularProgressIndicator(
              modifier =
                  Modifier.size(Dimens.settingsLoadingIndicatorSize)
                      .testTag(SettingsScreenTestTags.LOADING_INDICATOR),
              strokeWidth = Dimens.progressIndicatorStrokeWidth,
          )
        } else {
          // "Hello, user!" text
          Text(
              text = stringResource(R.string.settings_greeting, username),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag(SettingsScreenTestTags.GREETING),
          )
        }
        Spacer(Modifier.height(Spacing.extraSmall))
        // Opens the flow for changing the displayed username.
        SmallEditButton(
            text = stringResource(R.string.settings_edit_username),
            onClick = onEditUsernameClick,
            testTag = SettingsScreenTestTags.EDIT_USERNAME_BUTTON,
        )
        // Opens the menu for editing the profile picture.
        EditPictureButton(
            enabled = !isUploadingPicture,
            hasPicture = !profilePictureUrl.isNullOrBlank(),
            onChangePictureClick = onChangePictureClick,
            onRemovePictureClick = onRemovePictureClick,
        )
      }
    }

    // Displays the user's profile picture, or the generic avatar icon when there is none.
    Box(
        modifier =
            Modifier.size(avatarSize)
                .align(Alignment.TopCenter)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                .testTag(SettingsScreenTestTags.AVATAR),
        contentAlignment = Alignment.Center,
    ) {
      // Reset for each new URL, so the ring is already there when the upload indicator turns off.
      var isImageLoading by
          remember(profilePictureUrl) { mutableStateOf(!profilePictureUrl.isNullOrBlank()) }
      // The default icon stands in without a picture, while it loads and if it cannot be loaded.
      AvatarPicture(
          pictureUrl = profilePictureUrl,
          modifier = Modifier.fillMaxSize(),
          contentDescription = stringResource(R.string.settings_profile_picture),
          onLoadingChanged = { isImageLoading = it },
      ) {
        DefaultAvatarIcon()
      }

      // A ring around the avatar while a new picture is prepared, uploaded and saved, and while
      // any picture is downloaded.
      if (isUploadingPicture || isImageLoading) {
        CircularProgressIndicator(
            modifier =
                Modifier.fillMaxSize().testTag(SettingsScreenTestTags.PICTURE_UPLOADING_INDICATOR),
            strokeWidth = Dimens.progressIndicatorStrokeWidth,
        )
      }
    }
  }
}

/**
 * Displays the "Edit profile picture" action, which opens a menu of the ways to edit it.
 *
 * @param enabled Whether the menu can be opened; when false the action is greyed out.
 * @param hasPicture Whether there is a picture to remove; the remove item is hidden without one.
 * @param onChangePictureClick Called when "Change profile picture" is chosen; the menu closes
 *   first.
 * @param onRemovePictureClick Called when "Remove profile picture" is chosen; the menu closes
 *   first.
 */
@Composable
private fun EditPictureButton(
    enabled: Boolean,
    hasPicture: Boolean,
    onChangePictureClick: () -> Unit,
    onRemovePictureClick: () -> Unit,
) {
  var isMenuOpen by remember { mutableStateOf(false) }

  // The box anchors the menu to the button rather than to the whole card.
  Box {
    SmallEditButton(
        text = stringResource(R.string.settings_edit_profile_picture),
        onClick = { isMenuOpen = true },
        testTag = SettingsScreenTestTags.EDIT_PICTURE_BUTTON,
        enabled = enabled,
    )
    DropdownMenu(
        expanded = isMenuOpen,
        onDismissRequest = { isMenuOpen = false },
        shape = RoundedCornerShape(Dimens.cornerMedium),
    ) {
      DropdownMenuItem(
          text = { Text(stringResource(R.string.settings_change_profile_picture)) },
          // Decorative: the item's text already says what it does.
          leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
          onClick = {
            isMenuOpen = false
            onChangePictureClick()
          },
          modifier = Modifier.testTag(SettingsScreenTestTags.CHANGE_PROFILE_PICTURE_BUTTON),
      )
      if (hasPicture) {
        HorizontalDivider()
        // In the error color, to set the destructive action apart.
        DropdownMenuItem(
            text = { Text(stringResource(R.string.settings_remove_profile_picture)) },
            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            colors =
                MenuDefaults.itemColors(
                    textColor = MaterialTheme.colorScheme.error,
                    leadingIconColor = MaterialTheme.colorScheme.error,
                ),
            onClick = {
              isMenuOpen = false
              onRemovePictureClick()
            },
            modifier = Modifier.testTag(SettingsScreenTestTags.REMOVE_PROFILE_PICTURE_BUTTON),
        )
      }
    }
  }
}

/**
 * Asks the user to confirm that their profile picture should be removed.
 *
 * The dialog only reports the answer; showing and hiding it is up to the caller.
 *
 * @param onConfirm Called when the user taps "Remove".
 * @param onDismiss Called when the user taps "Cancel", outside the dialog, or goes back.
 */
@Composable
internal fun RemovePictureDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(SettingsScreenTestTags.REMOVE_PICTURE_DIALOG),
      shape = RoundedCornerShape(Dimens.cornerMedium),
      title = { Text(stringResource(R.string.settings_remove_picture_dialog_title)) },
      text = { Text(stringResource(R.string.settings_remove_picture_dialog_message)) },
      confirmButton = {
        // In the error color, as the picture cannot be brought back.
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.testTag(SettingsScreenTestTags.REMOVE_PICTURE_CONFIRM_BUTTON),
            colors =
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(stringResource(R.string.settings_remove_picture_confirm))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(SettingsScreenTestTags.REMOVE_PICTURE_CANCEL_BUTTON),
        ) {
          Text(stringResource(R.string.settings_remove_picture_cancel))
        }
      },
  )
}

/**
 * Explains that the "Session reminders" switch is changed in Android's settings, and offers to open
 * them.
 *
 * The dialog only reports the answer; showing and hiding it is up to the caller.
 *
 * @param dialog Which explanation to show.
 * @param onConfirm Called when the user taps the button that leads to Android's settings.
 * @param onDismiss Called when the user taps "Cancel", outside the dialog, or goes back.
 */
@Composable
internal fun ReminderSettingsDialog(
    dialog: ReminderDialog,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  val (titleRes, messageRes, confirmRes) =
      when (dialog) {
        ReminderDialog.OPEN_SETTINGS ->
            Triple(
                R.string.settings_reminders_open_title,
                R.string.settings_reminders_open_message,
                R.string.settings_reminders_open_confirm,
            )
        ReminderDialog.CHANNEL_OFF ->
            Triple(
                R.string.settings_reminders_channel_title,
                R.string.settings_reminders_channel_message,
                R.string.settings_reminders_channel_confirm,
            )
        ReminderDialog.TURN_OFF ->
            Triple(
                R.string.settings_reminders_off_title,
                R.string.settings_reminders_off_message,
                R.string.settings_reminders_off_confirm,
            )
      }
  AlertDialog(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(SettingsScreenTestTags.REMINDERS_DIALOG),
      shape = RoundedCornerShape(Dimens.cornerMedium),
      title = { Text(stringResource(titleRes)) },
      text = { Text(stringResource(messageRes)) },
      confirmButton = {
        TextButton(
            onClick = onConfirm,
            modifier = Modifier.testTag(SettingsScreenTestTags.REMINDERS_DIALOG_CONFIRM_BUTTON),
        ) {
          Text(stringResource(confirmRes))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(SettingsScreenTestTags.REMINDERS_DIALOG_CANCEL_BUTTON),
        ) {
          Text(stringResource(R.string.settings_reminders_dialog_cancel))
        }
      },
  )
}

/**
 * Displays the generic person icon used as the avatar placeholder. It has no description of its
 * own: the avatar it sits in describes both the placeholder and the picture.
 */
@Composable
internal fun DefaultAvatarIcon() {
  // The tag tells the placeholder apart from a loaded picture.
  Box(
      modifier = Modifier.fillMaxSize().testTag(SettingsScreenTestTags.DEFAULT_AVATAR_ICON),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        imageVector = Icons.Outlined.Person,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(Dimens.settingsAvatarIconSize),
    )
  }
}

/**
 * Displays a compact text action with an edit icon.
 *
 * @param text Text describing the action.
 * @param onClick Action invoked when tapped.
 * @param testTag Test tag applied for UI tests.
 * @param enabled Whether the action can be tapped; when false it is greyed out.
 */
@Composable
internal fun SmallEditButton(
    text: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
  val color =
      if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
      modifier =
          Modifier.testTag(testTag)
              .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
              .padding(
                  horizontal = Spacing.medium,
                  vertical = Dimens.settingsEditButtonVerticalPadding,
              ),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        imageVector = Icons.Outlined.Edit,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(Dimens.iconSizeSmall),
    )
    Spacer(Modifier.width(Spacing.small))
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = color)
  }
}

/**
 * Displays a full-width pill button with a leading icon.
 *
 * @param icon Icon representing the destination or action.
 * @param text Button label.
 * @param onClick Action invoked when tapped.
 * @param testTag Test tag applied for UI tests.
 * @param enabled Whether the button can be tapped; when false it is dimmed and ignores taps.
 */
@Composable
internal fun SettingsPillButton(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = Dimens.settingsHorizontalPadding)
              .height(Dimens.settingsPillButtonHeight)
              .alpha(if (enabled) 1f else Dimens.SETTINGS_DISABLED_ALPHA)
              .testTag(testTag),
      shape = CircleShape,
      // The disabled colors are the enabled ones: the dimming above is what shows the state.
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
              disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
      elevation = null,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
      Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(Dimens.settingsPillIconSize),
      )
      Spacer(Modifier.width(Spacing.medium))
      Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
  }
}

/**
 * Displays the full-width logout button.
 *
 * @param onClick Action invoked to sign the user out.
 */
@Composable
internal fun LogoutButton(onClick: () -> Unit) {
  Button(
      onClick = onClick,
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = Dimens.settingsHorizontalPadding)
              .height(Dimens.settingsLogoutButtonHeight)
              .testTag(SettingsScreenTestTags.LOGOUT_BUTTON),
      shape = CircleShape,
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
          ),
  ) {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.Logout,
        contentDescription = null,
        modifier = Modifier.size(Dimens.iconSizeMedium),
    )
    Spacer(Modifier.width(Spacing.small))
    Text(
        text = stringResource(R.string.settings_logout_button),
        style = MaterialTheme.typography.labelLarge,
    )
  }
}

// ---------------------------------------------------------------------------
// App settings sections
// ---------------------------------------------------------------------------

/** Theme choices offered in the Appearance section, in display order. */
internal enum class ThemeOption(
    val mode: ThemeMode,
    @StringRes val labelRes: Int,
    val testTag: String,
) {
  SYSTEM(ThemeMode.SYSTEM, R.string.settings_theme_system, SettingsScreenTestTags.THEME_SYSTEM),
  LIGHT(ThemeMode.LIGHT, R.string.settings_theme_light, SettingsScreenTestTags.THEME_LIGHT),
  DARK(ThemeMode.DARK, R.string.settings_theme_dark, SettingsScreenTestTags.THEME_DARK),
}

/** Reminder lead times offered in the Notifications and reminders section, in display order. */
internal enum class ReminderLeadOption(
    val minutes: Int,
    @StringRes val labelRes: Int,
    val testTag: String,
) {
  AT_START(
      0,
      R.string.settings_reminder_lead_at_start,
      SettingsScreenTestTags.REMINDER_LEAD_AT_START,
  ),
  FIVE_MIN(
      5,
      R.string.settings_reminder_lead_5_min,
      SettingsScreenTestTags.REMINDER_LEAD_5_MIN,
  ),
  TEN_MIN(
      10,
      R.string.settings_reminder_lead_10_min,
      SettingsScreenTestTags.REMINDER_LEAD_10_MIN,
  ),
  FIFTEEN_MIN(
      15,
      R.string.settings_reminder_lead_15_min,
      SettingsScreenTestTags.REMINDER_LEAD_15_MIN,
  ),
}

/**
 * Displays a titled group of settings, aligned with the pill buttons of the Settings screen.
 *
 * @param title Section title.
 * @param titleTestTag Test tag applied to the title for UI tests.
 * @param content Controls shown under the title.
 */
@Composable
internal fun SettingsSection(
    title: String,
    titleTestTag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
  Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.settingsHorizontalPadding),
      verticalArrangement = Arrangement.spacedBy(Spacing.small),
  ) {
    SectionLabel(text = title, testTag = titleTestTag)
    content()
  }
}

/**
 * Displays the System / Light / Dark choice for the app theme.
 *
 * @param selected Currently selected theme mode.
 * @param onSelect Called with the mode the user picks.
 */
@Composable
internal fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
  SegmentedChoiceRow(
      items = ThemeOption.entries,
      isSelected = { it.mode == selected },
      onClick = { onSelect(it.mode) },
      label = { stringResource(it.labelRes) },
      testTag = { it.testTag },
      role = Role.RadioButton,
  )
}

/**
 * Displays the choice of how long before a session its reminder is due.
 *
 * @param selectedMinutes Currently selected lead time in minutes.
 * @param enabled Whether the choice can be changed; when false it is dimmed and ignores taps.
 * @param onSelect Called with the lead time, in minutes, that the user picks.
 */
@Composable
internal fun ReminderLeadSelector(
    selectedMinutes: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
  SegmentedChoiceRow(
      items = ReminderLeadOption.entries,
      isSelected = { it.minutes == selectedMinutes },
      onClick = { onSelect(it.minutes) },
      label = { stringResource(it.labelRes) },
      testTag = { it.testTag },
      role = Role.RadioButton,
      modifier = Modifier.alpha(if (enabled) 1f else Dimens.SETTINGS_DISABLED_ALPHA),
      enabled = enabled,
  )
}

/**
 * Displays the button that opens the system page where the user chooses the sound and vibration of
 * the reminders.
 *
 * @param enabled Whether the button can be tapped; when false it is dimmed and ignores taps.
 * @param onClick Called when the button is tapped.
 */
@Composable
internal fun NotificationChannelButton(enabled: Boolean, onClick: () -> Unit) {
  SettingsPillButton(
      icon = Icons.Outlined.Notifications,
      text = stringResource(R.string.settings_notification_channel),
      onClick = onClick,
      testTag = SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON,
      enabled = enabled,
  )
}

/**
 * Displays a labelled switch; the whole row can be tapped to toggle it.
 *
 * @param text Label of the setting.
 * @param checked Whether the setting is on.
 * @param onCheckedChange Called with the new value when the user toggles the row.
 * @param testTag Test tag applied to the row for UI tests.
 * @param enabled Whether the row can be toggled.
 */
@Composable
internal fun SettingsSwitchRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .toggleable(
                  value = checked,
                  enabled = enabled,
                  role = Role.Switch,
                  onValueChange = onCheckedChange,
              )
              .padding(vertical = Dimens.settingsSwitchRowVerticalPadding)
              .testTag(testTag),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(Spacing.small))
    // The row handles the tap, so the switch itself only shows the state.
    Switch(checked = checked, onCheckedChange = null, enabled = enabled)
  }
}

/**
 * Displays a read-only label with its value.
 *
 * @param label Label of the information.
 * @param value Value shown at the end of the row.
 * @param valueTestTag Test tag applied to the value for UI tests.
 */
@Composable
internal fun SettingsInfoRow(label: String, value: String, valueTestTag: String) {
  Row(
      modifier =
          Modifier.fillMaxWidth().padding(vertical = Dimens.settingsSwitchRowVerticalPadding),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.width(Spacing.medium))
    Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f).testTag(valueTestTag),
    )
  }
}

/**
 * Displays the app permissions button of the system and info section.
 *
 * @param onClick Called when the button is tapped.
 */
@Composable
internal fun AppPermissionsButton(onClick: () -> Unit) {
  SettingsPillButton(
      icon = Icons.Outlined.Lock,
      text = stringResource(R.string.settings_app_permissions),
      onClick = onClick,
      testTag = SettingsScreenTestTags.APP_PERMISSIONS_BUTTON,
  )
}

/**
 * Displays the subtle footer with the app version.
 *
 * @param versionName Version name of the app.
 */
@Composable
internal fun AppVersionFooter(versionName: String) {
  Text(
      text = stringResource(R.string.settings_app_version, versionName),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().testTag(SettingsScreenTestTags.VERSION_FOOTER),
  )
}

/** URI scheme that identifies an app by its package name in Android settings intents. */
private const val PACKAGE_URI_SCHEME = "package"

/**
 * Opens Android's application details screen for this app, where the user manages its permissions.
 *
 * Does nothing when the device has no screen that handles the request.
 *
 * @param context Context used to start the screen.
 */
internal fun openAppPermissionsSettings(context: Context) {
  startSettingsScreen(
      context,
      Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.fromParts(PACKAGE_URI_SCHEME, context.packageName, null),
      ),
  )
}

/**
 * Opens Android's notification settings page of the session reminders channel, where the user
 * chooses its sound and vibration.
 *
 * Does nothing when the device has no screen that handles the request.
 *
 * @param context Context used to start the screen.
 */
internal fun openChannelNotificationSettings(context: Context) {
  startSettingsScreen(context, NotificationSettingsIntents.channelSettings(context))
}

/**
 * Opens Android's notification settings page of this app, where the user turns its notifications on
 * or off.
 *
 * Does nothing when the device has no screen that handles the request.
 *
 * @param context Context used to start the screen.
 */
internal fun openAppNotificationSettings(context: Context) {
  startSettingsScreen(context, NotificationSettingsIntents.appNotificationSettings(context))
}

/** Starts the Android settings screen of [intent]; does nothing if the device has none. */
private fun startSettingsScreen(context: Context, intent: Intent) {
  try {
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    // No settings screen to show; there is nothing else the app can offer here.
  }
}
