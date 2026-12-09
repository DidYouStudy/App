// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.studylog.StudyLogLimits

/**
 * Splits [seconds] into whole hours and remaining whole minutes (floor), for "1h 20m" / "45m"
 * labels.
 */
internal fun focusDurationParts(seconds: Long): Pair<Long, Long> {
  val minutes = Math.floorDiv(seconds, 60L)
  return Math.floorDiv(minutes, 60L) to Math.floorMod(minutes, 60L)
}

/**
 * True when a draft of [length] characters has reached the comment limit, so the counter can warn
 * that further typing or pasted text is cut off.
 */
internal fun isAtCommentLimit(length: Int): Boolean = length >= StudyLogLimits.COMMENT
