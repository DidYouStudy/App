// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.event

import com.google.firebase.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Explicit wire format; missing optional values default, malformed values fail the whole read. */
internal object EventFirestoreMapper {
  /** Per-user subcollection holding personal events. */
  const val COLLECTION = "events"

  /** Owner field; `firestore.rules` checks it against the path. */
  const val OWNER_ID = "ownerId"

  /** Creation time field. */
  const val CREATED_AT = "createdAt"

  /** Last-edit time field. */
  const val UPDATED_AT = "updatedAt"

  /** Field identifying an event that came from a calendar import. */
  const val IMPORT_KEY = "importKey"

  /** Checklist field. */
  const val TASKS = "tasks"

  /** Text field of one checklist entry. */
  const val TASK_TEXT = "text"

  /** Completion time field of one checklist entry. */
  const val TASK_COMPLETED_AT = "completedAt"

  /** Event type field shared by both event kinds. */
  const val TYPE = "type"

  /** Subject field shared by both event kinds. */
  const val SUBJECT = "subject"

  /** Location field shared by both event kinds. */
  const val LOCATION = "location"

  /** Description field shared by both event kinds. */
  const val DESCRIPTION = "description"

  /** Start timestamp field shared by both event kinds. Keep it aligned with Firestore rules. */
  const val STARTS_AT = "startsAt"

  /** End timestamp field shared by both event kinds. Keep it aligned with Firestore rules. */
  const val ENDS_AT = "endsAt"

  /** Serializes caller-supplied UTC timestamps at Firestore microsecond precision. */
  fun encode(event: PersonalEvent): Map<String, Any?> =
      with(event) {
        encodeDetails(details) +
            mapOf(
                OWNER_ID to ownerId,
                CREATED_AT to timestamp(createdAt),
                IMPORT_KEY to importKey,
            ) +
            encodeTaskUpdate(tasks, updatedAt)
      }

  /** Serializes the fields changed by a checklist write. */
  fun encodeTaskUpdate(tasks: List<EventTask>, updatedAt: Instant): Map<String, Any> =
      mapOf(
          TASKS to
              tasks.map {
                mapOf(TASK_TEXT to it.text, TASK_COMPLETED_AT to it.completedAt?.let(::timestamp))
              },
          UPDATED_AT to timestamp(updatedAt),
      )

  /** Uses the document path as the event ID and verifies the stored owner. */
  fun decode(id: String, owner: String, data: Map<String, Any?>): PersonalEvent = decodeData {
    require(data[OWNER_ID] == owner)
    PersonalEvent(
        id,
        owner,
        decodeDetails(data),
        instant(data[CREATED_AT]),
        instant(data[UPDATED_AT]),
        if (!data.containsKey(TASKS)) emptyList()
        else
            (data[TASKS] as List<*>).map {
              val task = it as Map<*, *>
              EventTask(task[TASK_TEXT] as String, task[TASK_COMPLETED_AT]?.let(::instant))
            },
        data.optionalString(IMPORT_KEY),
    )
  }

  /**
   * Encodes the fields shared by every [Event] kind, flat at the top level of the document, so
   * personal events and group sessions keep the same field names.
   */
  fun encodeDetails(details: EventDetails): Map<String, Any?> =
      with(details) {
        mapOf(
            TYPE to type.name,
            SUBJECT to subject,
            STARTS_AT to timestamp(startsAt),
            ENDS_AT to timestamp(endsAt),
            LOCATION to location,
            DESCRIPTION to description,
        )
      }

  /** Decodes the fields written by [encodeDetails]; call inside [decodeData]. */
  fun decodeDetails(data: Map<String, Any?>): EventDetails =
      EventDetails(
          type = EventType.valueOf(data[TYPE] as String),
          subject = data.optionalString(SUBJECT),
          startsAt = instant(data[STARTS_AT]),
          endsAt = instant(data[ENDS_AT]),
          location = data.optionalString(LOCATION),
          description = data.optionalString(DESCRIPTION),
      )

  /** Normalizes to server microseconds so local and synchronized values use the same precision. */
  fun timestamp(value: Instant) = Timestamp(value.epochSecond, value.nano / 1000 * 1000)

  /** Rounds an exclusive upper bound up so sub-microsecond query boundaries remain strict. */
  fun exclusiveUpperBound(value: Instant): Timestamp {
    val floor = value.truncatedTo(ChronoUnit.MICROS)
    return timestamp(if (value == floor) value else floor.plusNanos(1000))
  }

  /** Converts a stored timestamp without using the device time zone. */
  internal fun instant(value: Any?): Instant =
      (value as Timestamp).let { Instant.ofEpochSecond(it.seconds, it.nanoseconds.toLong()) }

  /** Optional strings tolerate absence and null, but reject incorrect field types. */
  internal fun Map<String, Any?>.optionalString(key: String): String? =
      get(key)?.let { it as String }

  /** Makes malformed document failures independent of Firebase and casting exceptions. */
  internal fun <T> decodeData(block: () -> T): T =
      try {
        block()
      } catch (e: Exception) {
        throw EventsException(EventsError.INVALID_EVENT_DATA, e)
      }
}
