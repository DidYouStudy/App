// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Firestore-backed study-log repository. */
class StudyLogRepositoryFirestore(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : StudyLogRepository {
  /** Observes one stored study log. */
  override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> =
      TODO("Implement study-log observation")

  /** Observes logs in a planned-time range. */
  override fun observeLogs(
      ownerId: String,
      from: Instant,
      to: Instant,
  ): Flow<Result<List<StudyLog>>> = TODO("Implement study-log range observation")

  /** Starts an interval. */
  override suspend fun startInterval(
      ownerId: String,
      target: StudyLogTarget,
      startedAt: Instant,
  ): Result<Unit> = TODO("Implement study-log interval start")

  /** Stops the running interval. */
  override suspend fun stopInterval(
      ownerId: String,
      eventId: String,
      stoppedAt: Instant,
  ): Result<Unit> = TODO("Implement study-log interval stop")

  /** Saves or removes a comment. */
  override suspend fun saveComment(
      ownerId: String,
      target: StudyLogTarget,
      comment: String?,
  ): Result<Unit> = TODO("Implement study-log comment save")

  /** Replaces the task snapshot. */
  override suspend fun saveTasks(
      ownerId: String,
      target: StudyLogTarget,
      tasks: List<EventTask>,
  ): Result<Unit> = TODO("Implement study-log task save")

  /** Removes a study log. */
  override suspend fun deleteLog(ownerId: String, eventId: String): Result<Unit> =
      TODO("Implement study-log deletion")
}
