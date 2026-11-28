// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests for the pure helpers of the Session comment screen. */
class SessionCommentHelpersTest {

  // A22
  @Test
  fun focusDurationParts_splitsIntoWholeHoursAndMinutes() {
    assertEquals(1L to 20L, focusDurationParts(4800))
    assertEquals(0L to 45L, focusDurationParts(2700))
    assertEquals(2L to 0L, focusDurationParts(7200))
  }

  // A22
  @Test
  fun focusDurationParts_underOneMinute_roundsDownToZero() {
    assertEquals(0L to 0L, focusDurationParts(59))
    assertEquals(0L to 0L, focusDurationParts(0))
  }

  // A9, A10 at the helper level
  @Test
  fun appendDictation_joinsWithOneSpaceOnlyWhenTheDraftIsNotEmpty() {
    assertEquals("Felt ok then tired", appendDictation("Felt ok", "then tired", 500))
    assertEquals("hello", appendDictation("", "hello", 500))
  }
}
