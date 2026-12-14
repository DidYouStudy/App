// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.stats

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests of [observeLogsWithMoved]. */
class StudyLogObservationTest {
  private val logs = InMemoryStudyLogRepository()
  private val start = Instant.parse("2026-10-26T08:00:00Z")

  private fun event(id: String) =
      PersonalEvent(
          id = id,
          ownerId = OWNER,
          details =
              EventDetails(EventType.STUDY_SESSION, "Math", start, start.plus(Duration.ofHours(1))),
          createdAt = start,
      )

  /** Records a log for [id] and returns it. */
  private suspend fun record(id: String): StudyLog {
    val target =
        StudyLogTarget(id, EventType.STUDY_SESSION, "Math", start, start.plus(Duration.ofHours(1)))
    logs.startInterval(OWNER, target, start)
    logs.stopInterval(OWNER, id, start.plus(Duration.ofMinutes(30)))
    return logs.observeLog(OWNER, id).first().getOrNull() ?: error("log not saved")
  }

  @Test
  fun emitsTheWeekLogsRightAwayAndNothingElseWhenNoLogIsMissing() = runBlocking {
    val weekLog = record("a")

    val emissions =
        logs
            .observeLogsWithMoved(OWNER, listOf(event("a")), mapOf("a" to weekLog)) { true }
            .toList()

    assertEquals(listOf(mapOf("a" to weekLog)), emissions)
  }

  @Test
  fun addsTheLogOfAnEventTheWeekQueryMissed() = runBlocking {
    val existing = record("existing")
    val moved = record("moved")
    val finite =
        object : StudyLogRepository by logs {
          override fun observeLog(ownerId: String, eventId: String) = flowOf(Result.success(moved))
        }

    val emissions =
        finite
            .observeLogsWithMoved(
                OWNER,
                listOf(event("existing"), event("moved")),
                mapOf("existing" to existing),
            ) {
              true
            }
            .toList()

    // The moved log is merged with the week's logs, not substituted for them.
    assertEquals(
        listOf(mapOf("existing" to existing), mapOf("existing" to existing, "moved" to moved)),
        emissions,
    )
  }

  @Test
  fun doesNotObserveEventsTheFilterRejects() = runBlocking {
    var observed = false
    val spying =
        object : StudyLogRepository by logs {
          override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> {
            observed = true
            return logs.observeLog(ownerId, eventId)
          }
        }

    spying.observeLogsWithMoved(OWNER, listOf(event("x")), emptyMap()) { false }.toList()

    assertTrue(!observed)
  }

  @Test
  fun ignoresAMissingOrFailedMovedLog() = runBlocking {
    val failing =
        object : StudyLogRepository by logs {
          override fun observeLog(ownerId: String, eventId: String) =
              flowOf(Result.failure<StudyLog?>(RuntimeException("offline")))
        }

    val emissions =
        failing.observeLogsWithMoved(OWNER, listOf(event("x")), emptyMap()) { true }.toList()

    assertEquals(listOf(NO_LOGS, NO_LOGS), emissions)
  }

  private companion object {
    const val OWNER = "alice"
    val NO_LOGS: Map<String, StudyLog> = emptyMap()
  }
}
