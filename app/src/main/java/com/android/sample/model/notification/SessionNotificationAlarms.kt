// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Sets and cancels the one alarm of each event, with the Android alarm service.
 *
 * The alarm fires an [Intent] at [receiverClass] when [SessionNotificationPayload.next] is due. The
 * receiver is a parameter so that this class, which belongs to the model, does not depend on the
 * screens that show the notification.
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
   * Sets the alarm of [payload]'s event for the time of [SessionNotificationPayload.next],
   * replacing the alarm the event already had.
   *
   * The alarm is exact and also goes off in Doze, the deep sleep of an idle phone. On Android 11
   * and lower, however, Doze lets an app's alarms through at most once every 9 minutes, so a
   * reminder due sooner after the previous one, such as the end of a 5-minute break, can be late.
   *
   * Android 12 and 12L let the user revoke the permission to set exact alarms, and then refuse them
   * with a [SecurityException]; the alarm is set inexactly instead, since a late reminder is better
   * than none and a save must never crash because of it.
   */
  fun set(payload: SessionNotificationPayload) {
    val pendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            payload.writeTo(Intent(context, receiverClass)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val triggerAtMillis = payload.next.at.toEpochMilli()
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

  /** Cancels the alarm of the event with ID [eventId]; does nothing if it has none. */
  fun cancel(eventId: String) {
    val intent = SessionNotificationPayload.identify(Intent(context, receiverClass), eventId)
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

    /** The request code of every alarm; events are told apart by the data of their intent. */
    private const val REQUEST_CODE = 0
  }
}
