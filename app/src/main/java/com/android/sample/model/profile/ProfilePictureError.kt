// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.profile

/**
 * Stable categories for failures while uploading or deleting a profile picture.
 *
 * The category lets ViewModels and tests handle these failures without depending on Firebase
 * exception classes or provider-specific message text.
 */
enum class ProfilePictureError {
  /** The repository received a blank user ID, or one that cannot be used as a file name. */
  INVALID_USER_ID,

  /** The image to upload has no bytes. */
  EMPTY_IMAGE,

  /** The picked image cannot be opened or decoded, so it cannot be prepared for upload. */
  INVALID_IMAGE,

  /** Cloud Storage rejected or could not complete an upload, a URL lookup or a deletion. */
  STORAGE_FAILURE,

  /** The operation failed for an unexpected reason. */
  UNKNOWN,
}
