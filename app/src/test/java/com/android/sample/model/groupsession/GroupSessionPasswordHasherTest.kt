// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.groupsession

import com.android.sample.model.event.EventTextLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests [GroupSessionPasswordHasher] without Android or Firebase. */
class GroupSessionPasswordHasherTest {
  /** Empty and whitespace-only passwords mean a public session. */
  @Test
  fun hash_emptyOrBlank_returnsNull() {
    assertNull(GroupSessionPasswordHasher.hash(""))
    assertNull(GroupSessionPasswordHasher.hash(" \t\n "))
  }

  /** A known password produces the well-known lowercase SHA-256 hex digest. */
  @Test
  fun hash_knownPassword_returnsExpectedDigest() {
    assertEquals(
        "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8",
        GroupSessionPasswordHasher.hash("password"),
    )
  }

  /** The digest is deterministic, 64 lowercase hex characters, and differs per password. */
  @Test
  fun hash_isDeterministicLowercaseHexOfFixedLength() {
    val first = GroupSessionPasswordHasher.hash("Secret1")!!

    assertEquals(first, GroupSessionPasswordHasher.hash("Secret1"))
    assertEquals(EventTextLimits.GROUP_SESSION_PASSWORD_HASH, first.length)
    assertTrue(first.all { it in '0'..'9' || it in 'a'..'f' })
    assertNotEquals(first, GroupSessionPasswordHasher.hash("secret1"))
  }

  /** Surrounding whitespace is ignored but inner whitespace counts. */
  @Test
  fun hash_trimsSurroundingWhitespaceOnly() {
    assertEquals(
        GroupSessionPasswordHasher.hash("password"),
        GroupSessionPasswordHasher.hash("  password\n"),
    )
    assertNotEquals(
        GroupSessionPasswordHasher.hash("pass word"),
        GroupSessionPasswordHasher.hash("password"),
    )
  }

  /** The limit applies after trimming: 32 characters pass and 33 are rejected. */
  @Test
  fun hash_enforcesLengthLimitAfterTrimming() {
    val atLimit = "a".repeat(EventTextLimits.GROUP_SESSION_PASSWORD)

    assertEquals(
        GroupSessionPasswordHasher.hash(atLimit),
        GroupSessionPasswordHasher.hash(" $atLimit "),
    )
    assertThrows(IllegalArgumentException::class.java) {
      GroupSessionPasswordHasher.hash(atLimit + "a")
    }
  }
}
