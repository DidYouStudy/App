// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.StudyRingCalculator
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests which notifications are due for a personal event, without any Android API. */
class SessionNotificationCalculatorTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(zone)

  /** A clock a day before every event of these tests, so nothing is filtered out as past. */
  private val earlyClock = Clock.fixed(instant("00:00").minus(Duration.ofDays(1)), zone)

  /** An hour-long event with the default 45 minute focus period and 10 minute break. */
  @Test
  fun hourLongEventHasAllFourKinds() {
    assertEquals(
        listOf(
            "13:50 START_SOON",
            "14:45 BREAK_START #1",
            "14:55 BREAK_END #1",
            "15:00 SESSION_END",
        ),
        labels(compute("14:00", "15:00")),
    )
  }

  /** A session shorter than one focus period has no break. */
  @Test
  fun shortEventHasNoBreak() {
    assertEquals(
        listOf("13:50 START_SOON", "14:30 SESSION_END"),
        labels(compute("14:00", "14:30")),
    )
  }

  /** A break that would start exactly when the event ends is not announced. */
  @Test
  fun breakStartingAtEndIsNotAnnounced() {
    assertEquals(
        listOf("13:50 START_SOON", "14:45 SESSION_END"),
        labels(compute("14:00", "14:45")),
    )
  }

  /** A break cut short by the end is announced, but its end is left to the planned-end reminder. */
  @Test
  fun breakCutByEndHasNoBreakEnd() {
    assertEquals(
        listOf("13:50 START_SOON", "14:45 BREAK_START #1", "14:50 SESSION_END"),
        labels(compute("14:00", "14:50")),
    )
  }

  /** A break ending exactly with the event has no separate end notification. */
  @Test
  fun breakEndingAtEndHasNoBreakEnd() {
    assertEquals(
        listOf("13:50 START_SOON", "14:45 BREAK_START #1", "14:55 SESSION_END"),
        labels(compute("14:00", "14:55")),
    )
  }

  /** Long events get one numbered pair of notifications per break. */
  @Test
  fun longEventHasNumberedBreaks() {
    assertEquals(
        listOf(
            "13:50 START_SOON",
            "14:45 BREAK_START #1",
            "14:55 BREAK_END #1",
            "15:40 BREAK_START #2",
            "15:50 BREAK_END #2",
            "16:35 BREAK_START #3",
            "16:45 BREAK_END #3",
            "17:00 SESSION_END",
        ),
        labels(compute("14:00", "17:00")),
    )
  }

  /** The user's break preferences decide where the breaks are. */
  @Test
  fun customPreferencesMoveBreaks() {
    assertEquals(
        listOf(
            "13:50 START_SOON",
            "14:30 BREAK_START #1",
            "14:35 BREAK_END #1",
            "15:05 BREAK_START #2",
            "15:10 BREAK_END #2",
            "15:40 SESSION_END",
        ),
        labels(compute("14:00", "15:40", frequency = 30, length = 5)),
    )
  }

  /** Notifications already in the past are not scheduled. */
  @Test
  fun pastNotificationsAreOmitted() {
    assertEquals(
        listOf("14:55 BREAK_END #1", "15:00 SESSION_END"),
        labels(compute("14:00", "15:00", now = "14:50")),
    )
  }

  /** A reminder due within the lead time of an event about to start is already past. */
  @Test
  fun startSoonIsOmittedWhenStartIsImminent() {
    assertEquals(
        listOf("14:45 BREAK_START #1", "14:55 BREAK_END #1", "15:00 SESSION_END"),
        labels(compute("14:00", "15:00", now = "13:55")),
    )
  }

  /** The start reminder follows the lead time the user chose, including "at start". */
  @Test
  fun startLeadMovesTheStartReminder() {
    assertEquals("14:00 START_SOON", labels(compute("14:00", "14:30", leadMinutes = 0)).first())
    assertEquals("13:55 START_SOON", labels(compute("14:00", "14:30", leadMinutes = 5)).first())
    assertEquals("13:45 START_SOON", labels(compute("14:00", "14:30", leadMinutes = 15)).first())
  }

  /** A lead longer than the time left to the start leaves no start reminder, but keeps the rest. */
  @Test
  fun leadLongerThanTimeLeftOmitsOnlyTheStartReminder() {
    assertEquals(
        listOf("14:30 SESSION_END"),
        labels(compute("14:00", "14:30", now = "13:50", leadMinutes = 15)),
    )
  }

  /** With "at start", a start reminder due exactly now is left out like any past notification. */
  @Test
  fun startReminderAtStartIsOmittedOnceTheEventHasStarted() {
    assertEquals(
        listOf("14:30 SESSION_END"),
        labels(compute("14:00", "14:30", now = "14:00", leadMinutes = 0)),
    )
  }

  /** A negative lead is treated as zero: the reminder never comes after the start. */
  @Test
  fun negativeLeadIsTreatedAsAtStart() {
    assertEquals("14:00 START_SOON", labels(compute("14:00", "14:30", leadMinutes = -5)).first())
  }

  /** A notification due exactly now is left out: the moment has already come. */
  @Test
  fun notificationDueExactlyNowIsOmitted() {
    assertEquals(
        listOf("14:55 BREAK_END #1", "15:00 SESSION_END"),
        labels(compute("14:00", "15:00", now = "14:45")),
    )
    assertEquals(emptyList<String>(), labels(compute("14:00", "15:00", now = "15:00")))
  }

  /** The remaining breaks keep their numbers when earlier ones are in the past. */
  @Test
  fun remainingBreaksKeepTheirNumbers() {
    assertEquals(
        listOf(
            "15:50 BREAK_END #2",
            "16:35 BREAK_START #3",
            "16:45 BREAK_END #3",
            "17:00 SESSION_END",
        ),
        labels(compute("14:00", "17:00", now = "15:45")),
    )
  }

  /** An event that is over has nothing left to notify. */
  @Test
  fun finishedEventHasNoNotifications() {
    assertEquals(emptyList<String>(), labels(compute("14:00", "15:00", now = "16:00")))
  }

  /** Zero or negative break preferences mean no breaks and never throw. */
  @Test
  fun invalidPreferencesGiveNoBreaks() {
    val expected = listOf("13:50 START_SOON", "15:00 SESSION_END")
    assertEquals(expected, labels(compute("14:00", "15:00", frequency = 0)))
    assertEquals(expected, labels(compute("14:00", "15:00", length = 0)))
    assertEquals(expected, labels(compute("14:00", "15:00", frequency = -45)))
    assertEquals(expected, labels(compute("14:00", "15:00", length = -10)))
  }

  /** The longest allowed event (24 hours) with frequent breaks stays a bounded list. */
  @Test
  fun longestEventHasBoundedNotifications() {
    val notifications = compute("00:00", "00:00", frequency = 30, length = 5, endsNextDay = true)
    // START_SOON and SESSION_END, plus 41 breaks of 35 minutes with a start and an end each.
    assertEquals(2 + 2 * 41, notifications.size)
    assertEquals(notifications.sortedBy { it.at }, notifications)
  }

  /**
   * Only a safeguard against drift, not the specification: the expected times above are the
   * specification. The break rule is written twice, here and in [StudyRingCalculator], and this
   * test walks the ring minute by minute to check that both agree. The ring must switch to a break
   * exactly at each BREAK_START and back to studying exactly at each BREAK_END, and nowhere else.
   */
  @Test
  fun breakNotificationsMatchRingTransitions() {
    val cases =
        listOf(
            Triple("14:00", "15:00", 45 to 10),
            Triple("14:00", "14:45", 45 to 10),
            Triple("14:00", "14:50", 45 to 10),
            Triple("14:00", "14:55", 45 to 10),
            Triple("14:00", "17:00", 45 to 10),
            Triple("14:00", "15:40", 30 to 5),
            Triple("14:00", "16:00", 25 to 5),
        )
    for ((start, end, prefs) in cases) {
      val (frequency, length) = prefs
      val notifications = compute(start, end, frequency, length)
      val startsAt = instant(start)
      val endsAt = instant(end)

      val ringBreakStarts = mutableListOf<Instant>()
      val ringBreakEnds = mutableListOf<Instant>()
      var previous = RingMode.STUDYING
      var now = startsAt
      while (now.isBefore(endsAt)) {
        val mode =
            StudyRingCalculator.compute(
                    startsAt,
                    endsAt,
                    now,
                    Duration.ofMinutes(frequency.toLong()),
                    Duration.ofMinutes(length.toLong()),
                )
                .mode
        if (previous == RingMode.STUDYING && mode == RingMode.BREAK) ringBreakStarts.add(now)
        if (previous == RingMode.BREAK && mode == RingMode.STUDYING) ringBreakEnds.add(now)
        previous = mode
        now = now.plus(Duration.ofMinutes(1))
      }

      val message = "$start-$end with $frequency/$length"
      assertEquals(
          message,
          ringBreakStarts,
          notifications.filter { it.kind == NotificationKind.BREAK_START }.map { it.at },
      )
      assertEquals(
          message,
          ringBreakEnds,
          notifications.filter { it.kind == NotificationKind.BREAK_END }.map { it.at },
      )
    }
  }

  /**
   * Computes the notifications of an event on 2026-10-28 from [start] to [end] (Zurich time).
   *
   * @param leadMinutes minutes before [start] the start reminder is due; 10, the app's default.
   * @param endsNextDay whether [end] is on the next day, to build a 24 hour event.
   */
  private fun compute(
      start: String,
      end: String,
      frequency: Int = 45,
      length: Int = 10,
      now: String? = null,
      leadMinutes: Long = 10,
      endsNextDay: Boolean = false,
  ): List<ScheduledNotification> {
    val endsAt = if (endsNextDay) instant(end).plus(Duration.ofDays(1)) else instant(end)
    val event =
        PersonalEvent(
            id = "event-1",
            ownerId = "alice",
            details = EventDetails(EventType.STUDY_SESSION, "Math", instant(start), endsAt),
            createdAt = Instant.EPOCH,
        )
    val preferences =
        UserPreferences(
            userId = "alice",
            breakFrequencyMinutes = frequency,
            breakLengthMinutes = length,
        )
    val clock = if (now == null) earlyClock else clockAt(now)
    return SessionNotificationCalculator.compute(
        event,
        preferences,
        clock,
        Duration.ofMinutes(leadMinutes),
    )
  }

  /** Renders notifications as "HH:mm KIND" or "HH:mm KIND #n" in Zurich time. */
  private fun labels(notifications: List<ScheduledNotification>): List<String> = notifications.map {
    val time = timeFormat.format(it.at)
    if (it.index == 0) "$time ${it.kind}" else "$time ${it.kind} #${it.index}"
  }

  private fun clockAt(localTime: String): Clock = Clock.fixed(instant(localTime), zone)

  private fun instant(localTime: String): Instant =
      LocalDateTime.parse("2026-10-28T$localTime").atZone(zone).toInstant()
}
