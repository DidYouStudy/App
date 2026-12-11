// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.sample.model.notification.SessionNotificationChannel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Tests what the app knows about the device's notification permission, before Android 13 (SDK 32)
 * and from it (the default level of `robolectric.properties`, SDK 34, which behaves as 33 here).
 */
@RunWith(RobolectricTestRunner::class)
class NotificationPermissionTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  private val permission = NotificationPermission(context)

  /** Grants or refuses the notification permission, as the user does in the system dialog. */
  private fun setPermissionGranted(granted: Boolean) {
    if (granted) {
      shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  /** Blocks the notifications of the app in the device's settings. */
  private fun blockInSettings() {
    shadowOf(notificationManager).setNotificationsEnabled(false)
  }

  /** Creates the session reminders channel with [importance], as the user may later change it. */
  private fun createChannel(importance: Int) {
    notificationManager.createNotificationChannel(
        NotificationChannel(SessionNotificationChannel.ID, "Session reminders", importance)
    )
  }

  // ---------------------------------------------------------------------------
  // Before Android 13: no permission, only the device's setting
  // ---------------------------------------------------------------------------

  /** Without a permission to ask for, notifications are allowed by default. */
  @Test
  @Config(sdk = [32])
  fun isAllowedOnAndroid12WithoutAnyPermission() {
    setPermissionGranted(false)

    assertTrue(permission.isAllowed())
  }

  /** Blocking the app in the device's settings turns its notifications off. */
  @Test
  @Config(sdk = [32])
  fun isNotAllowedOnAndroid12WhenBlockedInSettings() {
    blockInSettings()

    assertFalse(permission.isAllowed())
  }

  /** There is no system dialog to show before Android 13. */
  @Test
  @Config(sdk = [32])
  fun cannotAskTheSystemOnAndroid12() {
    setPermissionGranted(false)

    assertFalse(permission.canAskSystem())
  }

  // ---------------------------------------------------------------------------
  // Android 13 and later: the runtime permission
  // ---------------------------------------------------------------------------

  /** Notifications are off until the user grants the permission. */
  @Test
  fun isNotAllowedOnAndroid13WithoutThePermission() {
    setPermissionGranted(false)

    assertFalse(permission.isAllowed())
  }

  /** With the permission granted and nothing blocked, notifications are allowed. */
  @Test
  fun isAllowedOnAndroid13WithThePermission() {
    setPermissionGranted(true)

    assertTrue(permission.isAllowed())
  }

  /** The permission does not help if the user then blocked the app in the device's settings. */
  @Test
  fun isNotAllowedOnAndroid13WhenGrantedButBlockedInSettings() {
    setPermissionGranted(true)
    blockInSettings()

    assertFalse(permission.isAllowed())
  }

  // ---------------------------------------------------------------------------
  // The reminders channel, which the user can turn off on its own
  // ---------------------------------------------------------------------------

  /** A channel turned off drops the reminders, although the app's notifications are allowed. */
  @Test
  fun isNotAllowedWhenTheChannelIsTurnedOff() {
    setPermissionGranted(true)
    createChannel(NotificationManager.IMPORTANCE_NONE)

    assertTrue(permission.isChannelBlocked())
    assertTrue(permission.isAppAllowed())
    assertFalse(permission.isAllowed())
  }

  /** The channel rule does not depend on the permission: it holds before Android 13 too. */
  @Test
  @Config(sdk = [32])
  fun isNotAllowedOnAndroid12WhenTheChannelIsTurnedOff() {
    createChannel(NotificationManager.IMPORTANCE_NONE)

    assertFalse(permission.isAllowed())
  }

  /** A channel the user made silent, or left as it was created, still shows the reminders. */
  @Test
  fun isAllowedWhenTheChannelIsOnEvenIfSilent() {
    setPermissionGranted(true)
    createChannel(NotificationManager.IMPORTANCE_LOW)

    assertFalse(permission.isChannelBlocked())
    assertTrue(permission.isAllowed())
  }

  /** The channel is created on the first start; until then it cannot be a reason to block. */
  @Test
  fun isChannelNotBlockedWhenItDoesNotExistYet() {
    assertFalse(permission.isChannelBlocked())
  }

  /** The dialog can be shown when the permission is missing and the app has never asked. */
  @Test
  fun canAskTheSystemOnAndroid13WhenNeverAsked() {
    setPermissionGranted(false)

    assertTrue(permission.canAskSystem())
  }

  /**
   * After the app showed the dialog without a grant, the system may not show it again. A new
   * helper, as after a restart, still knows it.
   */
  @Test
  fun cannotAskTheSystemAgainOnceAsked() {
    setPermissionGranted(false)

    permission.markAsked()

    assertFalse(permission.canAskSystem())
    assertFalse(NotificationPermission(context).canAskSystem())
  }

  /** There is nothing to ask when the permission is already granted. */
  @Test
  fun cannotAskTheSystemWhenGranted() {
    setPermissionGranted(true)

    assertFalse(permission.canAskSystem())
  }

  // ---------------------------------------------------------------------------
  // The offer after a save
  // ---------------------------------------------------------------------------

  /** The offer is made when the system can ask and it has not been made before. */
  @Test
  fun shouldOfferWhenTheSystemCanAskAndNotOfferedYet() {
    setPermissionGranted(false)

    assertTrue(permission.shouldOffer())
  }

  /** After the offer, "Not now" included, it is not made again, yet the system can still ask. */
  @Test
  fun shouldNotOfferAgainButCanStillAskTheSystem() {
    setPermissionGranted(false)

    permission.markOffered()

    assertFalse(NotificationPermission(context).shouldOffer())
    assertTrue(permission.canAskSystem())
  }

  /** Reminders already allowed, for example from the settings switch, need no offer. */
  @Test
  fun shouldNotOfferWhenAlreadyGranted() {
    setPermissionGranted(true)

    assertFalse(permission.shouldOffer())
  }

  /**
   * Once the system dialog was shown, for example from the settings switch, and refused, the offer
   * could not lead to it, so it is not made.
   */
  @Test
  fun shouldNotOfferWhenTheSystemAlreadyAsked() {
    setPermissionGranted(false)

    permission.markAsked()

    assertFalse(permission.shouldOffer())
  }

  /** Where the system cannot ask (Android 12 here), there is nothing to offer. */
  @Test
  @Config(sdk = [32])
  fun shouldNotOfferOnAndroid12() {
    assertFalse(permission.shouldOffer())
  }
}
