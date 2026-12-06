// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

/** How the app chooses between its light and dark appearance. */
enum class ThemeMode {
  /** Follow the device's light/dark setting. */
  SYSTEM,
  /** Always use the light appearance. */
  LIGHT,
  /** Always use the dark appearance. */
  DARK;

  companion object {
    /**
     * Returns the mode named [name], or [SYSTEM] when [name] is null or does not match any mode.
     *
     * @param name Name of a mode as stored by [ThemeMode.name].
     */
    fun fromName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
  }
}

/**
 * Device-local app settings, kept outside the user's profile so that they work offline and are not
 * shared between devices.
 *
 * @property themeMode Appearance chosen by the user.
 * @property notificationsEnabled Whether study-session reminders are turned on.
 * @property reminderLeadMinutes How many minutes before a session starts the reminder is due; 0
 *   means at the start.
 * @property timerSoundEnabled Whether the study timer plays a sound when it ends.
 * @property timerVibrationEnabled Whether the device vibrates when the study timer ends.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_LEAD_MINUTES,
    val timerSoundEnabled: Boolean = true,
    val timerVibrationEnabled: Boolean = true,
) {
  companion object {
    /** Reminder lead time, in minutes, used until the user picks another one. */
    const val DEFAULT_REMINDER_LEAD_MINUTES = 10
  }
}
