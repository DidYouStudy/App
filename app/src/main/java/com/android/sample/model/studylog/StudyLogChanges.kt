// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventTextLimits
import java.time.Instant

/** Applies the domain rules shared by study-log repository implementations. */
internal object StudyLogChanges {
  /** Returns whether an ID cannot be used as one component of a Firestore path. */
  fun invalidId(id: String): Boolean = id.isBlank() || '/' in id

  /** Validates both owner and event IDs, returning the common argument error when invalid. */
  fun requireValidIds(ownerId: String, eventId: String) {
    if (invalidId(ownerId) || invalidId(eventId)) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
  }

  /** Creates the initial log, normalizing a blank target subject to null. */
  fun create(target: StudyLogTarget): StudyLog =
      StudyLog(
          eventId = target.eventId,
          eventType = target.eventType,
          subject = target.subject?.trim()?.takeUnless { it.isBlank() },
          plannedStart = target.plannedStart,
          plannedEnd = target.plannedEnd,
      )

  /** Starts an interval on the current log or creates one from [target]. */
  fun start(current: StudyLog?, target: StudyLogTarget, startedAt: Instant): StudyLog {
    if (current?.isRunning == true) {
      throw StudyLogException(StudyLogError.ALREADY_STARTED)
    }
    if (current != null && current.intervals.size >= StudyLogLimits.MAX_INTERVALS) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
    if (
        current != null &&
            current.intervals.lastOrNull()?.endedAt?.let { startedAt.isBefore(it) } == true
    ) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
    val base = current ?: create(target)
    return base.copy(intervals = base.intervals + StudyInterval(startedAt))
  }

  /** Stops the currently running interval, or throws the corresponding domain error. */
  fun stop(current: StudyLog?, stoppedAt: Instant): StudyLog {
    val open = current?.intervals?.lastOrNull()
    if (open == null || current.isRunning != true) {
      throw StudyLogException(StudyLogError.NOT_STARTED)
    }
    if (!stoppedAt.isAfter(open.startedAt)) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
    return current.copy(
        intervals = current.intervals.dropLast(1) + StudyInterval(open.startedAt, stoppedAt)
    )
  }

  /** Replaces the normalized comment, preserving a missing log for an empty save. */
  fun withComment(current: StudyLog?, target: StudyLogTarget, comment: String?): StudyLog? {
    val normalized = comment?.trim()?.takeUnless { it.isBlank() }
    if (normalized != null && normalized.length > StudyLogLimits.COMMENT) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
    return if (current == null && normalized == null) null
    else (current ?: create(target)).copy(comment = normalized)
  }

  /** Checks the comment limit without requiring a current document. */
  fun validateComment(comment: String?) {
    val normalized = comment?.trim()?.takeUnless { it.isBlank() }
    if (normalized != null && normalized.length > StudyLogLimits.COMMENT) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
  }

  /** Checks task count and task-text limits without requiring a current document. */
  fun validateTasks(tasks: List<EventTask>) {
    if (
        tasks.size > StudyLogLimits.MAX_TASKS || tasks.any { it.text.length > EventTextLimits.TASK }
    ) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
  }

  /** Replaces the task snapshot, preserving a missing log for an empty save. */
  fun withTasks(current: StudyLog?, target: StudyLogTarget, tasks: List<EventTask>): StudyLog? {
    if (
        tasks.size > StudyLogLimits.MAX_TASKS || tasks.any { it.text.length > EventTextLimits.TASK }
    ) {
      throw StudyLogException(StudyLogError.INVALID_ARGUMENT)
    }
    return if (current == null && tasks.isEmpty()) null
    else (current ?: create(target)).copy(tasks = tasks)
  }
}
