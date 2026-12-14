// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini AI Agent
package com.android.sample.ui.settings

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.sample.BuildConfig
import com.android.sample.R
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.ThemeMode
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/**
 * Collects the settings UI state and connects screen actions to the [SettingsViewModel].
 *
 * Displays errors from the ViewModel in a snackbar and clears them after they are shown. Choosing
 * "Change profile picture" opens the system photo picker, restricted to images, and hands the
 * chosen image to the ViewModel. Choosing "Remove profile picture" asks for confirmation before the
 * ViewModel removes it. Changes to the theme and the reminder lead time are handed to the
 * ViewModel, which saves them on the device. The reminders switch shows what the device allows and
 * leads to the system permission dialog or Android's settings (see [NotificationReminders]). The
 * "Notification sound & vibration" button opens Android's page for the reminders channel, and the
 * "App permissions" button opens Android's details screen for this app.
 *
 * @param viewModel ViewModel supplying settings state and the sign-out, picture and app settings
 *   actions.
 * @param modifier Modifier applied to the settings screen.
 * @param onBackClick Called when the user taps the back button.
 * @param onModifyPreferencesClick Called when the user opens preference settings.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = settingsViewModel(),
    onBackClick: () -> Unit = {},
    onModifyPreferencesClick: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  // The reminders switch follows what the device allows, not a value saved by the app.
  val reminders = rememberNotificationReminders()

  // Whether the removal awaits confirmation. It survives rotation, and is reset when the picture
  // changes, so a confirmation never applies to a picture the user was not asked about.
  var isConfirmingRemoval by rememberSaveable(uiState.profilePictureUrl) { mutableStateOf(false) }

  // The photo picker needs no storage permission; it returns null when the user closes it.
  val pickPicture =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onPictureSelected(uri?.toString())
      }

  // Resolve the error text here rather than in the ViewModel, so it follows the device language.
  val errorMessage = uiState.error?.let { stringResource(it.toMessageRes()) }

  // Show errors from the ViewModel in a snackbar, then clear them.
  LaunchedEffect(errorMessage) {
    errorMessage?.let { message ->
      snackbarHostState.showSnackbar(message)
      viewModel.clearError()
    }
  }

  // Render the UI from the latest state and route user actions to their handlers.
  SettingsScreenStateless(
      modifier = modifier,
      username = uiState.username ?: stringResource(R.string.default_username),
      profilePictureUrl = uiState.profilePictureUrl,
      isLoading = uiState.isLoading,
      isUploadingPicture = uiState.isUploadingPicture,
      snackbarHostState = snackbarHostState,
      onBackClick = onBackClick,
      onEditUsernameClick = viewModel::openUsernameEditor,
      onChangePictureClick = {
        pickPicture.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      },
      onRemovePictureClick = { isConfirmingRemoval = true },
      onModifyPreferencesClick = onModifyPreferencesClick,
      onLogoutClick = { viewModel.signOut() },
      isOffline = uiState.isOffline,
      email = uiState.email,
      appSettings = uiState.appSettings,
      appVersionName = BuildConfig.VERSION_NAME,
      onThemeModeChange = viewModel::onThemeModeChange,
      remindersAllowed = reminders.allowed,
      appNotificationsAllowed = reminders.appAllowed,
      onRemindersSwitchChange = reminders::onSwitchChange,
      onReminderLeadMinutesChange = viewModel::onReminderLeadMinutesChange,
      onChannelSettingsClick = { openChannelNotificationSettings(context) },
      onAppPermissionsClick = { openAppPermissionsSettings(context) },
  )

  // Nothing is removed until the user confirms.
  if (isConfirmingRemoval) {
    RemovePictureDialog(
        onConfirm = {
          isConfirmingRemoval = false
          viewModel.onRemovePicture()
        },
        onDismiss = { isConfirmingRemoval = false },
    )
  }

  // The reminders are turned on or off in Android's settings; the dialog leads the user there.
  reminders.dialog?.let { dialog ->
    ReminderSettingsDialog(
        dialog = dialog,
        onConfirm = reminders::confirmDialog,
        onDismiss = reminders::dismissDialog,
    )
  }

  // The dialog is driven by the ViewModel, so its content survives recomposition and rotation.
  uiState.usernameEdit?.let { edit ->
    EditUsernameDialog(
        state = edit,
        onInputChange = viewModel::onUsernameInputChange,
        onSave = viewModel::saveUsername,
        onDismiss = viewModel::dismissUsernameEditor,
    )
  }
}

/**
 * Renders the Settings screen from explicit state and event callbacks.
 *
 * Keeping this composable stateless makes the UI independently previewable and testable. The
 * content scrolls vertically, so every section stays reachable at the largest font size.
 *
 * @param modifier Modifier applied to the screen.
 * @param username Name displayed in the profile card.
 * @param profilePictureUrl URL of the user's profile picture, if available.
 * @param isLoading Whether profile information is still loading.
 * @param isUploadingPicture Whether the profile picture is being changed; the avatar then shows a
 *   progress indicator and the edit button is disabled.
 * @param snackbarHostState State used to display screen snackbars.
 * @param onBackClick Called when the user taps the back button.
 * @param onEditUsernameClick Called when the user requests to edit their username.
 * @param onChangePictureClick Called when the user chooses to upload a new profile picture.
 * @param onRemovePictureClick Called when the user chooses to remove their profile picture; nothing
 *   is confirmed yet.
 * @param onModifyPreferencesClick Called when the user opens preference settings.
 * @param onLogoutClick Called when the user taps the logout button.
 * @param isOffline Whether to show the "You're offline" banner under the header.
 * @param email Google email of the signed-in user, or null when signed out; a placeholder is shown
 *   in its place.
 * @param appSettings Current device-local app settings shown by the Appearance and Notifications &
 *   reminders sections.
 * @param appVersionName Version name shown in the footer.
 * @param onThemeModeChange Called with the theme mode the user picks.
 * @param remindersAllowed Whether the device allows this app's notifications; the session reminders
 *   switch shows it, and the lead time is locked while it is false.
 * @param appNotificationsAllowed Whether the device allows this app's notifications at all, even
 *   with the "Session reminders" category switched off. The sound and vibration button, which opens
 *   the page of that category, is locked only while it is false.
 * @param onRemindersSwitchChange Called with the state the user wants for the session reminders
 *   switch. The switch itself keeps showing [remindersAllowed] until the device changes.
 * @param onReminderLeadMinutesChange Called with the reminder lead time, in minutes, the user
 *   picks.
 * @param onChannelSettingsClick Called when the user opens the sound and vibration settings of the
 *   reminders.
 * @param onAppPermissionsClick Called when the user opens the app permissions.
 */
