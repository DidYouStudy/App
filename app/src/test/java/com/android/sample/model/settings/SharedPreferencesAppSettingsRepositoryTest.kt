// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for [SharedPreferencesAppSettingsRepository]: defaults, persistence across instances
 * (which stand in for app restarts) and the emissions of the settings flow.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SharedPreferencesAppSettingsRepositoryTest {
  private lateinit var context: Context
  private lateinit var repository: SharedPreferencesAppSettingsRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    repository = SharedPreferencesAppSettingsRepository(context, prefsName = PREFS_NAME)
  }

  // ---------------------------------------------------------------------------
  // Defaults
  // ---------------------------------------------------------------------------

  @Test
  fun freshInstallUsesTheDefaultSettings() {
    assertEquals(AppSettings(), repository.settings.value)
  }

  // ---------------------------------------------------------------------------
  // Updates
  // ---------------------------------------------------------------------------

  @Test
  fun setThemeModeUpdatesTheFlow() {
    repository.setThemeMode(ThemeMode.DARK)

    assertEquals(AppSettings(themeMode = ThemeMode.DARK), repository.settings.value)
  }

  @Test
  fun setNotificationsEnabledUpdatesTheFlow() {
    repository.setNotificationsEnabled(false)

    assertEquals(AppSettings(notificationsEnabled = false), repository.settings.value)
  }

  @Test
  fun setReminderLeadMinutesUpdatesTheFlow() {
    repository.setReminderLeadMinutes(0)

    assertEquals(AppSettings(reminderLeadMinutes = 0), repository.settings.value)
  }

  @Test
  fun setTimerSoundEnabledUpdatesTheFlow() {
    repository.setTimerSoundEnabled(false)

    assertEquals(AppSettings(timerSoundEnabled = false), repository.settings.value)
  }

  @Test
  fun setTimerVibrationEnabledUpdatesTheFlow() {
    repository.setTimerVibrationEnabled(false)

    assertEquals(AppSettings(timerVibrationEnabled = false), repository.settings.value)
  }

  @Test
  fun settingsFlowEmitsAfterEveryChange() = runTest {
    val emitted = mutableListOf<AppSettings>()
    val job =
        launch(UnconfinedTestDispatcher(testScheduler)) { repository.settings.toList(emitted) }

    repository.setThemeMode(ThemeMode.LIGHT)
    repository.setNotificationsEnabled(false)
    job.cancel()

    assertEquals(
        listOf(
            AppSettings(),
            AppSettings(themeMode = ThemeMode.LIGHT),
            AppSettings(themeMode = ThemeMode.LIGHT, notificationsEnabled = false),
        ),
        emitted,
    )
  }

  // ---------------------------------------------------------------------------
  // Persistence
  // ---------------------------------------------------------------------------

  @Test
  fun everySettingSurvivesCreatingANewInstance() {
    val expected =
        AppSettings(
            themeMode = ThemeMode.DARK,
            notificationsEnabled = false,
            reminderLeadMinutes = 15,
            timerSoundEnabled = false,
            timerVibrationEnabled = false,
        )

    repository.setThemeMode(expected.themeMode)
    repository.setNotificationsEnabled(expected.notificationsEnabled)
    repository.setReminderLeadMinutes(expected.reminderLeadMinutes)
    repository.setTimerSoundEnabled(expected.timerSoundEnabled)
    repository.setTimerVibrationEnabled(expected.timerVibrationEnabled)

    val restarted = SharedPreferencesAppSettingsRepository(context, prefsName = PREFS_NAME)
    assertEquals(expected, restarted.settings.value)
  }

  @Test
  fun everyThemeModeSurvivesCreatingANewInstance() {
    ThemeMode.entries.forEach { mode ->
      repository.setThemeMode(mode)

      val restarted = SharedPreferencesAppSettingsRepository(context, prefsName = PREFS_NAME)
      assertEquals(mode, restarted.settings.value.themeMode)
    }
  }

  @Test
  fun negativeReminderLeadMinutesAreSavedAsZero() {
    repository.setReminderLeadMinutes(-7)

    assertEquals(0, repository.settings.value.reminderLeadMinutes)
    val restarted = SharedPreferencesAppSettingsRepository(context, prefsName = PREFS_NAME)
    assertEquals(0, restarted.settings.value.reminderLeadMinutes)
  }

  @Test
  fun unreadableThemeNameFallsBackToSystem() {
    // The key is written by hand to simulate a value this version of the app cannot read.
    context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString("theme_mode", "PURPLE")
        .commit()

    val restarted = SharedPreferencesAppSettingsRepository(context, prefsName = PREFS_NAME)

    assertEquals(ThemeMode.SYSTEM, restarted.settings.value.themeMode)
  }

  @Test
  fun differentPreferenceFilesDoNotShareSettings() {
    repository.setThemeMode(ThemeMode.DARK)

    val other = SharedPreferencesAppSettingsRepository(context, prefsName = "other_settings_file")

    assertEquals(AppSettings(), other.settings.value)
  }

  @Test
  fun defaultPreferenceFileIsUsedWhenNoNameIsGiven() {
    val defaultRepository = SharedPreferencesAppSettingsRepository(context)

    defaultRepository.setThemeMode(ThemeMode.DARK)

    val stored =
        context
            .getSharedPreferences("app_settings_preferences", Context.MODE_PRIVATE)
            .getString("theme_mode", null)
    assertEquals(ThemeMode.DARK.name, stored)
  }

  private companion object {
    const val PREFS_NAME = "test_app_settings_prefs"
  }
}
