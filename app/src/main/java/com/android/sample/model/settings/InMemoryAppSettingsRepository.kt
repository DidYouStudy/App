// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory implementation of [AppSettingsRepository] that forgets its values when the process
 * ends.
 *
 * Used as a fallback when no persistent repository is available, and by previews and tests.
 *
 * @param initial Settings the repository starts with.
 */
class InMemoryAppSettingsRepository(initial: AppSettings = AppSettings()) : AppSettingsRepository {
  private val _settings = MutableStateFlow(initial)

  override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  override fun setThemeMode(mode: ThemeMode) = _settings.update { it.copy(themeMode = mode) }

  override fun setNotificationsEnabled(enabled: Boolean) = _settings.update {
    it.copy(notificationsEnabled = enabled)
  }

  override fun setReminderLeadMinutes(minutes: Int) = _settings.update {
    it.copy(reminderLeadMinutes = minutes.coerceAtLeast(0))
  }

  override fun setTimerSoundEnabled(enabled: Boolean) = _settings.update {
    it.copy(timerSoundEnabled = enabled)
  }

  override fun setTimerVibrationEnabled(enabled: Boolean) = _settings.update {
    it.copy(timerVibrationEnabled = enabled)
  }
}
