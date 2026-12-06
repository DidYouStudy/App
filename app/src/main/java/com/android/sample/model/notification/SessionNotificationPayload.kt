// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Intent
import android.net.Uri
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import java.time.Instant

/**
 * What the alarm of one event carries: the event, and the notifications still to show for it.
 *
 * An event has a single alarm, set for the first of [pending]. When it goes off, that notification
 * is shown and the alarm is set again for what remains ([afterNext]). So cancelling or replacing
 * the notifications of an event is cancelling or replacing one alarm, whatever the number of
 * breaks.
 *
 * The system fires the alarm as an [Intent], possibly after the app was killed, so everything the
 * receiver needs travels in the extras of that intent ([writeTo] and [fromIntent]). Instants are
 * kept to the millisecond, the precision of the alarm service.
 *
 * @property eventId ID of the personal event.
 * @property subject subject of the event, if it has one; shown in the notification texts.
 * @property type type of the event, named in the texts when there is no [subject].
 * @property startsAt when the event starts, which the "starts in N minutes" text counts to.
 * @property pending the notifications still to show, earliest first; never empty.
 */
data class SessionNotificationPayload(
    val eventId: String,
    val subject: String?,
    val type: EventType,
    val startsAt: Instant,
    val pending: List<ScheduledNotification>,
) {
  init {
    require(pending.isNotEmpty()) { "A payload needs at least one notification" }
  }

  /** The notification to show when the alarm goes off. */
  val next: ScheduledNotification
    get() = pending.first()

  /** The payload for what remains once [next] has been shown, or null when it was the last one. */
  fun afterNext(): SessionNotificationPayload? =
      if (pending.size > 1) copy(pending = pending.drop(1)) else null

  /**
   * Writes this payload into [intent] and returns it, marked as the alarm of its event with
   * [identify], so that a new alarm of the same event replaces the old one.
   */
  fun writeTo(intent: Intent): Intent =
      identify(intent, eventId)
          .putExtra(EXTRA_EVENT_ID, eventId)
          .putExtra(EXTRA_SUBJECT, subject)
          .putExtra(EXTRA_TYPE, type.name)
          .putExtra(EXTRA_STARTS_AT, startsAt.toEpochMilli())
          .putExtra(EXTRA_KINDS, pending.map { it.kind.name }.toTypedArray())
          .putExtra(EXTRA_TIMES, pending.map { it.at.toEpochMilli() }.toLongArray())
          .putExtra(EXTRA_INDEXES, pending.map { it.index }.toIntArray())

  companion object {
    private const val EXTRA_EVENT_ID = "com.android.sample.notification.EVENT_ID"
    private const val EXTRA_SUBJECT = "com.android.sample.notification.SUBJECT"
    private const val EXTRA_TYPE = "com.android.sample.notification.TYPE"
    private const val EXTRA_STARTS_AT = "com.android.sample.notification.STARTS_AT"
    private const val EXTRA_KINDS = "com.android.sample.notification.KINDS"
    private const val EXTRA_TIMES = "com.android.sample.notification.TIMES"
    private const val EXTRA_INDEXES = "com.android.sample.notification.INDEXES"

    /** Builds the payload of [event] for [notifications], or null when there is nothing to show. */
    fun forEvent(
        event: PersonalEvent,
        notifications: List<ScheduledNotification>,
    ): SessionNotificationPayload? =
        if (notifications.isEmpty()) {
          null
        } else {
          SessionNotificationPayload(
              eventId = event.id,
              subject = event.details.subject,
              type = event.details.type,
              startsAt = event.details.startsAt,
              pending = notifications,
          )
        }

    /**
     * Marks [intent] as the one of the alarm of the event with ID [eventId], and returns it.
     *
     * The system tells two alarms apart by the action, data, component, type and categories of
     * their intents, and ignores the extras. The event is therefore put in the data: alarms of the
     * same event are the same alarm to the system, and alarms of different events never are. The ID
     * is encoded, so any ID gives a distinct, valid value.
     *
     * Scheduling goes through [writeTo]. Cancelling has only the ID, so it calls this directly on
     * an intent built like the scheduled one.
     */
    fun identify(intent: Intent, eventId: String): Intent =
        intent.setData(Uri.Builder().scheme(IDENTITY_SCHEME).appendPath(eventId).build())

    private const val IDENTITY_SCHEME = "dys-session"

    /**
     * Reads a payload from [intent], or returns null if the extras are missing or inconsistent, so
     * a damaged or foreign intent is ignored rather than crashing the receiver.
     */
    fun fromIntent(intent: Intent): SessionNotificationPayload? {
      val eventId = intent.getStringExtra(EXTRA_EVENT_ID) ?: return null
      val typeName = intent.getStringExtra(EXTRA_TYPE)
      val type = EventType.entries.firstOrNull { it.name == typeName } ?: return null
      if (!intent.hasExtra(EXTRA_STARTS_AT)) return null
      val startsAt = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_STARTS_AT, 0L))
      val kinds = intent.getStringArrayExtra(EXTRA_KINDS) ?: return null
      val times = intent.getLongArrayExtra(EXTRA_TIMES) ?: return null
      val indexes = intent.getIntArrayExtra(EXTRA_INDEXES) ?: return null
      if (kinds.isEmpty() || kinds.size != times.size || kinds.size != indexes.size) return null

      val pending =
          kinds.indices.map { i ->
            val kind = NotificationKind.entries.firstOrNull { it.name == kinds[i] } ?: return null
            ScheduledNotification(kind, Instant.ofEpochMilli(times[i]), indexes[i])
          }
      return SessionNotificationPayload(
          eventId = eventId,
          subject = intent.getStringExtra(EXTRA_SUBJECT),
          type = type,
          startsAt = startsAt,
          pending = pending,
      )
    }
  }
}
