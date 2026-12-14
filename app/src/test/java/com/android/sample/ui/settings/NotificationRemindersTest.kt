// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.settings

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.ui.notification.NotificationPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Tests what the "Session reminders" switch does when it is tapped, without any screen. */
@RunWith(RobolectricTestRunner::class)
class NotificationRemindersTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  private val permission = NotificationPermission(context)

  private var systemDialogsShown = 0
  private var settingsOpened = 0
  private var channelSettingsOpened = 0

  private val reminders =
      NotificationReminders(
          permission = permission,
          allowedState = mutableStateOf(false),
          appAllowedState = mutableStateOf(false),
          dialogState = mutableStateOf<ReminderDialog?>(null),
          requestPermission = { systemDialogsShown++ },
          openNotificationSettings = { settingsOpened++ },
          openChannelSettings = { channelSettingsOpened++ },
      )

  /** Switches the "Session reminders" category off in Android's settings. */
  private fun switchChannelOff() {
    notificationManager.createNotificationChannel(
        NotificationChannel(
            SessionNotificationChannel.ID,
            "Session reminders",
            NotificationManager.IMPORTANCE_NONE,
        )
    )
  }

  /** While the system can still ask, turning on shows its dialog and no dialog of the app. */
  @Test
  fun turningOnAsksTheSystemWhenItCanStillAsk() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    reminders.onSwitchChange(true)

    assertEquals(1, systemDialogsShown)
    assertNull(reminders.dialog)
    assertFalse(permission.canAskSystem())
  }

  /** After the system dialog was shown without a grant, turning on leads to Android's settings. */
  @Test
  fun turningOnOpensTheSettingsDialogWhenTheSystemCannotAsk() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    permission.markAsked()

    reminders.onSwitchChange(true)

    assertEquals(ReminderDialog.OPEN_SETTINGS, reminders.dialog)
    assertEquals(0, systemDialogsShown)
  }

  /** Before Android 13 there is no system dialog: a blocked app is unblocked in the settings. */
  @Test
  @Config(sdk = [32])
  fun turningOnOpensTheSettingsDialogOnAndroid12() {
    shadowOf(notificationManager).setNotificationsEnabled(false)

    reminders.onSwitchChange(true)

    assertEquals(ReminderDialog.OPEN_SETTINGS, reminders.dialog)
    assertEquals(0, systemDialogsShown)
  }

  /** Notifications are allowed but the category is off: the dialog leads to its own page. */
  @Test
  fun turningOnOpensTheCategoryDialogWhenOnlyTheCategoryIsOff() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    switchChannelOff()

    reminders.onSwitchChange(true)

    assertEquals(ReminderDialog.CHANNEL_OFF, reminders.dialog)
    assertEquals(0, systemDialogsShown)
  }

  /** With only the category off, the reminders are off but the app's notifications are allowed. */
  @Test
  fun refreshTellsTheCategoryOffFromTheAppBlocked() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    switchChannelOff()

    reminders.refresh()

    assertFalse(reminders.allowed)
    assertTrue(reminders.appAllowed)
  }

  /** With the app's notifications blocked, neither the reminders nor the app are allowed. */
  @Test
  fun refreshReadsBothAsOffWhenTheAppIsBlocked() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    reminders.refresh()

    assertFalse(reminders.allowed)
    assertFalse(reminders.appAllowed)
  }

  /** Confirming the category dialog opens the category page, not the app's page. */
  @Test
  fun confirmingTheCategoryDialogOpensTheCategoryPage() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    switchChannelOff()
    reminders.onSwitchChange(true)

    reminders.confirmDialog()

    assertNull(reminders.dialog)
    assertEquals(1, channelSettingsOpened)
    assertEquals(0, settingsOpened)
  }

  /** The app cannot revoke the permission, so turning off leads to Android's settings. */
  @Test
  fun turningOffOpensTheTurnOffDialog() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    reminders.onSwitchChange(false)

    assertEquals(ReminderDialog.TURN_OFF, reminders.dialog)
    assertEquals(0, systemDialogsShown)
  }

  /** Confirming a dialog opens the app's notification page and closes the dialog. */
  @Test
  fun confirmingClosesTheDialogAndOpensTheSettings() {
    reminders.onSwitchChange(false)

    reminders.confirmDialog()

    assertNull(reminders.dialog)
    assertEquals(1, settingsOpened)
    assertEquals(0, channelSettingsOpened)
  }

  /** Dismissing a dialog closes it and leaves Android's settings alone. */
  @Test
  fun dismissingClosesTheDialogWithoutOpeningTheSettings() {
    reminders.onSwitchChange(false)

    reminders.dismissDialog()

    assertNull(reminders.dialog)
    assertEquals(0, settingsOpened)
  }
}
