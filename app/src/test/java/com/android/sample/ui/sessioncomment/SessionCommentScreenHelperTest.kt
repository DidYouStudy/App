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

  // A9, A10: one space only when the draft has text; capitalized when empty
  @Test
  fun appendDictation_joinsWithOneSpaceOnlyWhenTheDraftIsNotEmpty() {
    assertEquals("Felt ok then tired", appendDictation("Felt ok", "then tired", 500))
    assertEquals("Hello", appendDictation("", "hello", 500))
  }

  // A12: blank speech returns the draft unchanged
  @Test
  fun appendDictation_blankSpokenText_returnsTheDraft() {
    assertEquals("Felt ok", appendDictation("Felt ok", "  ", 500))
  }

  // A9: spaces on both sides are trimmed before joining
  @Test
  fun appendDictation_trimsBothSidesBeforeJoining() {
    assertEquals("Felt ok then", appendDictation("Felt ok  ", "  then ", 500))
  }

  // A23: a cut inside an emoji drops the dangling half
  @Test
  fun appendDictation_cutInsideAnEmoji_dropsTheDanglingHalf() {
    val result = appendDictation("a".repeat(498), "\uD83D\uDE00\uD83D\uDE00", 500)

    assertEquals("a".repeat(498) + " ", result)
  }

  // A23: an emoji that fits is kept whole
  @Test
  fun appendDictation_emojiThatFits_isKeptWhole() {
    val result = appendDictation("a".repeat(497), "\uD83D\uDE00\uD83D\uDE00", 500)

    assertEquals("a".repeat(497) + " \uD83D\uDE00", result)
  }

  // F6: keyboard-style joining, a whitespace-only draft is replaced
  @Test
  fun appendDictation_whitespaceOnlyDraft_isReplacedWithoutLeadingSpace() {
    assertEquals("Hello", appendDictation("   ", "hello", 500))
  }

  // F6: a line break at the end is kept, without a space
  @Test
  fun appendDictation_draftEndingWithALineBreak_keepsItWithoutSpace() {
    assertEquals("First line\nSecond", appendDictation("First line\n", "second", 500))
    assertEquals("First line\nSecond", appendDictation("First line\n  ", "second", 500))
  }

  // F6: after . ? or ! the spoken text is capitalized
  @Test
  fun appendDictation_afterSentenceEnd_capitalizes() {
    assertEquals("Felt ok. Then tired", appendDictation("Felt ok.", "then tired", 500))
    assertEquals("Really? Yes", appendDictation("Really?", "yes", 500))
    assertEquals("Wow! Great", appendDictation("Wow!   ", "great", 500))
  }

  // F6: mid-sentence the spoken case is kept
  @Test
  fun appendDictation_midSentence_keepsTheSpokenCase() {
    assertEquals("Felt ok then", appendDictation("Felt ok", "then", 500))
    assertEquals("Felt ok, then", appendDictation("Felt ok,", "then", 500))
  }
}
