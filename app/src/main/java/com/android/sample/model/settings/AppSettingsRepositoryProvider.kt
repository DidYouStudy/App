// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import android.content.Context
import androidx.annotation.VisibleForTesting

/** Supplies the application's shared [AppSettingsRepository]; tests can replace it. */
object AppSettingsRepositoryProvider {
  private var instance: AppSettingsRepository? = null
  private var fallback: AppSettingsRepository? = null

  /** Returns the shared repository backed by SharedPreferences, or the one set for tests. */
  @Synchronized
  fun getRepository(context: Context): AppSettingsRepository =
      instance
          ?: SharedPreferencesAppSettingsRepository(context.applicationContext).also {
            instance = it
          }

  /**
   * Returns the shared repository if one already exists (or was set for tests), and otherwise a
   * single in-memory repository, for callers that have no [Context].
   */
  @Synchronized
  fun getRepository(): AppSettingsRepository =
      instance ?: fallback ?: InMemoryAppSettingsRepository().also { fallback = it }

  /** Replaces the shared repository for tests. Passing null restores default behavior. */
  @VisibleForTesting
  @Synchronized
  fun setRepository(repository: AppSettingsRepository?) {
    instance = repository
    fallback = null
  }
}