@Composable
fun SettingsScreenStateless(
    modifier: Modifier = Modifier,
    username: String = stringResource(R.string.default_username),
    profilePictureUrl: String? = null,
    isLoading: Boolean = true,
    isUploadingPicture: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBackClick: () -> Unit = {},
    onEditUsernameClick: () -> Unit = {},
    onChangePictureClick: () -> Unit = {},
    onRemovePictureClick: () -> Unit = {},
    onModifyPreferencesClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    isOffline: Boolean = false,
    email: String? = null,
    appSettings: AppSettings = AppSettings(),
    appVersionName: String = "",
    onThemeModeChange: (ThemeMode) -> Unit = {},
    remindersAllowed: Boolean = true,
    appNotificationsAllowed: Boolean = true,
    onRemindersSwitchChange: (Boolean) -> Unit = {},
    onReminderLeadMinutesChange: (Int) -> Unit = {},
    onChannelSettingsClick: () -> Unit = {},
    onAppPermissionsClick: () -> Unit = {},
) {
  Scaffold(
      modifier = modifier.fillMaxSize().testTag(SettingsScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      // The header and the footer handle the system insets themselves.
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = { SettingsHeader(onBackClick = onBackClick, isOffline = isOffline) },
      snackbarHost = {
        SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding())
      },
  ) { innerPadding ->
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.settingsHorizontalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(Modifier.height(Spacing.medium))

      // Shows the user's name and profile actions; displays a loading indicator while needed.
      ProfileCard(
          username = username,
          profilePictureUrl = profilePictureUrl,
          isLoading = isLoading,
          isUploadingPicture = isUploadingPicture,
          onEditUsernameClick = onEditUsernameClick,
          onChangePictureClick = onChangePictureClick,
          onRemovePictureClick = onRemovePictureClick,
      )

      Spacer(Modifier.height(Spacing.large))

      // Opens the study preference settings.
      SettingsPillButton(
          icon = Icons.Outlined.FavoriteBorder,
          text = stringResource(R.string.settings_preferences_button),
          onClick = onModifyPreferencesClick,
          testTag = SettingsScreenTestTags.PREFERENCES_BUTTON,
      )

      Spacer(Modifier.height(Spacing.large))

      // Chooses between the System, Light and Dark appearance of the whole app.
      SettingsSection(
          title = stringResource(R.string.settings_appearance_title),
          titleTestTag = SettingsScreenTestTags.APPEARANCE_TITLE,
      ) {
        ThemeSelector(selected = appSettings.themeMode, onSelect = onThemeModeChange)
      }

      Spacer(Modifier.height(Spacing.large))

      // Turns session reminders on or off, picks how early they are due, and opens the system
      // page for their sound and vibration; the last two are locked while the reminders are off.
      SettingsSection(
          title = stringResource(R.string.settings_notifications_title),
          titleTestTag = SettingsScreenTestTags.NOTIFICATIONS_TITLE,
      ) {
        SettingsSwitchRow(
            text = stringResource(R.string.settings_session_reminders),
            checked = remindersAllowed,
            onCheckedChange = onRemindersSwitchChange,
            testTag = SettingsScreenTestTags.REMINDERS_SWITCH,
        )
        ReminderLeadSelector(
            selectedMinutes = appSettings.reminderLeadMinutes,
            enabled = remindersAllowed,
            onSelect = onReminderLeadMinutesChange,
        )
        // Also open with only the category off: its page is where the user turns it back on.
        NotificationChannelButton(
            enabled = appNotificationsAllowed,
            onClick = onChannelSettingsClick,
        )
      }

      Spacer(Modifier.height(Spacing.large))

      // Shows which Google account is signed in, or a placeholder when nobody is.
      SettingsSection(
          title = stringResource(R.string.settings_account_title),
          titleTestTag = SettingsScreenTestTags.ACCOUNT_TITLE,
      ) {
        SettingsInfoRow(
            label = stringResource(R.string.settings_account_email_label),
            value = email ?: stringResource(R.string.settings_account_signed_out),
            valueTestTag = SettingsScreenTestTags.ACCOUNT_EMAIL,
        )
      }

      Spacer(Modifier.height(Spacing.large))

      // Opens the Android screen where the user manages the permissions of this app.
      SettingsSection(
          title = stringResource(R.string.settings_system_info_title),
          titleTestTag = SettingsScreenTestTags.SYSTEM_INFO_TITLE,
      ) {
        AppPermissionsButton(onClick = onAppPermissionsClick)
      }

      Spacer(Modifier.height(Spacing.extraLarge))

      // Signs the user out through the callback supplied by the stateful screen.
      LogoutButton(onClick = onLogoutClick)

      Spacer(Modifier.height(Spacing.large))

      // Subtle footer with the installed app version.
      AppVersionFooter(versionName = appVersionName)

      Spacer(Modifier.navigationBarsPadding().height(Spacing.extraExtraLarge))
    }
  }
}

/**
 * Preview of the Settings screen in the light theme with profile loading complete.
 *
 * Dynamic color is switched off because the preview renderer cannot resolve wallpaper colors.
 */
@Preview(showBackground = true, heightDp = Dimens.SETTINGS_PREVIEW_HEIGHT_DP)
@Composable
fun SettingsScreenPreview() {
  DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
    SettingsScreenStateless(
        isLoading = false,
    )
  }
}

/**
 * Preview of the Settings screen in the dark theme with profile loading complete.
 *
 * Dynamic color is switched off because the preview renderer cannot resolve wallpaper colors.
 */
@Preview(
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    heightDp = Dimens.SETTINGS_PREVIEW_HEIGHT_DP,
)
@Composable
fun SettingsScreenDarkPreview() {
  DidYouStudyTheme(darkTheme = true, dynamicColor = false) {
    SettingsScreenStateless(
        isLoading = false,
    )
  }
}
