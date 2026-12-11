// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the flag that remembers whether the system permission dialog has been shown. */
@RunWith(RobolectricTestRunner::class)
class NotificationPermissionStoreTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()

  /** Before the dialog is shown, the app has not asked. */
  @Test
  fun hasNotAskedInitially() {
    assertFalse(NotificationPermissionStore(context).hasAsked())
  }

  /** Once marked, the store reports that the app has asked. */
  @Test
  fun hasAskedAfterMarkAsked() {
    val store = NotificationPermissionStore(context)

    store.markAsked()

    assertTrue(store.hasAsked())
  }

  /** The flag is kept on the device, so a new instance, as after a restart, still sees it. */
  @Test
  fun theFlagSurvivesCreatingANewInstance() {
    NotificationPermissionStore(context).markAsked()

    assertTrue(NotificationPermissionStore(context).hasAsked())
  }

  /** The offer is not made at first; once marked it is kept, even in a new instance. */
  @Test
  fun theOfferIsRememberedOnceMarked() {
    assertFalse(NotificationPermissionStore(context).hasOffered())

    NotificationPermissionStore(context).markOffered()

    assertTrue(NotificationPermissionStore(context).hasOffered())
  }

  /** Marking the offer does not count as having shown the system dialog. */
  @Test
  fun markingTheOfferDoesNotMarkAsked() {
    NotificationPermissionStore(context).markOffered()

    assertFalse(NotificationPermissionStore(context).hasAsked())
  }
}
