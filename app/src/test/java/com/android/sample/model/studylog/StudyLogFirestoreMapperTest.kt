// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.google.firebase.Timestamp
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tests the exact Firestore study-log wire format and strict decoding. */
class StudyLogFirestoreMapperTest {
  private val start = Instant.parse("2026-12-01T09:00:00Z")
  private val end = Instant.parse("2026-12-01T10:00:00Z")
  private val completed = Instant.parse("2026-12-01T09:30:00Z")

  /** A full log round-trips every persisted field. */
  @Test
  fun fullLog_roundTrips() {
    val log =
        StudyLog(
            "event-1",
            EventType.COURSE,
            "Analysis I",
            start,
            end,
            listOf(StudyInterval(start, completed), StudyInterval(end)),
            listOf(EventTask("Read", completed), EventTask("Practice")),
            "focus note",
        )

    assertEquals(
        log,
        StudyLogFirestoreMapper.decode(log.eventId, StudyLogFirestoreMapper.encode(log)),
    )
  }

  /** A minimal log round-trips null optionals and empty collections. */
  @Test
  fun minimalLog_roundTrips() {
    val log = StudyLog("event-2", EventType.OTHER, null, start, end)

    assertEquals(
        log,
        StudyLogFirestoreMapper.decode(log.eventId, StudyLogFirestoreMapper.encode(log)),
    )
  }

  /** Encoding writes exactly the schema keys and microsecond timestamps. */
  @Test
  fun encode_writesExpectedMapWithoutEventId() {
    val log =
        StudyLog(
            "event-1",
            EventType.COURSE,
            null,
            start,
            end,
            listOf(StudyInterval(start, completed), StudyInterval(end)),
            listOf(EventTask("Read", completed), EventTask("Practice")),
            null,
        )
    val expected =
        mapOf<String, Any?>(
            "eventType" to "COURSE",
            "subject" to null,
            "plannedStart" to Timestamp(Instant.parse("2026-12-01T09:00:00Z").epochSecond, 0),
            "plannedEnd" to Timestamp(Instant.parse("2026-12-01T10:00:00Z").epochSecond, 0),
            "intervals" to
                listOf(
                    mapOf(
                        "startedAt" to Timestamp(start.epochSecond, 0),
                        "endedAt" to Timestamp(completed.epochSecond, 0),
                    ),
                    mapOf("startedAt" to Timestamp(end.epochSecond, 0), "endedAt" to null),
                ),
            "tasks" to
                listOf(
                    mapOf("text" to "Read", "completedAt" to Timestamp(completed.epochSecond, 0)),
                    mapOf("text" to "Practice", "completedAt" to null),
                ),
            "comment" to null,
        )

    assertEquals(expected, StudyLogFirestoreMapper.encode(log))
    assertEquals(false, StudyLogFirestoreMapper.encode(log).containsKey("eventId"))
  }

  /** Encoding and decoding normalize nanoseconds to Firestore microseconds. */
  @Test
  fun nanoseconds_areTruncatedToMicroseconds() {
    val precise = Instant.parse("2026-12-01T09:00:00.123456789Z")
    val log = StudyLog("event", EventType.OTHER, null, precise, precise.plusSeconds(1))

    assertEquals(
        Instant.parse("2026-12-01T09:00:00.123456Z"),
        StudyLogFirestoreMapper.decode("event", StudyLogFirestoreMapper.encode(log)).plannedStart,
    )
  }

  /** Optional interval and task fields may be absent from Firestore documents. */
  @Test
  fun absentOptionalKeys_decodeAsNull() {
    val log =
        StudyLogFirestoreMapper.decode(
            "event",
            validMap() +
                ("intervals" to
                    listOf(
                        mapOf(
                            "startedAt" to Timestamp(start.epochSecond, 0),
                        )
                    )) +
                ("tasks" to listOf(mapOf("text" to "Read"))),
        )

    assertEquals(listOf(StudyInterval(start)), log.intervals)
    assertEquals(listOf(EventTask("Read")), log.tasks)
    assertNull(log.intervals.single().endedAt)
    assertNull(log.tasks.single().completedAt)
  }

  /** Every malformed required field is rejected as invalid data. */
  @Test
  fun malformedDocuments_failWithInvalidData() {
    val base = validMap()
    val invalid =
        listOf(
            null,
            base - "eventType",
            base - "plannedStart",
            base - "plannedEnd",
            base - "intervals",
            base - "tasks",
            base + ("eventType" to "MEETING"),
            base + ("eventType" to 4),
            base + ("plannedStart" to "time"),
            base + ("plannedEnd" to base["plannedStart"]),
            base + ("intervals" to "intervals"),
            base + ("intervals" to listOf("interval")),
            base + ("intervals" to listOf(mapOf("endedAt" to null))),
            base + ("intervals" to listOf(mapOf("startedAt" to "time", "endedAt" to null))),
            base +
                ("intervals" to
                    listOf(
                        mapOf(
                            "startedAt" to Timestamp(start.epochSecond, 0),
                            "endedAt" to Timestamp(start.epochSecond, 0),
                        )
                    )),
            base + ("tasks" to "tasks"),
            base + ("tasks" to listOf("task")),
            base + ("tasks" to listOf(mapOf("completedAt" to null))),
            base + ("tasks" to listOf(mapOf("text" to " ", "completedAt" to null))),
            base + ("subject" to " "),
            base + ("subject" to 4),
            base + ("comment" to 4),
        )

    invalid.forEach { data ->
      val exception =
          assertThrows(StudyLogException::class.java) {
            StudyLogFirestoreMapper.decode("event", data)
          }
      assertEquals(StudyLogError.INVALID_DATA, exception.error)
    }
  }

  private fun validMap(): Map<String, Any?> =
      mapOf(
          "eventType" to "OTHER",
          "subject" to null,
          "plannedStart" to Timestamp(start.epochSecond, 0),
          "plannedEnd" to Timestamp(end.epochSecond, 0),
          "intervals" to emptyList<Map<String, Any?>>(),
          "tasks" to emptyList<Map<String, Any?>>(),
          "comment" to null,
      )
}
