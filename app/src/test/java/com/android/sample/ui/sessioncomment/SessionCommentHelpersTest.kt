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
    assertEquals("Hello", appendDictation("", "hello", 500))
  }

  // A12 at the helper level
  @Test
  fun appendDictation_blankSpokenText_returnsTheDraft() {
    assertEquals("Felt ok", appendDictation("Felt ok", "  ", 500))
  }

  @Test
  fun appendDictation_trimsBothSidesBeforeJoining() {
    assertEquals("Felt ok then", appendDictation("Felt ok  ", "  then ", 500))
  }

  // A23
  @Test
  fun appendDictation_cutInsideAnEmoji_dropsTheDanglingHalf() {
    val result = appendDictation("a".repeat(498), "\uD83D\uDE00\uD83D\uDE00", 500)

    assertEquals("a".repeat(498) + " ", result)
  }

  // A23 (a whole emoji that fits is kept)
  @Test
  fun appendDictation_emojiThatFits_isKeptWhole() {
    val result = appendDictation("a".repeat(497), "\uD83D\uDE00\uD83D\uDE00", 500)

    assertEquals("a".repeat(497) + " \uD83D\uDE00", result)
  }

  // F6: keyboard-style joining rules
  @Test
  fun appendDictation_whitespaceOnlyDraft_isReplacedWithoutLeadingSpace() {
    assertEquals("Hello", appendDictation("   ", "hello", 500))
  }

  @Test
  fun appendDictation_draftEndingWithALineBreak_keepsItWithoutSpace() {
    assertEquals("First line\nSecond", appendDictation("First line\n", "second", 500))
    assertEquals("First line\nSecond", appendDictation("First line\n  ", "second", 500))
  }

  @Test
  fun appendDictation_afterSentenceEnd_capitalizes() {
    assertEquals("Felt ok. Then tired", appendDictation("Felt ok.", "then tired", 500))
    assertEquals("Really? Yes", appendDictation("Really?", "yes", 500))
    assertEquals("Wow! Great", appendDictation("Wow!   ", "great", 500))
  }

  @Test
  fun appendDictation_midSentence_keepsTheSpokenCase() {
    assertEquals("Felt ok then", appendDictation("Felt ok", "then", 500))
    assertEquals("Felt ok, then", appendDictation("Felt ok,", "then", 500))
  }
}
