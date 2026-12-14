// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model

/** Path segments shared by several repositories. They must match `firestore.rules`. */
internal object FirestorePaths {
  /** Top-level collection holding one document per user. */
  const val USERS = "users"

  /** Per-user subcollection holding summary documents. */
  const val META = "meta"
}
