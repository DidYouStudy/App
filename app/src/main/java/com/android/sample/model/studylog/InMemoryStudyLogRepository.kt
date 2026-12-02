// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory study log repository used by tests until the Firestore implementation exists. */
class InMemoryStudyLogRepository : StudyLogRepository {
  private data class StudyLogKey(val ownerId: String, val eventId: String)

  private val data = MutableStateFlow<Map<StudyLogKey, StudyLog>>(emptyMap())

  /** Observes a study log record for a personal event. */
  override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> =
      invalidIds(ownerId, eventId)?.let { flowOf(Result.failure(it)) }
          ?: data
              .map { records -> Result.success(records[StudyLogKey(ownerId, eventId)]) }
              .distinctUntilChanged()

  /** Observes study logs planned in a period. */
  override fun observeLogs(
      ownerId: String,
      from: Instant,
      to: Instant,
  ): Flow<Result<List<StudyLog>>> {
    val invalidRange = StudyLogChanges.invalidId(ownerId) || !from.isBefore(to)
    if (invalidRange) {
      return flowOf(Result.failure(StudyLogException(StudyLogError.INVALID_ARGUMENT)))
    }
    return data
        .map { records ->
          Result.success(
              records
                  .filter { (key, log) ->
                    key.ownerId == ownerId &&
                        !log.plannedStart.isBefore(from) &&
                        log.plannedStart.isBefore(to)
                  }
                  .values
                  .sortedWith(compareBy<StudyLog> { it.plannedStart }.thenBy { it.eventId })
          )
        }
        .distinctUntilChanged()
  }

  /** Starts an interval for a personal event. */
  override suspend fun startInterval(
      ownerId: String,
      target: StudyLogTarget,
      startedAt: Instant,
  ): Result<Unit> {
    invalidIds(ownerId, target.eventId)?.let {
      return Result.failure(it)
    }
    return updateRecord(ownerId, target.eventId) { current ->
      try {
        Result.success(StudyLogChanges.start(current, target, startedAt))
      } catch (e: StudyLogException) {
        Result.failure(e)
      }
    }
  }

  /** Stops the running interval for a personal event. */
  override suspend fun stopInterval(
      ownerId: String,
      eventId: String,
      stoppedAt: Instant,
  ): Result<Unit> {
    invalidIds(ownerId, eventId)?.let {
      return Result.failure(it)
    }
    return updateRecord(ownerId, eventId) { current ->
      try {
        Result.success(StudyLogChanges.stop(current, stoppedAt))
      } catch (e: StudyLogException) {
        Result.failure(e)
      }
    }
  }

  /** Saves or removes the comment for a personal event. */
  override suspend fun saveComment(
      ownerId: String,
      target: StudyLogTarget,
      comment: String?,
  ): Result<Unit> {
    invalidIds(ownerId, target.eventId)?.let {
      return Result.failure(it)
    }
    return updateRecord(ownerId, target.eventId) { current ->
      try {
        Result.success(StudyLogChanges.withComment(current, target, comment))
      } catch (e: StudyLogException) {
        Result.failure(e)
      }
    }
  }

  /** Saves the task snapshot for a personal event. */
  override suspend fun saveTasks(
      ownerId: String,
      target: StudyLogTarget,
      tasks: List<EventTask>,
  ): Result<Unit> {
    invalidIds(ownerId, target.eventId)?.let {
      return Result.failure(it)
    }
    return updateRecord(ownerId, target.eventId) { current ->
      try {
        Result.success(StudyLogChanges.withTasks(current, target, tasks))
      } catch (e: StudyLogException) {
        Result.failure(e)
      }
    }
  }

  /** Deletes study log for a personal event. */
  override suspend fun deleteLog(ownerId: String, eventId: String): Result<Unit> =
      invalidIds(ownerId, eventId)?.let { Result.failure(it) }
          ?: updateRecord(ownerId, eventId) { Result.success(null) }

  // Validates document path components before any state access or mutation.
  private fun invalidIds(ownerId: String, eventId: String): StudyLogException? =
      if (StudyLogChanges.invalidId(ownerId) || StudyLogChanges.invalidId(eventId)) {
        StudyLogException(StudyLogError.INVALID_ARGUMENT)
      } else {
        null
      }

  // Applies one checked mutation atomically, retaining the current record on failure.
  private fun updateRecord(
      ownerId: String,
      eventId: String,
      transform: (StudyLog?) -> Result<StudyLog?>,
  ): Result<Unit> {
    var failure: StudyLogException? = null
    data.update { records ->
      // MutableStateFlow may retry this lambda after a concurrent state change.
      failure = null
      val key = StudyLogKey(ownerId, eventId)
      val result = transform(records[key])
      result.exceptionOrNull()?.let {
        failure = it as StudyLogException
        return@update records
      }
      val updated = result.getOrNull()
      if (updated == null) records - key else records + (key to updated)
    }
    return failure?.let { Result.failure(it) } ?: Result.success(Unit)
  }
}
