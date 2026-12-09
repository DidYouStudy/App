// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.sample.model.notification.EventSavedSignal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests of the dialogs of the prompt that offers the session reminders. */
@RunWith(AndroidJUnit4::class)
class NotificationFirstSavePromptHostTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private var systemDialogsShown = 0
  private var channelSettingsOpened = 0

  /** Returns a prompt state that shows [dialog] and counts what its buttons trigger. */
  private fun promptShowing(dialog: FirstSavePromptDialog?) =
      NotificationFirstSavePromptState(
          permission = NotificationPermission(context),
          signal = EventSavedSignal(),
          dialogState = mutableStateOf(dialog),
          requestPermission = { systemDialogsShown++ },
          openChannelSettings = { channelSettingsOpened++ },
      )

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

  /** The "configure" dialog's confirm button opens the reminders' page in Android's settings. */
  @Test
  fun confirmingTheConfigureDialogOpensTheSettings() {
    composeTestRule.setContent {
      NotificationFirstSavePromptHost(promptShowing(FirstSavePromptDialog.CONFIGURE))
    }

    composeTestRule.onNodeWithTag(NotificationFirstSavePromptTestTags.CONFIRM_BUTTON).performClick()

    assertEquals(1, channelSettingsOpened)
  }
}
