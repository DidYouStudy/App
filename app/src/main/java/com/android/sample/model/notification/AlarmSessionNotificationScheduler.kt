// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.settings.AppSettingsRepository
import java.time.Clock
import java.time.Duration

/**
 * A [SessionNotificationScheduler] that delivers the notifications with the Android alarm service.
 *
 * What is due and when comes from [SessionNotificationCalculator], and the user's reminder lead
 * time decides how early. It does not look at what the device allows: that is checked when an alarm
 * goes off, by the receiver. Each notification gets its own alarm (see
 * [SessionNotificationAlarms]), and how many an event has is saved on the device, so that they can
 * all be cancelled later, even after the app was restarted. Scheduling and cancelling run while an
 * event is being saved or deleted, so neither ever throws: a failure is logged and the save goes
 * on.
 *
 * @param context any context; the application context is kept.
 * @param settings the device settings: how long before a session starts the reminder is due. Read
 *   at each call, so a change applies to the next event saved.
 * @param receiverClass the receiver that shows a notification when an alarm goes off.
 * @param refreshReceiverClass the receiver that resyncs the notifications when the refresh alarm
 *   goes off.
 * @param clock the clock deciding which notifications are already in the past.
 */
class AlarmSessionNotificationScheduler(
    context: Context,
    private val settings: AppSettingsRepository,
    receiverClass: Class<out BroadcastReceiver>,
    refreshReceiverClass: Class<out BroadcastReceiver>,
    private val clock: Clock = Clock.systemDefaultZone(),
) : SessionNotificationScheduler {
  private val context: Context = context.applicationContext
  private val alarms = SessionNotificationAlarms(this.context, receiverClass)
  private val refreshAlarm = SessionNotificationRefreshAlarm(this.context, refreshReceiverClass)
  /** The number of alarms set for each event, by event ID. */
  private val alarmCounts =
      this.context.getSharedPreferences(ALARM_COUNTS_FILE, Context.MODE_PRIVATE)

  /**
   * Replaces the alarms of [event] with one for each reminder still to show within
   * [SessionNotificationScheduler.HORIZON]. None is set when nothing is left to show.
   */
  override fun scheduleForEvent(event: PersonalEvent, preferences: UserPreferences) {
    try {
      cancelAlarms(event.id)
      setAlarms(event, preferences)
    } catch (exception: Exception) {
      Log.w(TAG, "Could not schedule the notifications of event ${event.id}", exception)
    }
  }

  /** Cancels the alarms of the event and removes the notification it still shows. */
  override fun cancelForEvent(eventId: String) {
    try {
      cancelAlarms(eventId)
      // A notification already shown for the event is about something that no longer exists.
      NotificationManagerCompat.from(context)
          .cancel(eventId, SessionNotificationAlarms.NOTIFICATION_ID)
    } catch (exception: Exception) {
      Log.w(TAG, "Could not cancel the notifications of event $eventId", exception)
    }
  }

  /**
   * Cancels every alarm set on this device, then sets those of [events]. An event that fails is
   * skipped; the others are still set.
   */
  override fun rescheduleAll(events: List<PersonalEvent>, preferences: UserPreferences) {
    try {
      cancelAllAlarms()
    } catch (exception: Exception) {
      Log.w(TAG, "Could not cancel the previous notifications", exception)
    }
    events.forEach { event ->
      try {
        setAlarms(event, preferences)
      } catch (exception: Exception) {
        Log.w(TAG, "Could not schedule the notifications of event ${event.id}", exception)
      }
    }
  }

  /** Cancels every alarm set on this device, the refresh included, and the notifications shown. */
  override fun cancelAll() {
    try {
      cancelAllAlarms()
      refreshAlarm.cancel()
      // The session reminders are the app's only notifications.
      NotificationManagerCompat.from(context).cancelAll()
    } catch (exception: Exception) {
      Log.w(TAG, "Could not cancel the notifications", exception)
    }
  }

  /** Sets the refresh alarm [SessionNotificationScheduler.REFRESH_INTERVAL] after now. */
  override fun scheduleRefresh() {
    try {
      refreshAlarm.set(clock.instant().plus(SessionNotificationScheduler.REFRESH_INTERVAL))
    } catch (exception: Exception) {
      Log.w(TAG, "Could not schedule the next refresh", exception)
    }
  }

  /**
   * Sets one alarm for each notification of [event] due within
   * [SessionNotificationScheduler.HORIZON], and saves their number. Expects no alarm of [event] to
   * be set.
   */
  private fun setAlarms(event: PersonalEvent, preferences: UserPreferences) {
    val current = settings.settings.value
    val notifications =
        SessionNotificationCalculator.compute(
            event,
            preferences,
            clock,
            Duration.ofMinutes(current.reminderLeadMinutes.toLong()),
            SessionNotificationScheduler.HORIZON,
        )
    if (notifications.isEmpty()) return
    // Saved before setting the alarms, so that those set before a failure can still be cancelled.
    alarmCounts.edit { putInt(event.id, notifications.size) }
    notifications.forEachIndexed { position, notification ->
      alarms.schedule(SessionNotificationPayload.forEvent(event, notification), position)
    }
  }

  /** Cancels every alarm set for the event with ID [eventId], and forgets their number. */
  private fun cancelAlarms(eventId: String) {
    repeat(alarmCounts.getInt(eventId, 0)) { position -> alarms.cancel(eventId, position) }
    alarmCounts.edit { remove(eventId) }
  }

  /** Cancels the alarms of every event with a saved number, and forgets all the numbers. */
  private fun cancelAllAlarms() {
    alarmCounts.all.forEach { (eventId, count) ->
      repeat(count as? Int ?: 0) { position -> alarms.cancel(eventId, position) }
    }
    alarmCounts.edit { clear() }
  }

  private companion object {
    const val TAG = "SessionNotifications"
    const val ALARM_COUNTS_FILE = "session_notification_alarms"
  }
}
