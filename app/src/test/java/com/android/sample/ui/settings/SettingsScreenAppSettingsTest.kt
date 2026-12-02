// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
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
import org.mockito.Mockito
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * UI tests for the app settings sections of the Settings screen: Appearance, Notifications &
 * reminders, Timer feedback, Account and System & info, plus the version footer.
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

  /** Scrolls the node with [tag] into view and returns it. */
  private fun scrolledTo(tag: String): SemanticsNodeInteraction =
      composeTestRule.onNodeWithTag(tag).performScrollTo()

  /** Shows the stateless screen with the given state; every callback is optional. */
  private fun setStatelessContent(
      settings: AppSettings = AppSettings(),
      email: String? = null,
      appVersionName: String = VERSION_NAME,
      onThemeModeChange: (ThemeMode) -> Unit = {},
      onNotificationsEnabledChange: (Boolean) -> Unit = {},
      onReminderLeadMinutesChange: (Int) -> Unit = {},
      onTimerSoundEnabledChange: (Boolean) -> Unit = {},
      onTimerVibrationEnabledChange: (Boolean) -> Unit = {},
      onAppPermissionsClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      SettingsScreenStateless(
          isLoading = false,
          email = email,
          appSettings = settings,
          appVersionName = appVersionName,
          onThemeModeChange = onThemeModeChange,
          onNotificationsEnabledChange = onNotificationsEnabledChange,
          onReminderLeadMinutesChange = onReminderLeadMinutesChange,
          onTimerSoundEnabledChange = onTimerSoundEnabledChange,
          onTimerVibrationEnabledChange = onTimerVibrationEnabledChange,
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

  /** Returns a context that answers package manager calls with [packageManager]. */
  private fun contextWith(packageManager: PackageManager): Context =
      object : ContextWrapper(context) {
        override fun getPackageManager(): PackageManager = packageManager
      }

  /** Shows the stateless screen on a context whose package manager is [packageManager]. */
  private fun setContentWithPackageManager(packageManager: PackageManager) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalContext provides contextWith(packageManager)) {
        SettingsScreenStateless(isLoading = false)
      }
    }
  }

  /** Package manager whose every call fails with the exception made by [error]. */
  private fun failingPackageManager(error: () -> Throwable): PackageManager =
      Mockito.mock(PackageManager::class.java) { throw error() }

  private fun assertFooterText(expectedVersion: String) {
    scrolledTo(SettingsScreenTestTags.VERSION_FOOTER)
        .assertTextEquals(context.getString(R.string.settings_app_version, expectedVersion))
  }

  /** Makes the installed package report [versionName] as its version. */
  private fun installVersionName(versionName: String) {
    val packageInfo =
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
    packageInfo.versionName = versionName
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
            SettingsScreenTestTags.TIMER_FEEDBACK_TITLE to R.string.settings_timer_feedback_title,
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
    setStatelessContent(settings = AppSettings(notificationsEnabled = false))

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
  }

  @Test
  fun togglingSessionRemindersReportsTheNewValue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(onNotificationsEnabledChange = { values += it })

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()

    assertEquals(listOf(false), values)
  }

  @Test
  fun turningRemindersOnReportsTrue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(
        settings = AppSettings(notificationsEnabled = false),
        onNotificationsEnabledChange = { values += it },
    )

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
        settings = AppSettings(notificationsEnabled = false),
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
  // Timer feedback
  // ---------------------------------------------------------------------------

  @Test
  fun timerSwitchesAreLabelledAndOnByDefault() {
    setStatelessContent()

    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH)
        .assertIsDisplayed()
        .assertTextEquals(str(R.string.settings_timer_sound))
        .assertIsOn()
    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH)
        .assertIsDisplayed()
        .assertTextEquals(str(R.string.settings_timer_vibration))
        .assertIsOn()
  }

  @Test
  fun timerSwitchesShowTheirOffState() {
    setStatelessContent(
        settings = AppSettings(timerSoundEnabled = false, timerVibrationEnabled = false)
    )

    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH).assertIsOff()
    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH).assertIsOff()
  }

  @Test
  fun togglingTheTimerSoundReportsTheNewValue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(onTimerSoundEnabledChange = { values += it })

    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH).performClick()

    assertEquals(listOf(false), values)
  }

  @Test
  fun togglingTheTimerVibrationReportsTheNewValue() {
    val values = mutableListOf<Boolean>()
    setStatelessContent(onTimerVibrationEnabledChange = { values += it })

    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH).performClick()

    assertEquals(listOf(false), values)
  }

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

  @Test
  fun versionFooterReadsTheInstalledVersionByDefault() {
    installVersionName("7.8.9")
    composeTestRule.setContent { SettingsScreenStateless(isLoading = false) }

    assertFooterText("7.8.9")
  }

  @Test
  @Config(sdk = [32], qualifiers = "w320dp-h470dp")
  fun versionFooterReadsTheInstalledVersionOnOlderAndroid() {
    installVersionName("7.8.9")
    composeTestRule.setContent { SettingsScreenStateless(isLoading = false) }

    assertFooterText("7.8.9")
  }

  @Test
  fun versionFooterShowsUnknownWhenThePackageIsNotFound() {
    setContentWithPackageManager(failingPackageManager { PackageManager.NameNotFoundException() })

    assertFooterText(str(R.string.settings_version_unknown))
  }

  @Test
  fun versionFooterShowsUnknownWhenThePackageManagerRefuses() {
    setContentWithPackageManager(failingPackageManager { SecurityException("denied") })

    assertFooterText(str(R.string.settings_version_unknown))
  }

  @Test
  fun versionFooterShowsUnknownInPreviewMode() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalInspectionMode provides true) {
        SettingsScreenStateless(isLoading = false)
      }
    }

    assertFooterText(str(R.string.settings_version_unknown))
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
  // Stateful screen: wiring to the ViewModel and the settings repository
  // ---------------------------------------------------------------------------

  @Test
  fun statefulScreenShowsTheStoredSettings() {
    setStatefulContent(
        InMemoryAppSettingsRepository(
            AppSettings(
                themeMode = ThemeMode.DARK,
                notificationsEnabled = false,
                reminderLeadMinutes = 15,
                timerSoundEnabled = false,
                timerVibrationEnabled = false,
            )
        )
    )

    scrolledTo(SettingsScreenTestTags.THEME_DARK).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_15_MIN).assertIsSelected()
    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH).assertIsOff()
    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH).assertIsOff()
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

  @Test
  fun turningRemindersOffLocksTheLeadTimeAndKeepsItsValue() {
    val repository = InMemoryAppSettingsRepository()
    setStatefulContent(repository)

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()
    composeTestRule.waitForIdle()

    assertEquals(false, repository.settings.value.notificationsEnabled)
    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).assertIsOff()
    leadTimeTags().forEach { scrolledTo(it).assertIsNotEnabled() }

    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).performClick()
    composeTestRule.waitForIdle()
    assertEquals(10, repository.settings.value.reminderLeadMinutes)
  }

  @Test
  fun turningRemindersBackOnUnlocksTheLeadTime() {
    val repository = InMemoryAppSettingsRepository(AppSettings(notificationsEnabled = false))
    setStatefulContent(repository)

    scrolledTo(SettingsScreenTestTags.REMINDERS_SWITCH).performClick()
    composeTestRule.waitForIdle()
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).assertIsEnabled().performClick()
    composeTestRule.waitForIdle()

    assertEquals(true, repository.settings.value.notificationsEnabled)
    assertEquals(5, repository.settings.value.reminderLeadMinutes)
    scrolledTo(SettingsScreenTestTags.REMINDER_LEAD_5_MIN).assertIsSelected()
  }

  @Test
  fun timerSwitchesUpdateTheScreenAndTheRepository() {
    val repository = InMemoryAppSettingsRepository()
    setStatefulContent(repository)

    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH).performClick()
    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH).performClick()
    composeTestRule.waitForIdle()

    assertEquals(false, repository.settings.value.timerSoundEnabled)
    assertEquals(false, repository.settings.value.timerVibrationEnabled)
    scrolledTo(SettingsScreenTestTags.TIMER_SOUND_SWITCH).assertIsOff()
    scrolledTo(SettingsScreenTestTags.TIMER_VIBRATION_SWITCH).assertIsOff()
  }

  @Test
  fun statefulScreenShowsTheSignedInEmail() {
    setStatefulContent(user = UserAccount("user-1", EMAIL, "Alice", null))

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

  private companion object {
    const val VERSION_NAME = "1.2.3"
    const val EMAIL = "alice@example.com"
  }
}
