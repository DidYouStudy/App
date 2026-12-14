// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.SessionNotificationChannel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the intents that open Android's notification settings for the app. */
@RunWith(RobolectricTestRunner::class)
class NotificationSettingsIntentsTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()

  /** The app's page is opened for this app's package. */
  @Test
  fun appSettingsOpensThePageOfThisApp() {
    val intent = NotificationSettingsIntents.appNotificationSettings(context)

    assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
  }

  /** The channel's page is opened for this app's package and the session reminders channel. */
  @Test
  fun channelSettingsOpensThePageOfTheSessionRemindersChannel() {
    val intent = NotificationSettingsIntents.channelSettings(context)

    assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    assertEquals(SessionNotificationChannel.ID, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
  }
}
