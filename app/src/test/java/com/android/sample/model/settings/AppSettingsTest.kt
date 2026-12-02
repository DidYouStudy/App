// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Unit tests for [AppSettings] and [ThemeMode]. */
class AppSettingsTest {

  @Test
  fun defaultSettingsMatchTheSpecification() {
    val settings = AppSettings()

    assertEquals(ThemeMode.SYSTEM, settings.themeMode)
    assertEquals(true, settings.notificationsEnabled)
    assertEquals(10, settings.reminderLeadMinutes)
    assertEquals(true, settings.timerSoundEnabled)
    assertEquals(true, settings.timerVibrationEnabled)
  }

  @Test
  fun defaultReminderLeadConstantIsUsedByTheDefaultSettings() {
    assertEquals(AppSettings.DEFAULT_REMINDER_LEAD_MINUTES, AppSettings().reminderLeadMinutes)
  }

  @Test
  fun copyChangesOnlyTheRequestedField() {
    val changed = AppSettings().copy(themeMode = ThemeMode.DARK)

    assertEquals(ThemeMode.DARK, changed.themeMode)
    assertEquals(AppSettings().reminderLeadMinutes, changed.reminderLeadMinutes)
    assertNotEquals(AppSettings(), changed)
  }

  @Test
  fun themeModesAreOrderedSystemLightDark() {
    assertEquals(listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK), ThemeMode.entries)
  }

  @Test
  fun fromNameReturnsTheModeWithThatName() {
    ThemeMode.entries.forEach { mode -> assertEquals(mode, ThemeMode.fromName(mode.name)) }
  }

  @Test
  fun fromNameFallsBackToSystemForNullUnknownOrMiscasedNames() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(null))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(""))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("PURPLE"))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("dark"))
  }
}
