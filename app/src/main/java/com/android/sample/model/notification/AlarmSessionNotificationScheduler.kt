// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.settings.AppSettingsRepository
import java.time.Clock
import java.time.Duration

/**
 * A [SessionNotificationScheduler] that delivers the notifications with the Android alarm service.
 *
 * What is due and when comes from [SessionNotificationCalculator], and the user's reminder settings
 * decide whether and how early. An event has one alarm (see [SessionNotificationAlarms]), so
 * scheduling an event again replaces its alarm. Scheduling and cancelling run while an event is
 * being saved or deleted, so neither ever throws: a failure is logged and the save goes on.
 *
 * @param context any context; the application context is kept.
 * @param settings the device settings: whether reminders are on, and how long before a session
 *   starts the reminder is due. Read at each call, so a change applies to the next event saved.
 * @param receiverClass the receiver that shows a notification when an alarm goes off.
 * @param clock the clock deciding which notifications are already in the past.
 */
class AlarmSessionNotificationScheduler(
    context: Context,
    private val settings: AppSettingsRepository,
    receiverClass: Class<out BroadcastReceiver>,
    private val clock: Clock = Clock.systemDefaultZone(),
) : SessionNotificationScheduler {
  private val context: Context = context.applicationContext
  private val alarms = SessionNotificationAlarms(this.context, receiverClass)

  /**
   * Sets the alarm of [event] for its next reminder, replacing any earlier one. The alarm is
   * cancelled instead when reminders are off or nothing is left to show.
   */
  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) {
    try {
      val current = settings.settings.value
      if (!current.notificationsEnabled) {
        alarms.cancel(event.id)
        return
      }
      val notifications =
          SessionNotificationCalculator.compute(
              event,
              preferences,
              clock,
              Duration.ofMinutes(current.reminderLeadMinutes.toLong()),
          )
      val payload = SessionNotificationPayload.forEvent(event, notifications)
      if (payload == null) {
        // Nothing is left to show, for example because the event is over: drop an older alarm.
        alarms.cancel(event.id)
      } else {
        alarms.set(payload)
      }
    } catch (exception: Exception) {
      Log.w(TAG, "Could not schedule the notifications of event ${event.id}", exception)
    }
  }

  /** Cancels the alarm of the event and removes the notification it still shows. */
  override fun cancelForEvent(eventId: String) {
    try {
      alarms.cancel(eventId)
      // A notification already shown for the event is about something that no longer exists.
      NotificationManagerCompat.from(context)
          .cancel(eventId, SessionNotificationAlarms.NOTIFICATION_ID)
    } catch (exception: Exception) {
      Log.w(TAG, "Could not cancel the notifications of event $eventId", exception)
    }
  }

  private companion object {
    const val TAG = "SessionNotifications"
  }
}
