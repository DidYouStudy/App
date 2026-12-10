// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import com.android.sample.model.event.applyTextLimit
import com.android.sample.model.studylog.StudyLogLimits
import java.util.Locale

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

/**
 * Appends trimmed [spoken] text to [draft]. Blank speech leaves the draft unchanged. A blank draft
 * is replaced, a trailing line break is preserved without an added space, and other text is joined
 * with one space after trimming trailing whitespace. The first character is titlecased in [locale]
 * at the start of a draft or after a line break, period, exclamation point, or question mark. The
 * result is capped at [limit] UTF-16 units without splitting a surrogate pair.
 */
internal fun appendDictation(
    draft: String,
    spoken: String,
    limit: Int,
    locale: Locale = Locale.getDefault(),
): String {
  val trimmedSpeech = spoken.trim()
  if (trimmedSpeech.isEmpty()) return draft

  val trimmedDraft = draft.trimEnd(' ', '\t')
  val afterLineBreak = trimmedDraft.endsWith('\n')
  val base =
      when {
        draft.isBlank() -> ""
        afterLineBreak -> trimmedDraft
        else -> draft.trimEnd()
      }
  val separator = if (base.isEmpty() || afterLineBreak) "" else " "
  val startsSentence = separator.isEmpty() || base.last() in ".!?"
  val piece =
      if (startsSentence) trimmedSpeech.replaceFirstChar { it.titlecase(locale) } else trimmedSpeech
  return applyTextLimit(current = "", newValue = base + separator + piece, limit = limit)
}
