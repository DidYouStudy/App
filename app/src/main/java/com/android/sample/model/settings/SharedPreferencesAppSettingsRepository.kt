// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * SharedPreferences-backed implementation of [AppSettingsRepository].
 *
 * Missing or unreadable values fall back to the defaults of [AppSettings].
 *
 * @param context Context used to open the preferences file.
 * @param prefsName Name of the preferences file.
 */
class SharedPreferencesAppSettingsRepository(
    context: Context,
    prefsName: String = DEFAULT_PREFS_NAME,
) : AppSettingsRepository {
  private val sharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
  // Read synchronously to apply the saved theme before the first frame.
  private val _settings = MutableStateFlow(readSettings())

  override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  override fun setThemeMode(mode: ThemeMode) {
    sharedPreferences.edit { putString(KEY_THEME_MODE, mode.name) }
    _settings.update { it.copy(themeMode = mode) }
  }

  override fun setNotificationsEnabled(enabled: Boolean) {
    sharedPreferences.edit { putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled) }
    _settings.update { it.copy(notificationsEnabled = enabled) }
  }

  override fun setReminderLeadMinutes(minutes: Int) {
    val safeMinutes = minutes.coerceAtLeast(0)
    sharedPreferences.edit { putInt(KEY_REMINDER_LEAD_MINUTES, safeMinutes) }
    _settings.update { it.copy(reminderLeadMinutes = safeMinutes) }
  }

  override fun setTimerSoundEnabled(enabled: Boolean) {
    sharedPreferences.edit { putBoolean(KEY_TIMER_SOUND_ENABLED, enabled) }
    _settings.update { it.copy(timerSoundEnabled = enabled) }
  }

  override fun setTimerVibrationEnabled(enabled: Boolean) {
    sharedPreferences.edit { putBoolean(KEY_TIMER_VIBRATION_ENABLED, enabled) }
    _settings.update { it.copy(timerVibrationEnabled = enabled) }
  }

  /** Reads every setting from the preferences file, using the defaults for missing values. */
  private fun readSettings(): AppSettings {
    val defaults = AppSettings()
    return AppSettings(
        themeMode = ThemeMode.fromName(sharedPreferences.getString(KEY_THEME_MODE, null)),
        notificationsEnabled =
            sharedPreferences.getBoolean(KEY_NOTIFICATIONS_ENABLED, defaults.notificationsEnabled),
        reminderLeadMinutes =
            sharedPreferences
                .getInt(KEY_REMINDER_LEAD_MINUTES, defaults.reminderLeadMinutes)
                .coerceAtLeast(0),
        timerSoundEnabled =
            sharedPreferences.getBoolean(KEY_TIMER_SOUND_ENABLED, defaults.timerSoundEnabled),
        timerVibrationEnabled =
            sharedPreferences.getBoolean(
                KEY_TIMER_VIBRATION_ENABLED,
                defaults.timerVibrationEnabled,
            ),
    )
  }

  /**
   * Names under which the settings are saved on the device.
   *
   * These are internal storage identifiers, never shown to the user, so they are not user-facing
   * strings and do not belong in `strings.xml`. They are kept as named constants in one place. Do
   * not rename them once released: a changed key makes the app forget the values users saved under
   * the old one, resetting their settings to the defaults.
   */
  private companion object {
    const val DEFAULT_PREFS_NAME = "app_settings_preferences"
    const val KEY_THEME_MODE = "theme_mode"
    const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    const val KEY_REMINDER_LEAD_MINUTES = "reminder_lead_minutes"
    const val KEY_TIMER_SOUND_ENABLED = "timer_sound_enabled"
    const val KEY_TIMER_VIBRATION_ENABLED = "timer_vibration_enabled"
  }
}
