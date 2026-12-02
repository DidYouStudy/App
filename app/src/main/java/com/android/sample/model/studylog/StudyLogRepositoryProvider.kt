// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import androidx.annotation.VisibleForTesting

/**
 * Provides the shared repository for personal session study log.
 *
 * Provides the shared lazily created Firestore repository for personal study logs.
 */
object StudyLogRepositoryProvider {
  private var repository: StudyLogRepository? = null

  /** Returns the shared repository instance, creating the default on first use. */
  @Synchronized
  fun getRepository(): StudyLogRepository =
      repository ?: StudyLogRepositoryFirestore().also { repository = it }

  /** Replaces the shared repository for tests; null restores lazy default creation. */
  @VisibleForTesting
  @Synchronized
  fun setRepository(newRepository: StudyLogRepository?) {
    repository = newRepository
  }
}
