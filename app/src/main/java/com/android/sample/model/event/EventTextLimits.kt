// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.event

/**
 * Character limits shared by event text fields and their ViewModel.
 *
 * `firestore.rules` enforces the same [SUBJECT], [LOCATION], [DESCRIPTION] and
 * [GROUP_SESSION_PASSWORD_HASH] limits for group sessions; change both files together.
 */
object EventTextLimits {
  const val DESCRIPTION = 500
  const val SUBJECT = 100
  const val LOCATION = 100
  const val TASK = 200

  /** Maximum length of a raw group session password typed by the host. */
  const val GROUP_SESSION_PASSWORD = 32

  /** Length of a stored group session password hash (a SHA-256 hex digest). */
  const val GROUP_SESSION_PASSWORD_HASH = 64
}

/**
 * Applies [limit] to [newValue] without discarding text already present in [current].
 *
 * Existing over-limit text can shrink but cannot grow. A newly truncated value never ends with half
 * of a surrogate pair.
 */
fun applyTextLimit(current: String, newValue: String, limit: Int): String {
  require(limit >= 0)

  val effectiveLimit = maxOf(limit, current.length)
  if (newValue.length <= effectiveLimit) return newValue
  if (current.length >= limit) return current

  val truncated = newValue.take(limit)
  return if (truncated.isNotEmpty() && Character.isHighSurrogate(truncated.last())) {
    truncated.dropLast(1)
  } else {
    truncated
  }
}
