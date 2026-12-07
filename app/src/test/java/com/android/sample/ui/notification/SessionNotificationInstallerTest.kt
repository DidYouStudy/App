// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.AlarmSessionNotificationScheduler
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.notification.NoOpSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests what the app sets up for the session notifications when it starts. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationInstallerTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()

  /** Starts each test with no scheduler installed and in-memory settings. */
  @Before
  fun setUp() {
    SessionNotificationSchedulerProvider.setScheduler(null)
    AppSettingsRepositoryProvider.setRepository(InMemoryAppSettingsRepository())
  }

  /** Puts the shared scheduler and settings back, so no test leaks into another. */
  @After
  fun tearDown() {
    SessionNotificationSchedulerProvider.setScheduler(null)
    AppSettingsRepositoryProvider.setRepository(null)
  }

  /** After installation, the ViewModels get the alarm scheduler instead of the no-op one. */
  @Test
  fun installsTheAlarmScheduler() {
    SessionNotificationInstaller.install(context)

    assertTrue(
        SessionNotificationSchedulerProvider.getScheduler() is AlarmSessionNotificationScheduler
    )
  }

  /** The channels exist once the app has started, before any notification is posted. */
  @Test
  fun createsTheChannels() {
    SessionNotificationInstaller.install(context)

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    for (channel in SessionNotificationChannel.entries) {
      assertNotNull(channel.id, manager.getNotificationChannel(channel.id))
    }
  }

  /** Installing twice keeps the scheduler of the first call. */
  @Test
  fun installingTwiceKeepsTheSameScheduler() {
    SessionNotificationInstaller.install(context)
    val first = SessionNotificationSchedulerProvider.getScheduler()

    SessionNotificationInstaller.install(context)

    assertSame(first, SessionNotificationSchedulerProvider.getScheduler())
  }

  /** A scheduler someone else installed, such as a test double, is not replaced. */
  @Test
  fun doesNotReplaceAnInstalledScheduler() {
    val other = FakeSessionNotificationScheduler()
    SessionNotificationSchedulerProvider.setScheduler(other)

    SessionNotificationInstaller.install(context)

    assertSame(other, SessionNotificationSchedulerProvider.getScheduler())
  }

  /** Without installation the ViewModels keep the no-op scheduler. */
  @Test
  fun providerStaysNoOpUntilInstalled() {
    assertSame(
        NoOpSessionNotificationScheduler,
        SessionNotificationSchedulerProvider.getScheduler(),
    )
  }
}
