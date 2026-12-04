// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import kotlinx.coroutines.flow.StateFlow

/**
 * Stores the [AppSettings] of this device.
 *
 * Every setter applies immediately and is reflected by [settings]; nothing here needs the network.
 */
interface AppSettingsRepository {
  /** The current settings; emits a new value after every change. */
  val settings: StateFlow<AppSettings>

  /** Saves the chosen appearance. */
  fun setThemeMode(mode: ThemeMode)

  /** Saves whether study-session reminders are turned on. */
  fun setNotificationsEnabled(enabled: Boolean)

  /**
   * Saves how many minutes before a session the reminder is due. Negative values are saved as 0.
   *
   * @param minutes Lead time in minutes; 0 means at the start.
   */
  fun setReminderLeadMinutes(minutes: Int)

  /** Saves whether the study timer plays a sound when it ends. */
  fun setTimerSoundEnabled(enabled: Boolean)

  /** Saves whether the device vibrates when the study timer ends. */
  fun setTimerVibrationEnabled(enabled: Boolean)
}
