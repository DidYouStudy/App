// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.event

import com.google.firebase.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Explicit wire format; missing optional values default, malformed values fail the whole read. */
internal object EventFirestoreMapper {
  /** Start timestamp field shared by both event kinds. Keep it aligned with Firestore rules. */
  const val STARTS_AT = "startsAt"

  /** End timestamp field shared by both event kinds. Keep it aligned with Firestore rules. */
  const val ENDS_AT = "endsAt"

  /** Serializes caller-supplied UTC timestamps at Firestore microsecond precision. */
  fun encode(event: PersonalEvent): Map<String, Any?> =
      with(event) {
        encodeDetails(details) +
            mapOf(
                "ownerId" to ownerId,
                "createdAt" to timestamp(createdAt),
                "importKey" to importKey,
            ) +
            encodeTaskUpdate(tasks, updatedAt)
      }

  /** Serializes the fields changed by a checklist write. */
  fun encodeTaskUpdate(tasks: List<EventTask>, updatedAt: Instant): Map<String, Any> =
      mapOf(
          "tasks" to
              tasks.map {
                mapOf("text" to it.text, "completedAt" to it.completedAt?.let(::timestamp))
              },
          "updatedAt" to timestamp(updatedAt),
      )

  /** Uses the document path as the event ID and verifies the stored owner. */
  fun decode(id: String, owner: String, data: Map<String, Any?>): PersonalEvent = decodeData {
    require(data["ownerId"] == owner)
    PersonalEvent(
        id,
        owner,
        decodeDetails(data),
        instant(data["createdAt"]),
        instant(data["updatedAt"]),
        if (!data.containsKey("tasks")) emptyList()
        else
            (data["tasks"] as List<*>).map {
              val task = it as Map<*, *>
              EventTask(task["text"] as String, task["completedAt"]?.let(::instant))
            },
        data.optionalString("importKey"),
    )
  }

  /**
   * Encodes the fields shared by every [Event] kind, flat at the top level of the document, so
   * personal events and group sessions keep the same field names.
   */
  fun encodeDetails(details: EventDetails): Map<String, Any?> =
      with(details) {
        mapOf(
            "type" to type.name,
            "subject" to subject,
            STARTS_AT to timestamp(startsAt),
            ENDS_AT to timestamp(endsAt),
            "location" to location,
            "description" to description,
        )
      }

  /** Decodes the fields written by [encodeDetails]; call inside [decodeData]. */
  fun decodeDetails(data: Map<String, Any?>): EventDetails =
      EventDetails(
          type = EventType.valueOf(data["type"] as String),
          subject = data.optionalString("subject"),
          startsAt = instant(data[STARTS_AT]),
          endsAt = instant(data[ENDS_AT]),
          location = data.optionalString("location"),
          description = data.optionalString("description"),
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
