// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Tests what the app knows about the device's notification permission, before Android 13 (SDK 32)
 * and from it (SDK 33 and later).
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
  @Config(sdk = [33])
  fun isNotAllowedOnAndroid13WithoutThePermission() {
    setPermissionGranted(false)

    assertFalse(permission.isAllowed())
  }

  /** With the permission granted and nothing blocked, notifications are allowed. */
  @Test
  @Config(sdk = [33])
  fun isAllowedOnAndroid13WithThePermission() {
    setPermissionGranted(true)

    assertTrue(permission.isAllowed())
  }

  /** The permission does not help if the user then blocked the app in the device's settings. */
  @Test
  @Config(sdk = [33])
  fun isNotAllowedOnAndroid13WhenGrantedButBlockedInSettings() {
    setPermissionGranted(true)
    blockInSettings()

    assertFalse(permission.isAllowed())
  }

  /** The dialog can be shown when the permission is missing and the app has never asked. */
  @Test
  @Config(sdk = [33])
  fun canAskTheSystemOnAndroid13WhenNeverAsked() {
    setPermissionGranted(false)

    assertTrue(permission.canAskSystem())
  }

  /**
   * After the app showed the dialog without a grant, the system may not show it again. A new
   * helper, as after a restart, still knows it.
   */
  @Test
  @Config(sdk = [33])
  fun cannotAskTheSystemAgainOnceAsked() {
    setPermissionGranted(false)

    permission.markAsked()

    assertFalse(permission.canAskSystem())
    assertFalse(NotificationPermission(context).canAskSystem())
  }

  /** There is nothing to ask when the permission is already granted. */
  @Test
  @Config(sdk = [33])
  fun cannotAskTheSystemWhenGranted() {
    setPermissionGranted(true)

    assertFalse(permission.canAskSystem())
  }
}
