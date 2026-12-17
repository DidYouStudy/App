// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.groupsession

import com.android.sample.model.event.EventTextLimits
import java.security.MessageDigest

/**
 * Hashes optional group session passwords so the raw password is never stored.
 *
 * This is a lightweight app-side lock, not server-side authentication.
 */
object GroupSessionPasswordHasher {
  /**
   * Returns the lowercase SHA-256 hex digest (64 characters) of [rawPassword] after trimming
   * surrounding whitespace, or `null` when the trimmed password is empty (a public session).
   *
   * @throws IllegalArgumentException if the trimmed password exceeds
   *   [EventTextLimits.GROUP_SESSION_PASSWORD] characters.
   */
  fun hash(rawPassword: String): String? {
    val trimmed = rawPassword.trim()
    if (trimmed.isEmpty()) return null
    require(trimmed.length <= EventTextLimits.GROUP_SESSION_PASSWORD) {
      "Password must not exceed ${EventTextLimits.GROUP_SESSION_PASSWORD} characters"
    }
    return MessageDigest.getInstance("SHA-256")
        .digest(trimmed.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
  }
}
