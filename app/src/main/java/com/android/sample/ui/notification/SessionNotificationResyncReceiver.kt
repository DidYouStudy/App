// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.notification.SessionNotificationRefreshAlarm
import com.android.sample.model.notification.SessionNotificationResync
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Resyncs the session notifications when the system may have dropped their alarms (reboot, app
 * update), when exact alarms are allowed again, and when the refresh alarm goes off.
 *
 * The system starts the app's process for it if needed. It never throws.
 */
class SessionNotificationResyncReceiver : BroadcastReceiver() {
  /** Runs a resync in the background for a handled action; other intents are ignored. */
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action !in HANDLED_ACTIONS) return
    val appContext = context.applicationContext
    // Null when onReceive is called directly rather than by the system.
    val pendingResult: PendingResult? = goAsync()
    CoroutineScope(dispatcher).launch {
      try {
        withTimeoutOrNull(TIMEOUT_MILLIS) {
          SessionNotificationResync(AuthRepositoryProvider.getRepository(appContext)).resync()
        }
      } catch (exception: Exception) {
        Log.w(TAG, "Could not resync the session notifications", exception)
      } finally {
        pendingResult?.finish()
      }
    }
  }

  companion object {
    /** Where the resync runs; tests replace it to run it inside [onReceive]. */
    @VisibleForTesting var dispatcher: CoroutineDispatcher = Dispatchers.IO

    private const val TAG = "SessionNotifications"

    /** How long the resync may take, within the time Android gives a receiver. */
    private const val TIMEOUT_MILLIS = 8_000L

    /** The actions that start a resync. */
    // The exact-alarm action is a string constant from API 31; older devices never send it.
    @SuppressLint("InlinedApi")
    private val HANDLED_ACTIONS =
        setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            SessionNotificationRefreshAlarm.ACTION_REFRESH,
        )
  }
}
