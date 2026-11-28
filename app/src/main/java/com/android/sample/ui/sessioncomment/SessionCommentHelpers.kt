// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

/**
 * Splits [seconds] into whole hours and remaining whole minutes (floor), for "1h 20m" / "45m"
 * labels.
 */
internal fun focusDurationParts(seconds: Long): Pair<Long, Long> {
  TODO("Slice A-S1")
}

/**
 * Appends [spoken] to [draft] with one separating space, capped at [limit] UTF-16 units without
 * splitting a surrogate pair. Blank [spoken] text leaves [draft] unchanged.
 */
internal fun appendDictation(draft: String, spoken: String, limit: Int): String {
  TODO("Slice A-S1")
}
