// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

/** Field names used by the future Firestore study-log mapper. */
internal object StudyLogFirestoreFields {
  /** Top-level users collection name. */
  const val USERS = "users"
  /** Study-log subcollection name. */
  const val COLLECTION = "studyLogs"
  /** Event type field name. */
  const val EVENT_TYPE = "eventType"
  /** Subject field name. */
  const val SUBJECT = "subject"
  /** Planned start field name. */
  const val PLANNED_START = "plannedStart"
  /** Planned end field name. */
  const val PLANNED_END = "plannedEnd"
  /** Intervals field name. */
  const val INTERVALS = "intervals"
  /** Tasks field name. */
  const val TASKS = "tasks"
  /** Comment field name. */
  const val COMMENT = "comment"
  /** Interval start field name. */
  const val STARTED_AT = "startedAt"
  /** Interval end field name. */
  const val ENDED_AT = "endedAt"
  /** Task text field name. */
  const val TASK_TEXT = "text"
  /** Task completion field name. */
  const val TASK_COMPLETED_AT = "completedAt"
}
