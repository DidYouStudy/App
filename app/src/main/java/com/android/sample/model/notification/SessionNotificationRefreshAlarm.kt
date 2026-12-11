// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant

/**
 * Sets and cancels the single alarm that asks for a resync of the session notifications, with the
 * Android alarm service.
 *
 * The alarm is inexact and fires an [Intent] with [ACTION_REFRESH] at [receiverClass]. Setting it
 * again replaces the previous one.
 *
 * @param context any context; the application context is kept.
 * @param receiverClass the receiver that resyncs the notifications when the alarm goes off.
 */
class SessionNotificationRefreshAlarm(
    context: Context,
    private val receiverClass: Class<out BroadcastReceiver>,
) {
  private val context: Context = context.applicationContext
  private val alarmManager = this.context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

  /** Sets the refresh alarm to go off around [at], replacing the one set before. */
  fun set(at: Instant) {
    val pendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    alarmManager.set(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pendingIntent)
  }

  /** Cancels the refresh alarm; does nothing if there is none. */
  fun cancel() {
    // FLAG_NO_CREATE returns null when there is no such alarm, so nothing is created to cancel it.
    val pendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent(),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()
  }

  /** Builds the intent the refresh alarm fires. */
  private fun intent() = Intent(context, receiverClass).setAction(ACTION_REFRESH)

  companion object {
    /** The action of the intent fired by the refresh alarm. */
    const val ACTION_REFRESH = "com.android.sample.action.REFRESH_SESSION_NOTIFICATIONS"

    /** The request code of the refresh alarm. */
    private const val REQUEST_CODE = 0
  }
}
