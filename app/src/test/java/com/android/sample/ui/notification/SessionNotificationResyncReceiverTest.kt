// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationRefreshAlarm
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests which broadcasts make the receiver resync the session notifications. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationResyncReceiverTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val scheduler = FakeSessionNotificationScheduler()
  private val receiver = SessionNotificationResyncReceiver()

  /** Runs the resync inside onReceive, with nobody signed in and in-memory repositories. */
  @Before
  fun setUp() {
    SessionNotificationResyncReceiver.dispatcher = Dispatchers.Unconfined
    AuthRepositoryProvider.setRepository(TestAuthRepository())
    EventsRepositoryProvider.setRepository(InMemoryEventsRepository())
    PreferencesRepositoryProvider.setRepository(NoPreferences())
    SessionNotificationSchedulerProvider.setScheduler(scheduler)
  }

  /** Puts the dispatcher and the shared repositories back, so no test leaks into another. */
  @After
  fun tearDown() {
    SessionNotificationResyncReceiver.dispatcher = Dispatchers.IO
    AuthRepositoryProvider.setRepository(null)
    EventsRepositoryProvider.setRepository(null)
    PreferencesRepositoryProvider.setRepository(null)
    SessionNotificationSchedulerProvider.setScheduler(null)
  }

  /** Each handled action runs a resync, which cancels everything as nobody is signed in. */
  @Test
  fun eachHandledActionRunsTheResync() {
    val actions =
        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            SessionNotificationRefreshAlarm.ACTION_REFRESH,
        )

    actions.forEach { receiver.onReceive(context, Intent(it)) }

    assertEquals(actions.size, scheduler.cancelAllCount)
  }

  /** Any other action is ignored. */
  @Test
  fun otherActionsAreIgnored() {
    receiver.onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))

    assertEquals(0, scheduler.cancelAllCount)
  }

  /** A preferences repository without any stored preferences. */
  private class NoPreferences : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(null)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }
}
