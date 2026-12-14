// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.event

import com.android.sample.model.subject.SubjectKey
import com.google.firebase.Timestamp

/** One summary document with independently mergeable, normalized subject entries. */
internal object SubjectCatalogFirestoreMapper {
  /** Summary document under the user's `meta` collection. */
  const val DOCUMENT = "subjects"

  /** Map field holding one entry per subject; must match `firestore.rules`. */
  const val SUBJECTS = "subjects"

  /** Display name field of one entry. */
  const val SPELLING = "spelling"

  /** Last-use time field of one entry. */
  const val USED_AT = "usedAt"

  /** Keeps the catalog mapper entry point available while callers migrate to [SubjectKey]. */
  fun key(subject: String): String = SubjectKey.of(subject)

  /** Returns only the entry being changed, so merging preserves other subjects offline. */
  fun encode(event: PersonalEvent): Map<String, Any>? =
      event.details.subject?.trim()?.let {
        mapOf(
            SUBJECTS to
                mapOf(
                    key(it) to
                        mapOf(
                            SPELLING to it,
                            USED_AT to EventFirestoreMapper.timestamp(event.updatedAt),
                        )
                )
        )
      }

  /** Reads suggestions in recency order, with spelling as the deterministic tie breaker. */
  fun decode(data: Map<String, Any?>?): List<String> = EventFirestoreMapper.decodeData {
    if (data == null) emptyList()
    else {
      val subjects = data[SUBJECTS] as Map<*, *>
      subjects
          .map { (key, value) ->
            val entry = value as Map<*, *>
            val spelling = entry[SPELLING] as String
            require(spelling.isNotBlank() && spelling == spelling.trim() && key == key(spelling))
            spelling to (entry[USED_AT] as Timestamp)
          }
          .sortedWith(
              compareByDescending<Pair<String, Timestamp>> { it.second }.thenBy { it.first }
          )
          .map { it.first }
    }
  }
}
