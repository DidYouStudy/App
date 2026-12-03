// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests for [InMemoryAppSettingsRepository]. */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryAppSettingsRepositoryTest {

  @Test
  fun startsWithTheDefaultSettings() {
    assertEquals(AppSettings(), InMemoryAppSettingsRepository().settings.value)
  }

  @Test
  fun startsWithTheGivenInitialSettings() {
    val initial =
        AppSettings(
            themeMode = ThemeMode.DARK,
            notificationsEnabled = false,
            reminderLeadMinutes = 15,
            timerSoundEnabled = false,
            timerVibrationEnabled = false,
        )

    assertEquals(initial, InMemoryAppSettingsRepository(initial).settings.value)
  }

  @Test
  fun setThemeModeUpdatesOnlyTheTheme() {
    val repository = InMemoryAppSettingsRepository()

    repository.setThemeMode(ThemeMode.LIGHT)

    assertEquals(AppSettings(themeMode = ThemeMode.LIGHT), repository.settings.value)
  }

  @Test
  fun setNotificationsEnabledUpdatesOnlyTheReminderSwitch() {
    val repository = InMemoryAppSettingsRepository()

    repository.setNotificationsEnabled(false)

    assertEquals(AppSettings(notificationsEnabled = false), repository.settings.value)
  }

  @Test
  fun setReminderLeadMinutesUpdatesOnlyTheLeadTime() {
    val repository = InMemoryAppSettingsRepository()

    repository.setReminderLeadMinutes(5)

    assertEquals(AppSettings(reminderLeadMinutes = 5), repository.settings.value)
  }

  @Test
  fun negativeReminderLeadMinutesAreSavedAsZero() {
    val repository = InMemoryAppSettingsRepository()

    repository.setReminderLeadMinutes(-3)

    assertEquals(0, repository.settings.value.reminderLeadMinutes)
  }

  @Test
  fun setTimerSoundEnabledUpdatesOnlyTheSoundSwitch() {
    val repository = InMemoryAppSettingsRepository()

    repository.setTimerSoundEnabled(false)

    assertEquals(AppSettings(timerSoundEnabled = false), repository.settings.value)
  }

  @Test
  fun setTimerVibrationEnabledUpdatesOnlyTheVibrationSwitch() {
    val repository = InMemoryAppSettingsRepository()

    repository.setTimerVibrationEnabled(false)

    assertEquals(AppSettings(timerVibrationEnabled = false), repository.settings.value)
  }

  @Test
  fun settingsFlowEmitsAfterEveryChange() = runTest {
    val repository = InMemoryAppSettingsRepository()
    val emitted = mutableListOf<AppSettings>()
    val job =
        launch(UnconfinedTestDispatcher(testScheduler)) { repository.settings.toList(emitted) }

    repository.setThemeMode(ThemeMode.DARK)
    repository.setReminderLeadMinutes(15)
    job.cancel()

    assertEquals(
        listOf(
            AppSettings(),
            AppSettings(themeMode = ThemeMode.DARK),
            AppSettings(themeMode = ThemeMode.DARK, reminderLeadMinutes = 15),
        ),
        emitted,
    )
  }
}
