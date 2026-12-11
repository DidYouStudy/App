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
import org.robolectric.annotation.Config

/**
 * Tests that starting the process installs the alarm scheduler without any activity, which is what
 * a boot receiver that sets the alarms again relies on.
 *
 * The other Robolectric tests run with a plain Application (see `robolectric.properties`), so that
 * they do not share the real scheduler; this one opts back in to the app's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = DidYouStudyApplication::class)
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
   * The startup of [DidYouStudyApplication], with no activity created, makes the provider return
   * the alarm scheduler instead of the no-op one.
   *
   * It does not check that the manifest names this class: @Config chooses the Application here, and
   * Robolectric reports that choice in `applicationInfo` too.
   */
  @Test
  fun startupInstallsTheAlarmScheduler() {
    val application = ApplicationProvider.getApplicationContext<Application>()

    // Run the startup again on a clean provider, as the system does in a fresh process.
    application.onCreate()

    assertTrue(
        SessionNotificationSchedulerProvider.getScheduler() is AlarmSessionNotificationScheduler
    )
  }
}
