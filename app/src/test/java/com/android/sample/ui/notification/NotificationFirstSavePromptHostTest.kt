// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.notification.EventSavedSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** UI tests of the dialogs of the prompt that offers the session reminders. */
@RunWith(AndroidJUnit4::class)
class NotificationFirstSavePromptHostTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private var systemDialogsShown = 0
  private var channelSettingsOpened = 0

  /** Returns a prompt state that shows [dialog] and counts what its buttons trigger. */
  private fun promptShowing(dialog: FirstSavePromptDialog?) =
      NotificationFirstSavePromptState(
          permission = NotificationPermission(application),
          signal = EventSavedSignal(),
          dialogState = mutableStateOf(dialog),
          requestPermission = { systemDialogsShown++ },
          openChannelSettings = { channelSettingsOpened++ },
      )

  /** Creates the signal, as a ViewModel does after a save, and lets the prompt react. */
  private fun save(signal: EventSavedSignal) {
    composeTestRule.runOnUiThread { signal.create() }
    composeTestRule.waitForIdle()
  }

  /**
   * Answers the system's permission dialog that the prompt showed, as the user does: [granted] or
   * refused.
   */
  private fun answerSystemDialog(granted: Boolean) {
    val request = shadowOf(composeTestRule.activity).lastRequestedPermission
    val result =
        if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    if (granted) shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onRequestPermissionsResult(
          request.requestCode,
          request.requestedPermissions,
          intArrayOf(result),
      )
    }
    composeTestRule.waitForIdle()
  }

  /** Returns the actions of the activities the app started, among them the system's own. */
  private fun startedActions(): List<String?> = generateSequence {
    shadowOf(composeTestRule.activity).nextStartedActivity
  }
      .map { it.action }
      .toList()

  /** Without a dialog to show, nothing is drawn. */
  @Test
  fun noDialogShowsNothing() {
    composeTestRule.setContent { NotificationFirstSavePromptHost(promptShowing(null)) }

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertDoesNotExist()
  }

  /** The offer's confirm button leads to the system's permission dialog. */
  @Test
  fun confirmingTheOfferShowsTheSystemDialog() {
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(promptShowing(FirstSavePromptDialog.ASK))
    }
    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertIsDisplayed()

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()

    assertEquals(1, systemDialogsShown)
  }

  /** The offer's dismiss button closes it without showing the system's dialog. */
  @Test
  fun dismissingTheOfferClosesItWithoutAskingTheSystem() {
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(promptShowing(FirstSavePromptDialog.ASK))
    }

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DISMISS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertDoesNotExist()
    assertEquals(0, systemDialogsShown)
  }

  /** The "configure" dialog's confirm button opens the reminders' page in Android's settings. */
  @Test
  fun confirmingTheConfigureDialogOpensTheSettings() {
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(promptShowing(FirstSavePromptDialog.CONFIGURE))
    }

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()

    assertEquals(1, channelSettingsOpened)
  }

  /** The "configure" dialog's dismiss button closes it without opening Android's settings. */
  @Test
  fun dismissingTheConfigureDialogClosesItWithoutOpeningTheSettings() {
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(promptShowing(FirstSavePromptDialog.CONFIGURE))
    }

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DISMISS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertDoesNotExist()
    assertEquals(0, channelSettingsOpened)
  }

  /**
   * The whole flow with the real permission launcher: a save shows the offer, "Continue" asks the
   * system for the notification permission, allowing it shows the "configure" dialog, and
   * "Configure" opens the page of the reminders channel in Android's settings.
   */
  @Test
  fun allowingTheSystemDialogLeadsToTheReminderSettings() {
    val signal = EventSavedSignal()
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(rememberNotificationFirstSavePrompt(signal))
    }
    save(signal)
    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()
    assertEquals(
        listOf(Manifest.permission.POST_NOTIFICATIONS),
        shadowOf(composeTestRule.activity).lastRequestedPermission.requestedPermissions.toList(),
    )

    answerSystemDialog(granted = true)

    composeTestRule
        .onNodeWithText(application.getString(R.string.notification_prompt_configure_title))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()
    assertTrue(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS in startedActions())
  }

  /** Refusing the system's dialog ends the prompt: no "configure" dialog follows. */
  @Test
  fun refusingTheSystemDialogEndsThePrompt() {
    val signal = EventSavedSignal()
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(rememberNotificationFirstSavePrompt(signal))
    }
    save(signal)
    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()

    answerSystemDialog(granted = false)

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertDoesNotExist()
    assertFalse(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS in startedActions())
  }

  /** The dialog shown survives the activity being recreated, as on rotation. */
  @Test
  fun theDialogSurvivesRecreation() {
    val signal = EventSavedSignal()
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent {
      NotificationFirstSavePromptHost(rememberNotificationFirstSavePrompt(signal))
    }
    save(signal)
    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertIsDisplayed()

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.DIALOG).assertIsDisplayed()
  }
}
