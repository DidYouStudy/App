// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.settings

import androidx.annotation.StringRes
import com.android.sample.R

/**
 * Failures the Settings screen can report.
 *
 * The ViewModel exposes these values instead of text, so it stays free of Android resources and the
 * UI resolves the message in the current language with [toMessageRes].
 */
enum class SettingsError {
  /** Observing the signed-in user or reading their profile failed. */
  LOAD_PROFILE_FAILED,

  /** Signing the user out failed. */
  SIGN_OUT_FAILED,

  /** Preparing, uploading or saving the new profile picture failed. */
  UPLOAD_PICTURE_FAILED,

  /** Deleting the stored pictures, or clearing the picture in the profile, failed. */
  REMOVE_PICTURE_FAILED,
}

/** Returns the string resource shown to the user for this error. */
@StringRes
fun SettingsError.toMessageRes(): Int =
    when (this) {
      SettingsError.LOAD_PROFILE_FAILED -> R.string.settings_error_failed_to_load_profile
      SettingsError.SIGN_OUT_FAILED -> R.string.settings_error_failed_to_sign_out
      SettingsError.UPLOAD_PICTURE_FAILED -> R.string.settings_error_failed_to_upload_picture
      SettingsError.REMOVE_PICTURE_FAILED -> R.string.settings_error_failed_to_remove_picture
    }
