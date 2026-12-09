// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.model.subject

import java.util.Locale

/** Canonical key shared by subject matching and persistence. */
internal object SubjectKey {
  /**
   * Trims and lowercases the subject independently of the device locale, then hex-encodes its UTF-8
   * bytes. Preserve this format so previously stored subject keys still match.
   */
  fun of(subject: String): String =
      subject.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8).joinToString("") {
        "%02x".format(it.toInt() and 255)
      }
}
