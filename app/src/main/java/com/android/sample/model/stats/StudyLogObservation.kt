// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.stats

import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow

/**
 * Observes the study logs of a week together with the logs that the week query misses.
 *
 * `observeLogs(from, to)` filters on the planned start saved in each log, so the log of an event
 * moved from another week has to be observed on its own. Only events accepted by [includeEvent] are
 * observed, so no listener is opened for events that cannot count in statistics, and a log that is
 * slow to arrive never delays the others.
 *
 * @param ownerId owner of the events and logs.
 * @param events the personal events of the week.
 * @param weekLogs the logs returned by the week query, by event id.
 * @param includeEvent whether the log of an event that [weekLogs] lacks is worth observing.
 * @return the logs by event id: [weekLogs] right away, then again with each moved log that arrives.
 */
fun StudyLogRepository.observeLogsWithMoved(
    ownerId: String,
    events: List<PersonalEvent>,
    weekLogs: Map<String, StudyLog>,
    includeEvent: (PersonalEvent) -> Boolean,
): Flow<Map<String, StudyLog>> = flow {
  emit(weekLogs)
  val missing =
      events.filter { it.id !in weekLogs && includeEvent(it) }.map { observeLog(ownerId, it.id) }
  if (missing.isEmpty()) return@flow
  combine(missing) { results -> results.mapNotNull { it.getOrNull() } }
      .collect { moved -> emit(weekLogs + moved.associateBy { it.eventId }) }
}
