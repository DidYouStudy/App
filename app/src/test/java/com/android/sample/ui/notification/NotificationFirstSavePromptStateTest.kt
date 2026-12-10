// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.NotificationPermissionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Tests what the prompt that offers the session reminders does, without any screen. */
@RunWith(RobolectricTestRunner::class)
class NotificationFirstSavePromptStateTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val permission = NotificationPermission(context)
  private val signal = EventSavedSignal()

  private var systemDialogsShown = 0
  private var channelSettingsOpened = 0

  /** The dialog shown; tests set it to start from a dialog that the user would have reached. */
  private val dialogState = mutableStateOf<FirstSavePromptDialog?>(null)

  private val prompt =
      NotificationFirstSavePromptState(
          permission = permission,
          signal = signal,
          dialogState = dialogState,
          requestPermission = { systemDialogsShown++ },
          openChannelSettings = { channelSettingsOpened++ },
      )

  /** A save is waiting, and the notification permission was never granted. */
  @Before
  fun setUp() {
    shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    signal.create()
  }

  /** The first save, when the system can ask, shows the offer and uses up the signal. */
  @Test
  @Config(sdk = [33])
  fun firstSaveShowsTheOffer() {
    prompt.onSaved()

    assertEquals(FirstSavePromptDialog.ASK, prompt.dialog)
    assertFalse(signal.pending.value)
  }

  /** Once offered, a later save shows nothing, even if the offer was dismissed. */
  @Test
  @Config(sdk = [33])
  fun laterSaveShowsNothing() {
    prompt.onSaved()
    prompt.onNotNow()
    signal.create()

    prompt.onSaved()

    assertNull(prompt.dialog)
    assertFalse(signal.pending.value)
  }

  /** Before Android 13 the system has no question to ask, so there is nothing to offer. */
  @Test
  @Config(sdk = [32])
  fun saveOnAndroid12ShowsNothing() {
    prompt.onSaved()

    assertNull(prompt.dialog)
    assertFalse(signal.pending.value)
    assertFalse(NotificationPermissionStore(context).hasOffered())
  }

  /** "Continue" closes the offer and shows the system's dialog, which it counts as asked. */
  @Test
  @Config(sdk = [33])
  fun continueShowsTheSystemDialog() {
    prompt.onSaved()

    prompt.onContinue()

    assertNull(prompt.dialog)
    assertEquals(1, systemDialogsShown)
    assertFalse(permission.canAskSystem())
  }

  /** "Not now" closes the offer without using up the system's dialog, left to the switch. */
  @Test
  @Config(sdk = [33])
  fun notNowKeepsTheSystemDialogAvailable() {
    prompt.onSaved()

    prompt.onNotNow()

    assertNull(prompt.dialog)
    assertEquals(0, systemDialogsShown)
    assertTrue(permission.canAskSystem())
  }

  /** Allowing leads to the "configure" dialog; refusing ends the prompt. */
  @Test
  fun theAnswerDecidesWhetherToConfigure() {
    assertEquals(FirstSavePromptDialog.CONFIGURE, dialogAfterAnswer(granted = true))
    assertNull(dialogAfterAnswer(granted = false))
  }

  /** "Configure" closes the dialog and opens the reminders' page in Android's settings. */
  @Test
  @Config(sdk = [33])
  fun configureOpensTheChannelSettings() {
    dialogState.value = FirstSavePromptDialog.CONFIGURE

    prompt.onConfigure()

    assertNull(prompt.dialog)
    assertEquals(1, channelSettingsOpened)
  }

  /** "Close" ends the prompt without opening Android's settings. */
  @Test
  @Config(sdk = [33])
  fun closeDoesNotOpenTheSettings() {
    dialogState.value = FirstSavePromptDialog.CONFIGURE

    prompt.onClose()

    assertNull(prompt.dialog)
    assertEquals(0, channelSettingsOpened)
  }
}
