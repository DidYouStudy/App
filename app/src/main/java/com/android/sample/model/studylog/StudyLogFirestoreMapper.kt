// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventFirestoreMapper
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType

/** Firestore wire-format mapper for study logs. */
internal object StudyLogFirestoreMapper {
  /** Encodes a study log document. */
  fun encode(log: StudyLog): Map<String, Any?> =
      mapOf(
          StudyLogFirestoreFields.EVENT_TYPE to log.eventType.name,
          StudyLogFirestoreFields.SUBJECT to log.subject,
          StudyLogFirestoreFields.PLANNED_START to EventFirestoreMapper.timestamp(log.plannedStart),
          StudyLogFirestoreFields.PLANNED_END to EventFirestoreMapper.timestamp(log.plannedEnd),
          StudyLogFirestoreFields.INTERVALS to
              log.intervals.map {
                mapOf(
                    StudyLogFirestoreFields.STARTED_AT to
                        EventFirestoreMapper.timestamp(it.startedAt),
                    StudyLogFirestoreFields.ENDED_AT to
                        it.endedAt?.let(EventFirestoreMapper::timestamp),
                )
              },
          StudyLogFirestoreFields.TASKS to
              log.tasks.map {
                mapOf(
                    StudyLogFirestoreFields.TASK_TEXT to it.text,
                    StudyLogFirestoreFields.TASK_COMPLETED_AT to
                        it.completedAt?.let(EventFirestoreMapper::timestamp),
                )
              },
          StudyLogFirestoreFields.COMMENT to log.comment,
      )

  /** Decodes a study log document, rejecting malformed data. */
  fun decode(eventId: String, data: Map<String, Any?>?): StudyLog =
      try {
        val document = requireNotNull(data)
        val subject = EventFirestoreMapper.run {
          document.optionalString(StudyLogFirestoreFields.SUBJECT)
        }
        require(subject == null || subject.isNotBlank())
        val plannedStart =
            EventFirestoreMapper.instant(document.required(StudyLogFirestoreFields.PLANNED_START))
        val plannedEnd =
            EventFirestoreMapper.instant(document.required(StudyLogFirestoreFields.PLANNED_END))
        require(plannedEnd.isAfter(plannedStart))
        StudyLog(
            eventId = eventId,
            eventType =
                EventType.valueOf(document.requiredString(StudyLogFirestoreFields.EVENT_TYPE)),
            subject = subject,
            plannedStart = plannedStart,
            plannedEnd = plannedEnd,
            intervals = decodeIntervals(document.required(StudyLogFirestoreFields.INTERVALS)),
            tasks = decodeTasks(document.required(StudyLogFirestoreFields.TASKS)),
            comment =
                EventFirestoreMapper.run {
                  document.optionalString(StudyLogFirestoreFields.COMMENT)
                },
        )
      } catch (e: Exception) {
        if (e is StudyLogException && e.error == StudyLogError.INVALID_DATA) throw e
        throw StudyLogException(StudyLogError.INVALID_DATA, e)
      }

  private fun decodeIntervals(value: Any?): List<StudyInterval> =
      (value as? List<*>)?.map { item ->
        val map = item as? Map<*, *> ?: throw IllegalArgumentException()
        StudyInterval(
            EventFirestoreMapper.instant(map.required(StudyLogFirestoreFields.STARTED_AT)),
            map[StudyLogFirestoreFields.ENDED_AT]?.let(EventFirestoreMapper::instant),
        )
      } ?: throw IllegalArgumentException()

  private fun decodeTasks(value: Any?): List<EventTask> =
      (value as? List<*>)?.map { item ->
        val map = item as? Map<*, *> ?: throw IllegalArgumentException()
        EventTask(
            map.requiredString(StudyLogFirestoreFields.TASK_TEXT),
            map[StudyLogFirestoreFields.TASK_COMPLETED_AT]?.let(EventFirestoreMapper::instant),
        )
      } ?: throw IllegalArgumentException()

  private fun Map<*, *>.required(key: String): Any? =
      if (containsKey(key)) this[key] else throw IllegalArgumentException()

  private fun Map<*, *>.requiredString(key: String): String = required(key) as String
}
