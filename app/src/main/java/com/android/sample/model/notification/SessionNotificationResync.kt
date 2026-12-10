// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.util.Log
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import java.time.Clock
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Rebuilds the scheduled notifications from the signed-in user's stored events.
 *
 * @param auth who is signed in.
 * @param events where the user's events are read.
 * @param preferences where the user's break preferences are read.
 * @param notificationScheduler the scheduler to rebuild; null uses the one of
 *   [SessionNotificationSchedulerProvider] at each call.
 * @param clock the clock deciding which events are read.
 */
class SessionNotificationResync(
    private val auth: AuthRepository,
    private val events: EventsRepository = EventsRepositoryProvider.getRepository(),
    private val preferences: PreferencesRepository = PreferencesRepositoryProvider.getRepository(),
    private val notificationScheduler: SessionNotificationScheduler? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
  /**
   * Replaces the scheduled notifications with those of the user's events within
   * [SessionNotificationScheduler.HORIZON], or cancels them all when nobody is signed in.
   *
   * When the events cannot be read, or the reads outlast [TIMEOUT_MILLIS], the notifications
   * already scheduled are kept and the next resync comes after
   * [SessionNotificationScheduler.RETRY_INTERVAL] instead of
   * [SessionNotificationScheduler.REFRESH_INTERVAL]. Missing or unreadable preferences fall back to
   * the defaults. Only cancellation is thrown.
   */
  suspend fun resync() {
    try {
      lock.withLock {
        withTimeoutOrNull(TIMEOUT_MILLIS.milliseconds) { rebuild() }
            ?: Log.w(TAG, "The resync timed out; the scheduled notifications are kept")
      }
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Log.w(TAG, "Could not resync the session notifications", exception)
    }
  }

  /** Reads the user's events and preferences and hands them to the scheduler. */
  private suspend fun rebuild() {
    val scheduler = notificationScheduler ?: SessionNotificationSchedulerProvider.getScheduler()
    val userId = auth.currentUserId
    if (userId == null) {
      scheduler.cancelAll()
      return
    }
    // Asked before reading, so that a failed or timed-out read leaves a retry soon: after a reboot
    // no alarm is left to keep.
    scheduler.scheduleRefresh(SessionNotificationScheduler.RETRY_INTERVAL)
    val now = clock.instant()
    val until = now.plus(SessionNotificationScheduler.HORIZON).plus(READ_MARGIN)
    val stored =
        events.observeEvents(userId, now, until).first().getOrElse { error ->
          Log.w(TAG, "Could not read the events; the scheduled notifications are kept", error)
          return
        }
    val userPreferences =
        preferences.getPreferences(userId).getOrNull() ?: UserPreferences(userId = userId)
    scheduler.rescheduleAll(stored, userPreferences)
    scheduler.scheduleRefresh(SessionNotificationScheduler.REFRESH_INTERVAL)
  }

  private companion object {
    const val TAG = "SessionNotifications"

    /** How far past the horizon events are read: their start reminder can fall within it. */
    val READ_MARGIN: Duration = Duration.ofHours(1)

    /** How long a resync may wait for its reads, below the receiver's 8 seconds. */
    const val TIMEOUT_MILLIS = 5_000L

    /** Shared by every instance, so that two resyncs never interleave. */
    val lock = Mutex()
  }
}
