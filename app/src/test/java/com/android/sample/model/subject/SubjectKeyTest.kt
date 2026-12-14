// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.model.subject

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins the subject keys used by existing Firestore records. */
class SubjectKeyTest {
  /** Case and surrounding spaces do not change the identity of a subject. */
  @Test
  fun preservesKeyForCaseAndSpaceVariants() {
    assertEquals("616e616c797369732069", SubjectKey.of("  ANALYSIS I  "))
    assertEquals("616e616c797369732069", SubjectKey.of("analysis i"))
  }

  /** Accented letters retain their lowercased UTF-8 bytes. */
  @Test
  fun preservesUtf8KeyForAccentedSubjects() {
    assertEquals("616ec3a16c69736973", SubjectKey.of(" Análisis "))
    assertEquals("616ec3a16c69736973", SubjectKey.of("ANÁLISIS"))
  }

  /** Separators stay distinct without putting unsafe characters in field names. */
  @Test
  fun preservesKeysForPunctuationAndBlankInput() {
    assertEquals("612e62", SubjectKey.of("a.b"))
    assertEquals("612f62", SubjectKey.of("a/b"))
    assertEquals("", SubjectKey.of("   "))
  }
}
