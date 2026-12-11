// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.content.Context
import com.android.sample.model.notification.AlarmSessionNotificationScheduler
import com.android.sample.model.notification.NoOpSessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.settings.AppSettingsRepositoryProvider

/** Sets up the session notifications when the app starts. */
object SessionNotificationInstaller {
  /**
   * Creates the notification channel and installs the alarm-based scheduler the ViewModels reach
   * through [SessionNotificationSchedulerProvider].
   *
   * Calling it again is harmless: the channel is created once, and a scheduler is installed only
   * while there is none. A scheduler installed by someone else, such as a test, is kept.
   */
  @Synchronized
  fun install(context: Context) {
    val appContext = context.applicationContext
    SessionNotificationChannel.create(appContext)
    if (SessionNotificationSchedulerProvider.getScheduler() !== NoOpSessionNotificationScheduler) {
      return
    }
    SessionNotificationSchedulerProvider.setScheduler(
        AlarmSessionNotificationScheduler(
            appContext,
            AppSettingsRepositoryProvider.getRepository(appContext),
            SessionNotificationReceiver::class.java,
            SessionNotificationResyncReceiver::class.java,
        )
    )
  }
}
