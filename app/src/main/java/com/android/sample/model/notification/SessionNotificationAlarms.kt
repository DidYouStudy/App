// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Sets and cancels the alarms of the events, with the Android alarm service. An event has one alarm
 * per notification, told apart by their position.
 *
 * An alarm fires an [Intent] at [receiverClass] when its notification is due. The receiver is a
 * parameter so that this class, which belongs to the model, does not depend on the screens that
 * show the notification.
 *
 * @param context any context; the application context is kept.
 * @param receiverClass the receiver that shows the notification when the alarm goes off.
 */
class SessionNotificationAlarms(
    context: Context,
    private val receiverClass: Class<out BroadcastReceiver>,
) {
  private val context: Context = context.applicationContext
  private val alarmManager = this.context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

  /**
   * Sets one alarm, which goes off when [payload]'s notification is due.
   *
   * [position] is the notification's place in its event's list, counted from 0. The event ID and
   * the position together name the alarm: setting the same pair again replaces that alarm.
   *
   * The alarm is exact and also goes off in Doze, the deep sleep of an idle phone. On Android 11
   * and lower, however, Doze lets an app's alarms through at most once every 9 minutes, so a
   * reminder due sooner after the previous one, such as the end of a 5-minute break, can be late.
   *
   * Android 12 and 12L let the user revoke the permission to set exact alarms, and then refuse them
   * with a [SecurityException]; the alarm is set inexactly instead, since a late reminder is better
   * than none and a save must never crash because of it.
   */
  fun schedule(payload: SessionNotificationPayload, position: Int) {
    val pendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            payload.writeTo(Intent(context, receiverClass), position),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val triggerAtMillis = payload.notification.at.toEpochMilli()
    try {
      alarmManager.setExactAndAllowWhileIdle(
          AlarmManager.RTC_WAKEUP,
          triggerAtMillis,
          pendingIntent,
      )
    } catch (_: SecurityException) {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
  }

  /**
   * Cancels the one alarm that [schedule] named with [eventId] and [position]; does nothing if
   * there is none. To cancel all alarms of an event, call this for each of its positions.
   */
  fun cancel(eventId: String, position: Int) {
    val intent =
        SessionNotificationPayload.identify(Intent(context, receiverClass), eventId, position)
    // FLAG_NO_CREATE returns null when there is no such alarm, so nothing is created to cancel it.
    val pendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()
  }

  companion object {
    /**
     * The ID of the notification slot of an event. Together with the event ID as tag, it makes one
     * slot per event: a new notification of an event replaces the one it shows.
     */
    const val NOTIFICATION_ID = 0

    /** The request code of every alarm; alarms are told apart by the data of their intent. */
    private const val REQUEST_CODE = 0
  }
}
