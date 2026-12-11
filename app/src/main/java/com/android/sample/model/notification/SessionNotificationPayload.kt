// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.Intent
import android.net.Uri
import com.android.sample.model.event.EventType
import com.android.sample.model.event.PersonalEvent
import java.time.Duration
import java.time.Instant

/**
 * What one alarm carries: an event, and the one notification to show for it.
 *
 * The system fires the alarm as an [Intent], possibly after the app was killed, so everything the
 * receiver needs travels in the extras of that intent ([writeTo] and [fromIntent]). Instants are
 * kept to the millisecond, the precision of the alarm service.
 *
 * @property eventId ID of the personal event.
 * @property subject subject of the event, if it has one; shown in the notification texts.
 * @property type type of the event, named in the texts when there is no [subject].
 * @property startsAt when the event starts, which the "starts in N minutes" text counts to.
 * @property notification what to show, and when.
 */
data class SessionNotificationPayload(
    val eventId: String,
    val subject: String?,
    val type: EventType,
    val startsAt: Instant,
    val notification: ScheduledNotification,
) {
  /**
   * Writes this payload into [intent] and returns it, marked with [identify] as the alarm number
   * [position] of its event.
   */
  fun writeTo(intent: Intent, position: Int): Intent =
      identify(intent, eventId, position)
          .putExtra(EXTRA_EVENT_ID, eventId)
          .putExtra(EXTRA_SUBJECT, subject)
          .putExtra(EXTRA_TYPE, type.name)
          .putExtra(EXTRA_STARTS_AT, startsAt.toEpochMilli())
          .putExtra(EXTRA_KIND, notification.kind.name)
          .putExtra(EXTRA_TIME, notification.at.toEpochMilli())

  /** Whether, at [now], the notification is more than [LATE_LIMIT] past its due time. */
  fun isTooLateAt(now: Instant): Boolean = now.isAfter(notification.at.plus(LATE_LIMIT))

  companion object {
    /** How long after its due time a notification is still shown. */
    val LATE_LIMIT: Duration = Duration.ofMinutes(5)

    private const val EXTRA_EVENT_ID = "com.android.sample.notification.EVENT_ID"
    private const val EXTRA_SUBJECT = "com.android.sample.notification.SUBJECT"
    private const val EXTRA_TYPE = "com.android.sample.notification.TYPE"
    private const val EXTRA_STARTS_AT = "com.android.sample.notification.STARTS_AT"
    private const val EXTRA_KIND = "com.android.sample.notification.KIND"
    private const val EXTRA_TIME = "com.android.sample.notification.TIME"

    /** Builds the payload showing [notification] for [event]. */
    fun forEvent(
        event: PersonalEvent,
        notification: ScheduledNotification,
    ): SessionNotificationPayload =
        SessionNotificationPayload(
            eventId = event.id,
            subject = event.details.subject,
            type = event.details.type,
            startsAt = event.details.startsAt,
            notification = notification,
        )

    /**
     * Marks [intent] as the one of alarm number [position] of the event with ID [eventId], and
     * returns it.
     *
     * The system tells two alarms apart by the action, data, component, type and categories of
     * their intents, and ignores the extras. The event and the position are therefore put in the
     * data. The ID is encoded, so any ID gives a distinct, valid value.
     *
     * Scheduling goes through [writeTo]. Cancelling has no payload, so it calls this directly on an
     * intent built like the scheduled one.
     */
    fun identify(intent: Intent, eventId: String, position: Int): Intent =
        intent.setData(
            Uri.Builder()
                .scheme(IDENTITY_SCHEME)
                .appendPath(eventId)
                .appendPath(position.toString())
                .build()
        )

    private const val IDENTITY_SCHEME = "dys-session"

    /**
     * Reads a payload from [intent], or returns null if the extras are missing or inconsistent, so
     * a damaged or foreign intent is ignored rather than crashing the receiver.
     */
    fun fromIntent(intent: Intent): SessionNotificationPayload? {
      val eventId = intent.getStringExtra(EXTRA_EVENT_ID)?.takeIf { it.isNotBlank() } ?: return null
      val typeName = intent.getStringExtra(EXTRA_TYPE)
      val type = EventType.entries.firstOrNull { it.name == typeName } ?: return null
      if (!intent.hasExtra(EXTRA_STARTS_AT)) return null
      val startsAt = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_STARTS_AT, 0L))
      val kindName = intent.getStringExtra(EXTRA_KIND)
      val kind = NotificationKind.entries.firstOrNull { it.name == kindName } ?: return null
      if (!intent.hasExtra(EXTRA_TIME)) return null
      val at = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_TIME, 0L))

      return SessionNotificationPayload(
          eventId = eventId,
          subject = intent.getStringExtra(EXTRA_SUBJECT),
          type = type,
          startsAt = startsAt,
          notification = ScheduledNotification(kind, at),
      )
    }
  }
}
