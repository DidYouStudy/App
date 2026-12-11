// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.settings

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.BuildConfig
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.notification.NotificationPermissionStore
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.profile.ImageCompressor
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.AppSettingsRepository
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import com.android.sample.model.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * UI tests for the app settings sections of the Settings screen: Appearance, Notifications &
 * reminders, Account and System & info, plus the version footer.
 *
 * The first group drives the stateless screen with explicit state, the second group wires the real
 * [SettingsScreen] to a real [SettingsViewModel] backed by an in-memory settings repository. The
 * emulated screen is small on purpose, so most nodes must be scrolled into view first.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w320dp-h470dp")
class SettingsScreenAppSettingsTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val context: Context = ApplicationProvider.getApplicationContext()

  private lateinit var authRepository: AuthRepository
  private lateinit var profileRepository: ProfileRepository

  @Before
  fun setUp() {
    authRepository = mock()
    profileRepository = mock()
    whenever(authRepository.currentUser).thenReturn(MutableStateFlow(null))
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  private fun str(id: Int): String = context.getString(id)

  /** Sets whether the device allows the app's notifications, as the user does in the system. */
  private fun setNotificationsAllowed(allowed: Boolean) {
    val application = shadowOf(ApplicationProvider.getApplicationContext<Application>())
    if (allowed) {
      application.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      application.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  /** Scrolls the node with [tag] into view and returns it. */
  private fun scrolledTo(tag: String): SemanticsNodeInteraction =
      composeTestRule.onNodeWithTag(tag).performScrollTo()

  /** Shows the stateless screen with the given state; every callback is optional. */
  private fun setStatelessContent(
      settings: AppSettings = AppSettings(),
      email: String? = null,
      appVersionName: String = VERSION_NAME,
      onThemeModeChange: (ThemeMode) -> Unit = {},
      remindersAllowed: Boolean = true,
      appNotificationsAllowed: Boolean = true,
      onRemindersSwitchChange: (Boolean) -> Unit = {},
      onReminderLeadMinutesChange: (Int) -> Unit = {},
      onChannelSettingsClick: () -> Unit = {},
      onAppPermissionsClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SettingsScreenStateless(
          isLoading = false,
          email = email,
          appSettings = settings,
          appVersionName = appVersionName,
          onThemeModeChange = onThemeModeChange,
          remindersAllowed = remindersAllowed,
          appNotificationsAllowed = appNotificationsAllowed,
          onRemindersSwitchChange = onRemindersSwitchChange,
          onReminderLeadMinutesChange = onReminderLeadMinutesChange,
          onChannelSettingsClick = onChannelSettingsClick,
          onAppPermissionsClick = onAppPermissionsClick,
      )
    }
  }

  /** Shows the stateful screen on a real ViewModel that uses [settings]. */
  private fun setStatefulContent(
      settings: AppSettingsRepository = InMemoryAppSettingsRepository(),
      user: UserAccount? = null,
  ) {
    if (user != null) {
      whenever(authRepository.currentUser).thenReturn(MutableStateFlow(user))
      runBlocking {
        whenever(profileRepository.getProfile(user.uid)).thenReturn(Result.success(null))
      }
    }
    val viewModel =
        SettingsViewModel(
            authRepository,
            profileRepository,
            mock<ProfilePictureRepository>(),
            mock<ImageCompressor>(),
            appSettingsRepository = settings,
        )
    composeTestRule.setContent { SettingsScreen(viewModel = viewModel) }
  }

  private fun assertFooterText(expectedVersion: String) {
    scrolledTo(SettingsScreenTestTags.VERSION_FOOTER)
        .assertTextEquals(context.getString(R.string.settings_app_version, expectedVersion))
  }

  // ---------------------------------------------------------------------------
  // Removed friends button
  // ---------------------------------------------------------------------------

  @Test
  fun manageFriendsButtonAndNotImplementedLabelAreAbsent() {
    setStatelessContent()

    composeTestRule.onAllNodesWithText("Manage friends", substring = true, ignoreCase = true).let {
      assertEquals(0, it.fetchSemanticsNodes().size)
    }
    composeTestRule.onNodeWithText(str(R.string.not_implemented)).assertDoesNotExist()
  }

  // ---------------------------------------------------------------------------
  // Sections and scrolling
  // ---------------------------------------------------------------------------

  @Test
  fun everySectionTitleIsShown() {
    setStatelessContent()

    mapOf(
            SettingsScreenTestTags.APPEARANCE_TITLE to R.string.settings_appearance_title,
            SettingsScreenTestTags.NOTIFICATIONS_TITLE to R.string.settings_notifications_title,
            SettingsScreenTestTags.ACCOUNT_TITLE to R.string.settings_account_title,
            SettingsScreenTestTags.SYSTEM_INFO_TITLE to R.string.settings_system_info_title,
        )
        .forEach { (tag, title) ->
          scrolledTo(tag).assertIsDisplayed().assertTextEquals(str(title))
        }
  }

  @Test
  fun contentScrollsSoTheFooterCanBeReached() {
    setStatelessContent()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.VERSION_FOOTER).assertIsNotDisplayed()
    scrolledTo(SettingsScreenTestTags.VERSION_FOOTER).assertIsDisplayed()
    scrolledTo(SettingsScreenTestTags.LOGOUT_BUTTON).assertIsDisplayed()
  }

  @Test
  fun contentStaysReachableAtTheLargestFontScale() {
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalDensity provides Density(density = LocalDensity.current.density, fontScale = 2f)
      ) {
        SettingsScreenStateless(isLoading = false, appVersionName = VERSION_NAME)
      }
    }

    scrolledTo(SettingsScreenTestTags.APP_PERMISSIONS_BUTTON).assertIsDisplayed()
    scrolledTo(SettingsScreenTestTags.VERSION_FOOTER).assertIsDisplayed()
  }

  @Test
  fun previewsRenderTheWholeScreen() {
    composeTestRule.setContent { SettingsScreenPreview() }
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.SCREEN).assertIsDisplayed()
  }

  @Test
  fun darkPreviewRendersTheWholeScreen() {
    composeTestRule.setContent { SettingsScreenDarkPreview() }
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.SCREEN).assertIsDisplayed()
  }

  // ---------------------------------------------------------------------------
  // Appearance
  // ---------------------------------------------------------------------------

  @Test
  fun themeOptionsAreShownInTheOrderSystemLightDark() {
    setStatelessContent()

    val tags =
        listOf(
            SettingsScreenTestTags.THEME_SYSTEM,
            SettingsScreenTestTags.THEME_LIGHT,
            SettingsScreenTestTags.THEME_DARK,
        )
    val labels =
        listOf(
            R.string.settings_theme_system,
            R.string.settings_theme_light,
            R.string.settings_theme_dark,
        )
    tags.zip(labels).forEach { (tag, label) ->
      scrolledTo(tag).assertIsDisplayed().assertTextEquals(str(label))
    }
    val lefts = tags.map { scrolledTo(it).getUnclippedBoundsInRoot().left }
    assertEquals(lefts.sorted(), lefts)
    assertEquals(3, lefts.distinct().size)
  }

  @Test
  fun systemThemeIsSelectedByDefault() {
    setStatelessContent()

    scrolledTo(SettingsScreenTestTags.THEME_SYSTEM).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.THEME_LIGHT).assertIsNotSelected()
    scrolledTo(SettingsScreenTestTags.THEME_DARK).assertIsNotSelected()
  }

  @Test
  fun selectedThemeFollowsTheState() {
    setStatelessContent(settings = AppSettings(themeMode = ThemeMode.DARK))

    scrolledTo(SettingsScreenTestTags.THEME_DARK).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.THEME_SYSTEM).assertIsNotSelected()
  }

  @Test
  fun tappingAThemeReportsTheMode() {
    val picked = mutableListOf<ThemeMode>()
    setStatelessContent(onThemeModeChange = { picked += it })

    scrolledTo(SettingsScreenTestTags.THEME_LIGHT).performClick()
    scrolledTo(SettingsScreenTestTags.THEME_DARK).performClick()
    scrolledTo(SettingsScreenTestTags.THEME_SYSTEM).performClick()

    assertEquals(listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM), picked)
  }

  // ---------------------------------------------------------------------------
  // Notifications & reminders
  // ---------------------------------------------------------------------------

  @Test
  fun sessionRemindersSwitchIsLabelledAndOnByDefault() {
    setStatelessContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH)
        .assertIsDisplayed()
        .assertTextEquals(str(R.string.settings_session_reminders))
        .assertIsOn()
  }

  @Test
  fun sessionRemindersSwitchShowsAnOffState() {
    setStatelessContent(remindersAllowed = false)

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
  }

  @Test
  fun togglingSessionRemindersReportsTheNewValue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(onRemindersSwitchChange = { values += it })

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    assertEquals(listOf(false), values)
  }

  @Test
  fun turningRemindersOnReportsTrue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(remindersAllowed = false, onRemindersSwitchChange = { values += it })

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    assertEquals(listOf(true), values)
  }

  @Test
  fun leadTimeOptionsAreShownInOrderWithTenMinutesSelectedByDefault() {
    setStatelessContent()

    val options =
        listOf(
            SettingsScreenTestTags.REMINDER_LEAD_AT_START to
                R.string.settings_reminder_lead_at_start,
            SettingsScreenTestTags.REMINDER_LEAD_5_MIN to R.string.settings_reminder_lead_5_min,
            SettingsScreenTestTags.REMINDER_LEAD_10_MIN to R.string.settings_reminder_lead_10_min,
            SettingsScreenTestTags.REMINDER_LEAD_15_MIN to R.string.settings_reminder_lead_15_min,
        )
    options.forEach { (tag, label) ->
      scrolledTo(tag).assertIsDisplayed().assertTextEquals(str(label))
    }
    val lefts = options.map { scrolledTo(it.first).getUnclippedBoundsInRoot().left }
    assertEquals(lefts.sorted(), lefts)
    assertEquals(4, lefts.distinct().size)
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_10_MIN).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_AT_START).assertIsNotSelected()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).assertIsNotSelected()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_15_MIN).assertIsNotSelected()
  }

  @Test
  fun selectedLeadTimeFollowsTheState() {
    setStatelessContent(settings = AppSettings(reminderLeadMinutes = 0))

    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_AT_START).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_10_MIN).assertIsNotSelected()
  }

  @Test
  fun tappingALeadTimeReportsItsMinutes() {
    val minutes = mutableListOf<Int>()
    setStatelessContent(onReminderLeadMinutesChange = { minutes += it })

    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_AT_START).performClick()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).performClick()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_10_MIN).performClick()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_15_MIN).performClick()

    assertEquals(listOf(0, 5, 10, 15), minutes)
  }

  @Test
  fun leadTimeSelectorIsEnabledWhileRemindersAreOn() {
    setStatelessContent()

    leadTimeTags().forEach { scrolledTo(it).assertIsEnabled() }
  }

  @Test
  fun leadTimeSelectorIsDisabledAndIgnoresTapsWhileRemindersAreOff() {
    val minutes = mutableListOf<Int>()
    setStatelessContent(
        remindersAllowed = false,
        onReminderLeadMinutesChange = { minutes += it },
    )

    leadTimeTags().forEach { tag -> scrolledTo(tag).assertIsNotEnabled().performClick() }

    assertEquals(emptyList<Int>(), minutes)
  }

  private fun leadTimeTags() =
      listOf(
          SettingsScreenTestTags.REMINDER_LEAD_AT_START,
          SettingsScreenTestTags.REMINDER_LEAD_5_MIN,
          SettingsScreenTestTags.REMINDER_LEAD_10_MIN,
          SettingsScreenTestTags.REMINDER_LEAD_15_MIN,
      )

  // ---------------------------------------------------------------------------
  // Account
  // ---------------------------------------------------------------------------

  @Test
  fun accountRowShowsTheGoogleEmail() {
    setStatelessContent(email = EMAIL)

    composeTestRule.onNodeWithText(str(R.string.settings_account_email_label)).performScrollTo()
    scrolledTo(SettingsScreenTestTags.ACCOUNT_EMAIL).assertIsDisplayed().assertTextEquals(EMAIL)
  }

  @Test
  fun accountRowShowsAPlaceholderWhenSignedOut() {
    setStatelessContent(email = null)

    scrolledTo(SettingsScreenTestTags.ACCOUNT_EMAIL)
        .assertIsDisplayed()
        .assertTextEquals(str(R.string.settings_account_signed_out))
  }

  // ---------------------------------------------------------------------------
  // Notification sound & vibration
  // ---------------------------------------------------------------------------

  /** While the reminders are on, the button is labelled and reports each tap. */
  @Test
  fun channelSettingsButtonShowsItsLabelAndReportsTaps() {
    var clicks = 0
    setStatelessContent(onChannelSettingsClick = { clicks++ })

    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertTextEquals(str(R.string.settings_notification_channel))
        .performClick()

    assertEquals(1, clicks)
  }

  /** While the app's notifications are blocked, the button is locked and a tap does nothing. */
  @Test
  fun channelSettingsButtonIsLockedWhileAppNotificationsAreOff() {
    var clicks = 0
    setStatelessContent(
        remindersAllowed = false,
        appNotificationsAllowed = false,
        onChannelSettingsClick = { clicks++ },
    )

    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON).assertIsNotEnabled().performClick()

    assertEquals(0, clicks)
  }

  /**
   * With only the "Session reminders" category off, the button stays usable: the category's page it
   * opens is where the user turns it back on.
   */
  @Test
  fun channelSettingsButtonWorksWhileOnlyTheCategoryIsOff() {
    var clicks = 0
    setStatelessContent(
        remindersAllowed = false,
        appNotificationsAllowed = true,
        onChannelSettingsClick = { clicks++ },
    )

    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON).assertIsEnabled().performClick()

    assertEquals(1, clicks)
  }

  // ---------------------------------------------------------------------------
  // System & info
  // ---------------------------------------------------------------------------

  @Test
  fun appPermissionsButtonShowsItsLabelAndReportsTaps() {
    var clicks = 0
    setStatelessContent(onAppPermissionsClick = { clicks++ })

    scrolledTo(SettingsScreenTestTags.APP_PERMISSIONS_BUTTON)
        .assertIsDisplayed()
        .assertTextEquals(str(R.string.settings_app_permissions))
        .performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun versionFooterShowsTheGivenVersion() {
    setStatelessContent(appVersionName = VERSION_NAME)

    scrolledTo(SettingsScreenTestTags.VERSION_FOOTER)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.settings_app_version, VERSION_NAME))
  }

  // ---------------------------------------------------------------------------
  // openAppPermissionsSettings
  // ---------------------------------------------------------------------------

  @Test
  fun openAppPermissionsSettingsStartsTheApplicationDetailsScreenForThisApp() {
    val started = mutableListOf<Intent>()
    val recording =
        object : ContextWrapper(context) {
          override fun startActivity(intent: Intent) {
            started += intent
          }
        }

    openAppPermissionsSettings(recording)

    assertEquals(1, started.size)
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.single().action)
    assertEquals(Uri.fromParts("package", context.packageName, null), started.single().data)
  }

  @Test
  fun openAppPermissionsSettingsDoesNothingWhenNoScreenHandlesIt() {
    val refusing =
        object : ContextWrapper(context) {
          override fun startActivity(intent: Intent) {
            throw ActivityNotFoundException()
          }
        }

    openAppPermissionsSettings(refusing)
  }

  // ---------------------------------------------------------------------------
  // openChannelNotificationSettings
  // ---------------------------------------------------------------------------

  /** The page opened is the one of the session reminders channel of this app. */
  @Test
  fun openChannelNotificationSettingsStartsThePageOfTheSessionRemindersChannel() {
    val started = mutableListOf<Intent>()
    val recording =
        object : ContextWrapper(context) {
          override fun startActivity(intent: Intent) {
            started += intent
          }
        }

    openChannelNotificationSettings(recording)

    assertEquals(1, started.size)
    assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, started.single().action)
    assertEquals(context.packageName, started.single().getStringExtra(Settings.EXTRA_APP_PACKAGE))
    assertEquals(
        SessionNotificationChannel.ID,
        started.single().getStringExtra(Settings.EXTRA_CHANNEL_ID),
    )
  }

  /** A device with no such settings screen does not crash the app. */
  @Test
  fun openChannelNotificationSettingsDoesNothingWhenNoScreenHandlesIt() {
    val refusing =
        object : ContextWrapper(context) {
          override fun startActivity(intent: Intent) {
            throw ActivityNotFoundException()
          }
        }

    openChannelNotificationSettings(refusing)
  }

  // ---------------------------------------------------------------------------
  // Stateful screen: wiring to the ViewModel and the settings repository
  // ---------------------------------------------------------------------------

  @Test
  fun statefulScreenShowsTheStoredSettings() {
    setStatefulContent(
        InMemoryAppSettingsRepository(
            AppSettings(
                themeMode = ThemeMode.DARK,
                reminderLeadMinutes = 15,
            )
        )
    )

    scrolledTo(SettingsScreenTestTags.THEME_DARK).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_15_MIN).assertIsSelected()
  }

  /** Verifies the stateful screen passes the generated app version to its footer. */
  @Test
  fun statefulScreenShowsTheBuildVersion() {
    setStatefulContent()

    assertFooterText(BuildConfig.VERSION_NAME)
  }

  @Test
  fun choosingAThemeUpdatesTheScreenAndTheRepository() {
    val repository = InMemoryAppSettingsRepository()
    setStatefulContent(repository)

    scrolledTo(SettingsScreenTestTags.THEME_DARK).performClick()
    composeTestRule.waitForIdle()

    assertEquals(ThemeMode.DARK, repository.settings.value.themeMode)
    scrolledTo(SettingsScreenTestTags.THEME_DARK).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.THEME_SYSTEM).assertIsNotSelected()

    scrolledTo(SettingsScreenTestTags.THEME_LIGHT).performClick()
    composeTestRule.waitForIdle()

    assertEquals(ThemeMode.LIGHT, repository.settings.value.themeMode)
    scrolledTo(SettingsScreenTestTags.THEME_LIGHT).assertIsSelected()
  }

  /** Picking a lead time on the real screen saves it and shows it as selected. */
  @Test
  fun choosingALeadTimeUpdatesTheScreenAndTheRepository() {
    setNotificationsAllowed(true)
    val repository = InMemoryAppSettingsRepository()
    setStatefulContent(repository)

    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).performClick()
    composeTestRule.waitForIdle()

    assertEquals(5, repository.settings.value.reminderLeadMinutes)
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).assertIsSelected()
  }

  @Test
  fun statefulScreenShowsTheSignedInEmail() {
    setStatefulContent(user = UserAccount("user-1", EMAIL, "Alice"))

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText(EMAIL).fetchSemanticsNodes().isNotEmpty()
    }
    scrolledTo(SettingsScreenTestTags.ACCOUNT_EMAIL).assertTextEquals(EMAIL)
  }

  @Test
  fun statefulScreenShowsThePlaceholderWhenSignedOut() {
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.ACCOUNT_EMAIL)
        .assertTextEquals(str(R.string.settings_account_signed_out))
  }

  @Test
  fun statefulAppPermissionsButtonOpensTheApplicationDetailsScreen() {
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.APP_PERMISSIONS_BUTTON).performClick()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    assertEquals(Uri.fromParts("package", composeTestRule.activity.packageName, null), intent.data)
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)
  }

  /** On the real screen, the button opens the channel page of the session reminders. */
  @Test
  fun statefulChannelSettingsButtonOpensTheChannelPage() {
    setNotificationsAllowed(true)
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON).performClick()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(SessionNotificationChannel.ID, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
  }

  // ---------------------------------------------------------------------------
  // Stateful screen: the reminders follow the device's notification setting
  // ---------------------------------------------------------------------------

  /** Without the device's permission the switch is off and the controls that need it are locked. */
  @Test
  fun statefulRemindersAreOffAndLockedWhenTheDeviceBlocksNotifications() {
    setNotificationsAllowed(false)
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
    leadTimeTags().forEach { scrolledTo(it).assertIsNotEnabled() }
    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON).assertIsNotEnabled()
  }

  /** While the system can still ask, tapping the switch shows its dialog and none of the app. */
  @Test
  fun tappingTheSwitchAsksTheSystemForThePermission() {
    setNotificationsAllowed(false)
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    val request = shadowOf(composeTestRule.activity).lastRequestedPermission
    assertNotNull(request)
    assertEquals(
        listOf(Manifest.permission.POST_NOTIFICATIONS),
        request.requestedPermissions.toList(),
    )
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG).assertDoesNotExist()
  }

  /** When the user taps Allow in the system dialog, the switch turns on. */
  @Test
  fun answeringAllowTurnsTheSwitchOn() {
    setNotificationsAllowed(false)
    setStatefulContent()
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()
    val request = shadowOf(composeTestRule.activity).lastRequestedPermission

    // The user taps Allow: the device now allows the notifications and the answer is delivered.
    setNotificationsAllowed(true)
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onRequestPermissionsResult(
          request.requestCode,
          request.requestedPermissions,
          intArrayOf(PackageManager.PERMISSION_GRANTED),
      )
    }
    composeTestRule.waitForIdle()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOn()
  }

  /** Once the system dialog was shown without a grant, tapping the switch explains the settings. */
  @Test
  fun tappingTheSwitchAfterTheSystemAskedOpensTheSettingsDialog() {
    setNotificationsAllowed(false)
    NotificationPermissionStore(context).markAsked()
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(str(R.string.settings_reminders_open_title)).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(str(R.string.settings_reminders_open_confirm))
        .assertIsDisplayed()
  }

  /** Turning the reminders off explains that Android's settings do it. */
  @Test
  fun tappingTheSwitchWhileOnOpensTheTurnOffDialog() {
    setNotificationsAllowed(true)
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(str(R.string.settings_reminders_off_title)).assertIsDisplayed()
    composeTestRule.onNodeWithText(str(R.string.settings_reminders_off_confirm)).assertIsDisplayed()
  }

  /** Confirming a dialog closes it and opens this app's notification page in Android's settings. */
  @Test
  fun confirmingTheDialogOpensTheAppNotificationPage() {
    setNotificationsAllowed(true)
    setStatefulContent()
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG_CONFIRM_BUTTON)
        .performClick()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG).assertDoesNotExist()
  }

  /** On the real screen, the button opens the category page while only the category is off. */
  @Test
  fun statefulChannelSettingsButtonWorksWhileOnlyTheCategoryIsOff() {
    setNotificationsAllowed(true)
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.createNotificationChannel(
        NotificationChannel(
            SessionNotificationChannel.ID,
            "Session reminders",
            NotificationManager.IMPORTANCE_NONE,
        )
    )
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
    scrolledTo(SettingsScreenTestTags.CHANNEL_SETTINGS_BUTTON).assertIsEnabled().performClick()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(SessionNotificationChannel.ID, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
  }

  /**
   * With only the "Session reminders" category off, the dialog leads to the page of the category.
   */
  @Test
  fun tappingTheSwitchWhileTheCategoryIsOffOpensTheCategoryPage() {
    setNotificationsAllowed(true)
    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.createNotificationChannel(
        NotificationChannel(
            SessionNotificationChannel.ID,
            "Session reminders",
            NotificationManager.IMPORTANCE_NONE,
        )
    )
    setStatefulContent()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()
    composeTestRule
        .onNodeWithText(str(R.string.settings_reminders_channel_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG_CONFIRM_BUTTON)
        .performClick()

    val intent = shadowOf(composeTestRule.activity).nextStartedActivity
    assertNotNull(intent)
    assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(SessionNotificationChannel.ID, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
  }

  /** Cancelling a dialog closes it and opens nothing. */
  @Test
  fun cancellingTheDialogOpensNothing() {
    setNotificationsAllowed(true)
    setStatefulContent()
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG_CANCEL_BUTTON)
        .performClick()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMINDERS_DIALOG).assertDoesNotExist()
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)
  }

  /** A change made in Android's settings shows when the user comes back to the app. */
  @Test
  fun theSwitchFollowsTheDeviceWhenTheUserComesBack() {
    setNotificationsAllowed(false)
    setStatefulContent()
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()

    val scenario = composeTestRule.activityRule.scenario
    scenario.moveToState(Lifecycle.State.STARTED)
    setNotificationsAllowed(true)
    scenario.moveToState(Lifecycle.State.RESUMED)
    composeTestRule.waitForIdle()

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOn()
  }

  private companion object {
    const val VERSION_NAME = "1.2.3"
    const val EMAIL = "alice@example.com"
  }
}
