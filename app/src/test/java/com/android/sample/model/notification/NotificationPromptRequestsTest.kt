// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the holder of the request to offer the reminders after a save. */
class NotificationPromptRequestsTest {
  private val requests = NotificationPromptRequests()

  /** Nothing is pending until a request is raised. */
  @Test
  fun nothingIsPendingInitially() {
    assertFalse(requests.pending.value)
  }

  /** A request stays pending, even if raised twice, until it is cleared. */
  @Test
  fun aRequestStaysPendingUntilCleared() {
    requests.request()
    requests.request()
    assertTrue(requests.pending.value)

    requests.clear()

    assertFalse(requests.pending.value)
  }
}
