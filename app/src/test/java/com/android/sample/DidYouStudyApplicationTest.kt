// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.AlarmSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests that starting the process installs the alarm scheduler without any activity, which is what
 * a boot receiver that sets the alarms again relies on.
 */
@RunWith(RobolectricTestRunner::class)
class DidYouStudyApplicationTest {
  /** Forgets what the Application already installed at startup, and uses in-memory settings. */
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

  /**
   * The manifest declares [DidYouStudyApplication], and its startup, with no activity created,
   * makes the provider return the alarm scheduler instead of the no-op one.
   */
  @Test
  fun startupInstallsTheAlarmScheduler() {
    // Fails if the manifest does not name DidYouStudyApplication as the app's Application.
    val application = ApplicationProvider.getApplicationContext<Application>()
    assertTrue(application is DidYouStudyApplication)

    // Run the startup again on a clean provider, as the system does in a fresh process.
    application.onCreate()

    assertTrue(
        SessionNotificationSchedulerProvider.getScheduler() is AlarmSessionNotificationScheduler
    )
  }
}
