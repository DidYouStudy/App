// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import android.content.Context
import androidx.annotation.VisibleForTesting

/** Supplies the application's shared [AppSettingsRepository]; tests can replace it. */
object AppSettingsRepositoryProvider {
  private var instance: AppSettingsRepository? = null

  /** Returns the shared repository backed by SharedPreferences, or the one set for tests. */
  @Synchronized
  fun getRepository(context: Context): AppSettingsRepository {
    instance?.let {
      return it
    }
    return SharedPreferencesAppSettingsRepository(context.applicationContext).also { instance = it }
  }

  /** Replaces the shared repository for tests. Passing null restores default behavior. */
  @VisibleForTesting
  @Synchronized
  fun setRepository(repository: AppSettingsRepository?) {
    instance = repository
  }
}
