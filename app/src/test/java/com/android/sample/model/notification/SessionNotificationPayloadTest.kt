// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Intent
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the payload of an alarm and how it travels in an [Intent]. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationPayloadTest {
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")

  private val notification =
      ScheduledNotification(NotificationKind.BREAK_START, Instant.parse("2026-10-28T13:45:00Z"))

  /** Builds the payload of "event-1", an exercise session, with the notification above. */
  private fun payload(subject: String? = "Algebra") =
      SessionNotificationPayload(
          "event-1",
          subject,
          EventType.EXERCISE_SESSION,
          startsAt,
          notification,
      )

  /** Writing a payload to an intent and reading it back gives an equal payload. */
  @Test
  fun payloadSurvivesTheIntent() {
    val original = payload()

    val read = SessionNotificationPayload.fromIntent(original.writeTo(Intent(), 0))

    assertEquals(original, read)
  }

  /** An event without a subject keeps a null subject through the intent, not an empty one. */
  @Test
  fun missingSubjectSurvivesTheIntent() {
    val original = payload(subject = null)

    val read = SessionNotificationPayload.fromIntent(original.writeTo(Intent(), 0))

    assertNull(read!!.subject)
    assertEquals(original, read)
  }

  /** The payload of an event takes its ID, subject, type and start from the event. */
  @Test
  fun forEventTakesTheDetailsOfTheEvent() {
    val event =
        PersonalEvent(
            id = "event-9",
            ownerId = "alice",
            details =
                EventDetails(EventType.LAB, "Chemistry", startsAt, startsAt.plusSeconds(3600)),
            createdAt = Instant.EPOCH,
        )

    val payload = SessionNotificationPayload.forEvent(event, notification)

    assertEquals(
        SessionNotificationPayload("event-9", "Chemistry", EventType.LAB, startsAt, notification),
        payload,
    )
  }

  /** The same event and position name the same alarm, so setting it again replaces it. */
  @Test
  fun sameEventAndPositionAreTheSameAlarmToTheSystem() {
    val first = payload().writeTo(Intent("ACTION"), 1)
    val later = payload(subject = "Analysis").writeTo(Intent("ACTION"), 1)

    assertTrue(first.filterEquals(later))
  }

  /** Two positions of one event are two alarms, so one reminder never replaces another. */
  @Test
  fun differentPositionsAreDifferentToTheSystem() {
    val first = payload().writeTo(Intent("ACTION"), 0)
    val second = payload().writeTo(Intent("ACTION"), 1)

    assertFalse(first.filterEquals(second))
  }

  /** Alarms of two events must never replace each other, so the system must see them differ. */
  @Test
  fun alarmsOfDifferentEventsAreDifferentToTheSystem() {
    val first = payload().writeTo(Intent("ACTION"), 0)
    val other = payload().copy(eventId = "event-2").writeTo(Intent("ACTION"), 0)

    assertFalse(first.filterEquals(other))
  }

  /** Cancelling has no payload, so its intent must match the one scheduling wrote. */
  @Test
  fun identifyGivesTheSameAlarmAsTheWrittenIntent() {
    val written = payload().writeTo(Intent("ACTION"), 2)
    val forCancel = SessionNotificationPayload.identify(Intent("ACTION"), "event-1", 2)

    assertTrue(written.filterEquals(forCancel))
  }

  /** IDs with characters that mean something in a URI must still give distinct alarms. */
  @Test
  fun identifyKeepsAwkwardIdsApart() {
    val ids = listOf("a", "a/0", "a/b", "a b", "a?b", "a#b", "a%2Fb", "")
    val datas = ids.map { SessionNotificationPayload.identify(Intent("ACTION"), it, 0).data }

    assertEquals(ids.size, datas.toSet().size)
  }

  /** A notification exactly at the late limit is still on time; a millisecond more is too late. */
  @Test
  fun isTooLateOnlyPastTheLateLimit() {
    val limit = notification.at.plus(SessionNotificationPayload.LATE_LIMIT)

    assertFalse(payload().isTooLateAt(limit))
    assertTrue(payload().isTooLateAt(limit.plusMillis(1)))
  }

  /** An intent that is not ours, with no extras, is ignored instead of crashing the receiver. */
  @Test
  fun intentWithoutExtrasIsIgnored() {
    assertNull(SessionNotificationPayload.fromIntent(Intent()))
  }

  /** Removing any one required extra makes the intent unreadable; only the subject is optional. */
  @Test
  fun intentMissingAnyRequiredExtraIsIgnored() {
    val full = payload().writeTo(Intent(), 0)
    assertNotNull(SessionNotificationPayload.fromIntent(full))

    val keys = full.extras!!.keySet().filter { it != "com.android.sample.notification.SUBJECT" }
    for (key in keys) {
      val damaged = payload().writeTo(Intent(), 0)
      damaged.removeExtra(key)
      assertNull(key, SessionNotificationPayload.fromIntent(damaged))
    }
  }

  /** A notification kind or event type this version does not know is refused, not guessed. */
  @Test
  fun intentWithUnknownKindOrTypeIsIgnored() {
    val badKind = payload().writeTo(Intent(), 0)
    badKind.putExtra("com.android.sample.notification.KIND", "NOT_A_KIND")
    assertNull(SessionNotificationPayload.fromIntent(badKind))

    val badType = payload().writeTo(Intent(), 0)
    badType.putExtra("com.android.sample.notification.TYPE", "NOT_A_TYPE")
    assertNull(SessionNotificationPayload.fromIntent(badType))
  }

  /** An empty or blank event ID names no event, so the intent is refused like a missing one. */
  @Test
  fun intentWithBlankEventIdIsIgnored() {
    for (blankId in listOf("", "   ")) {
      val intent = payload().copy(eventId = blankId).writeTo(Intent(), 0)

      assertNull("ID \"$blankId\"", SessionNotificationPayload.fromIntent(intent))
    }
  }
}
