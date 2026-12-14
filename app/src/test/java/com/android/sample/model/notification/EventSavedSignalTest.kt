// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the holder of the signal that tells the UI events were saved. */
class EventSavedSignalTest {
  private val signal = EventSavedSignal()

  /** Nothing is pending until the signal is created. */
  @Test
  fun nothingIsPendingInitially() {
    assertFalse(signal.pending.value)
  }

  /** The signal stays pending, even if created twice, until it is cleared. */
  @Test
  fun theSignalStaysPendingUntilCleared() {
    signal.create()
    signal.create()
    assertTrue(signal.pending.value)

    signal.clear()

    assertFalse(signal.pending.value)
  }
}
