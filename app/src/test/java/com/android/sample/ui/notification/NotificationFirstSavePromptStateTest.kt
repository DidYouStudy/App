// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.EventSavedSignal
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

  private val prompt =
      NotificationFirstSavePromptState(
          permission = permission,
          signal = signal,
          dialogState = mutableStateOf<FirstSavePromptDialog?>(null),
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
    prompt.onSaved(suppressed = false)

    assertEquals(FirstSavePromptDialog.ASK, prompt.dialog)
    assertFalse(signal.pending.value)
  }

  /** Once offered, a later save shows nothing, even if the offer was dismissed. */
  @Test
  @Config(sdk = [33])
  fun laterSaveShowsNothing() {
    prompt.onSaved(suppressed = false)
    prompt.onNotNow()
    signal.create()

    prompt.onSaved(suppressed = false)

    assertNull(prompt.dialog)
    assertFalse(signal.pending.value)
  }

  /** During onboarding nothing is shown, and the offer is kept for a later save. */
  @Test
  @Config(sdk = [33])
  fun suppressedSaveShowsNothingAndKeepsTheOffer() {
    prompt.onSaved(suppressed = true)

    assertNull(prompt.dialog)
    assertFalse(signal.pending.value)
    assertTrue(permission.shouldOffer())
  }

  /** Before Android 13 the system has no question to ask, so there is nothing to offer. */
  @Test
  @Config(sdk = [32])
  fun saveOnAndroid12ShowsNothing() {
    prompt.onSaved(suppressed = false)

    assertNull(prompt.dialog)
  }

  /** "Continue" closes the offer and shows the system's dialog, which it counts as asked. */
  @Test
  @Config(sdk = [33])
  fun continueShowsTheSystemDialog() {
    prompt.onSaved(suppressed = false)

    prompt.onContinue()

    assertNull(prompt.dialog)
    assertEquals(1, systemDialogsShown)
    assertFalse(permission.canAskSystem())
  }

  /** "Not now" closes the offer without using up the system's dialog, left to the switch. */
  @Test
  @Config(sdk = [33])
  fun notNowKeepsTheSystemDialogAvailable() {
    prompt.onSaved(suppressed = false)

    prompt.onNotNow()

    assertNull(prompt.dialog)
    assertEquals(0, systemDialogsShown)
    assertTrue(permission.canAskSystem())
  }

  /** Allowing leads to the "configure" dialog; refusing ends the prompt. */
  @Test
  @Config(sdk = [33])
  fun theAnswerDecidesWhetherToConfigure() {
    prompt.onPermissionAnswer(granted = true)
    assertEquals(FirstSavePromptDialog.CONFIGURE, prompt.dialog)

    prompt.onPermissionAnswer(granted = false)
    assertNull(prompt.dialog)
  }

  /** "Configure" closes the dialog and opens the reminders' page in Android's settings. */
  @Test
  @Config(sdk = [33])
  fun configureOpensTheChannelSettings() {
    prompt.onPermissionAnswer(granted = true)

    prompt.onConfigure()

    assertNull(prompt.dialog)
    assertEquals(1, channelSettingsOpened)
  }

  /** "Close" ends the prompt without opening Android's settings. */
  @Test
  @Config(sdk = [33])
  fun closeDoesNotOpenTheSettings() {
    prompt.onPermissionAnswer(granted = true)

    prompt.onClose()

    assertNull(prompt.dialog)
    assertEquals(0, channelSettingsOpened)
  }
}
