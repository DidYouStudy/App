// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.studylog.StudyLogLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the pure helpers of the Session comment screen. */
class SessionCommentScreenHelperTest {

  // A22: a focus time splits into whole hours and minutes, e.g. 4800 s → 1h 20m
  @Test
  fun focusDurationParts_splitsIntoWholeHoursAndMinutes() {
    assertEquals(1L to 20L, focusDurationParts(4800))
    assertEquals(0L to 45L, focusDurationParts(2700))
    assertEquals(2L to 0L, focusDurationParts(7200))
  }

  // A22: under one minute rounds down to 0m
  @Test
  fun focusDurationParts_underOneMinute_roundsDownToZero() {
    assertEquals(0L to 0L, focusDurationParts(59))
    assertEquals(0L to 0L, focusDurationParts(0))
  }

  // A22: the hour changes exactly at 3600 s, not one second before
  @Test
  fun focusDurationParts_atTheHourBoundary_carriesIntoTheNextHour() {
    assertEquals(0L to 59L, focusDurationParts(3599))
    assertEquals(1L to 0L, focusDurationParts(3600))
  }

  // The counter warns exactly at the limit, not one character before
  @Test
  fun isAtCommentLimit_isTrueFromTheLimitOnly() {
    assertFalse(isAtCommentLimit(0))
    assertFalse(isAtCommentLimit(StudyLogLimits.COMMENT - 1))
    assertTrue(isAtCommentLimit(StudyLogLimits.COMMENT))
  }
}
