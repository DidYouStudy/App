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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the payload of an event's alarm and how it travels in an [Intent]. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationPayloadTest {
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")

  private val notifications =
      listOf(
          ScheduledNotification(NotificationKind.START_SOON, Instant.parse("2026-10-28T12:50:00Z")),
          ScheduledNotification(
              NotificationKind.BREAK_START,
              Instant.parse("2026-10-28T13:45:00Z"),
              index = 1,
          ),
          ScheduledNotification(
              NotificationKind.SESSION_END,
              Instant.parse("2026-10-28T14:00:00Z"),
          ),
      )

  /** Builds the payload of "event-1", an exercise session, with the notifications above. */
  private fun payload(
      subject: String? = "Algebra",
      pending: List<ScheduledNotification> = notifications,
  ) = SessionNotificationPayload("event-1", subject, EventType.EXERCISE_SESSION, startsAt, pending)

  /** Builds a one-hour personal event starting at [startsAt]. */
  private fun event(id: String, type: EventType, subject: String?) =
      PersonalEvent(
          id = id,
          ownerId = "alice",
          details = EventDetails(type, subject, startsAt, startsAt.plusSeconds(3600)),
          createdAt = Instant.EPOCH,
      )

  /** Writing a payload to an intent and reading it back gives an equal payload. */
  @Test
  fun payloadSurvivesTheIntent() {
    val original = payload()

    val read = SessionNotificationPayload.fromIntent(original.writeTo(Intent()))

    assertEquals(original, read)
  }

  /** An event without a subject keeps a null subject through the intent, not an empty one. */
  @Test
  fun missingSubjectSurvivesTheIntent() {
    val original = payload(subject = null)

    val read = SessionNotificationPayload.fromIntent(original.writeTo(Intent()))

    assertNull(read!!.subject)
    assertEquals(original, read)
  }

  /** The notification shown when the alarm goes off is the first one of the list. */
  @Test
  fun nextIsTheEarliestPendingNotification() {
    assertEquals(notifications.first(), payload().next)
  }

  /** Each alarm hands what remains to the next one, until the last notification is shown. */
  @Test
  fun afterNextDropsTheShownNotificationUntilNoneIsLeft() {
    val second = payload().afterNext()!!
    assertEquals(notifications.drop(1), second.pending)
    assertEquals("event-1", second.eventId)
    assertEquals(startsAt, second.startsAt)

    val third = second.afterNext()!!
    assertEquals(notifications.drop(2), third.pending)

    assertNull(third.afterNext())
  }

  /** A payload with nothing to show cannot be built, since it would be an alarm for nothing. */
  @Test
  fun payloadWithoutNotificationsIsRefused() {
    assertThrows(IllegalArgumentException::class.java) { payload(pending = emptyList()) }
  }

  /** The payload of an event takes its ID, subject, type and start from the event. */
  @Test
  fun forEventTakesTheDetailsOfTheEvent() {
    val payload =
        SessionNotificationPayload.forEvent(
            event("event-9", EventType.LAB, "Chemistry"),
            notifications,
        )

    assertEquals(
        SessionNotificationPayload("event-9", "Chemistry", EventType.LAB, startsAt, notifications),
        payload,
    )
  }

  /** With no notification due, for example an event that is over, there is no payload at all. */
  @Test
  fun forEventHasNoPayloadWhenNothingIsDue() {
    assertNull(
        SessionNotificationPayload.forEvent(event("event-9", EventType.OTHER, null), emptyList())
    )
  }

  /** Successive alarms of one event must replace each other, so the system must see them equal. */
  @Test
  fun alarmsOfTheSameEventAreTheSameToTheSystem() {
    val first = payload().writeTo(Intent("ACTION"))
    val later = payload().afterNext()!!.writeTo(Intent("ACTION"))

    assertTrue(first.filterEquals(later))
  }

  /** Alarms of two events must never replace each other, so the system must see them differ. */
  @Test
  fun alarmsOfDifferentEventsAreDifferentToTheSystem() {
    val first = payload().writeTo(Intent("ACTION"))
    val other = payload().copy(eventId = "event-2").writeTo(Intent("ACTION"))

    assertFalse(first.filterEquals(other))
  }

  /** Cancelling has only the ID, so its intent must match the one scheduling wrote. */
  @Test
  fun identifyGivesTheSameAlarmAsTheWrittenIntent() {
    val written = payload().writeTo(Intent("ACTION"))
    val forCancel = SessionNotificationPayload.identify(Intent("ACTION"), "event-1")

    assertTrue(written.filterEquals(forCancel))
  }

  /** IDs with characters that mean something in a URI must still give distinct alarms. */
  @Test
  fun identifyKeepsAwkwardIdsApart() {
    val ids = listOf("a/b", "a b", "a?b", "a#b", "a%2Fb", "")
    val datas = ids.map { SessionNotificationPayload.identify(Intent("ACTION"), it).data }

    assertEquals(ids.size, datas.toSet().size)
  }

  /** An intent that is not ours, with no extras, is ignored instead of crashing the receiver. */
  @Test
  fun intentWithoutExtrasIsIgnored() {
    assertNull(SessionNotificationPayload.fromIntent(Intent()))
  }

  /** Removing any one required extra makes the intent unreadable; only the subject is optional. */
  @Test
  fun intentMissingAnyRequiredExtraIsIgnored() {
    val full = payload().writeTo(Intent())
    assertNotNull(SessionNotificationPayload.fromIntent(full))

    val keys = full.extras!!.keySet().filter { it != "com.android.sample.notification.SUBJECT" }
    for (key in keys) {
      val damaged = payload().writeTo(Intent())
      damaged.removeExtra(key)
      assertNull(key, SessionNotificationPayload.fromIntent(damaged))
    }
  }

  /** Lists of different lengths cannot be paired up into notifications, so they are refused. */
  @Test
  fun intentWithMismatchedListsIsIgnored() {
    val intent = payload().writeTo(Intent())
    intent.putExtra("com.android.sample.notification.TIMES", longArrayOf(1L))

    assertNull(SessionNotificationPayload.fromIntent(intent))
  }

  /** Empty lists would make a payload with nothing to show, so they are refused. */
  @Test
  fun intentWithEmptyListsIsIgnored() {
    val intent = payload().writeTo(Intent())
    intent.putExtra("com.android.sample.notification.KINDS", emptyArray<String>())
    intent.putExtra("com.android.sample.notification.TIMES", longArrayOf())
    intent.putExtra("com.android.sample.notification.INDEXES", intArrayOf())

    assertNull(SessionNotificationPayload.fromIntent(intent))
  }

  /** A notification kind or event type this version does not know is refused, not guessed. */
  @Test
  fun intentWithUnknownKindOrTypeIsIgnored() {
    val badKind = payload().writeTo(Intent())
    badKind.putExtra(
        "com.android.sample.notification.KINDS",
        arrayOf("START_SOON", "NOT_A_KIND", "SESSION_END"),
    )
    assertNull(SessionNotificationPayload.fromIntent(badKind))

    val badType = payload().writeTo(Intent())
    badType.putExtra("com.android.sample.notification.TYPE", "NOT_A_TYPE")
    assertNull(SessionNotificationPayload.fromIntent(badType))
  }
}
