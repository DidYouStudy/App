// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.event.applyTextLimit

/**
 * Splits [seconds] into whole hours and remaining whole minutes (floor), for "1h 20m" / "45m"
 * labels.
 */
internal fun focusDurationParts(seconds: Long): Pair<Long, Long> {
  val minutes = Math.floorDiv(seconds, 60L)
  return Math.floorDiv(minutes, 60L) to Math.floorMod(minutes, 60L)
}

/**
 * Appends [spoken] to [draft] with one separating space, capped at [limit] UTF-16 units without
 * splitting a surrogate pair. Blank [spoken] text leaves [draft] unchanged.
 */
internal fun appendDictation(draft: String, spoken: String, limit: Int): String {
  if (spoken.isBlank()) return draft
  val trimmed = spoken.trim()
  val joined = if (draft.isEmpty()) trimmed else "${draft.trimEnd()} $trimmed"
  return applyTextLimit(current = "", newValue = joined, limit = limit)
}
