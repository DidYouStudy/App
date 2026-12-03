// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.profile

/**
 * Provides profile picture storage without exposing Cloud Storage to ViewModels or screens.
 *
 * It only stores and deletes the image files. Saving or clearing the URL in the user's
 * [UserProfile] is the job of [ProfileRepository]. Implementations return [Result] so callers can
 * handle failures explicitly without depending on a particular storage SDK.
 */
interface ProfilePictureRepository {
  /**
   * Uploads a new profile picture without overwriting the one at [currentUrl], so that URL keeps
   * working until the caller has saved the new one.
   *
   * Callers must read [currentUrl] from the profile just before uploading, never from a cached or
   * UI-state copy: a stale value can overwrite the live picture. They must also not run two uploads
   * for the same user at once.
   *
   * @param userId stable authentication identifier; it names the stored picture.
   * @param jpegBytes the already compressed JPEG image.
   * @param currentUrl the picture URL the profile references now, or null if it has none.
   * @return [Result.success] containing the URL the picture can be loaded from; [Result.failure]
   *   containing a [ProfilePictureException].
   * @throws kotlinx.coroutines.CancellationException when the coroutine is cancelled. Cancellation
   *   is propagated rather than converted into a failed [Result].
   */
  suspend fun uploadProfilePicture(
      userId: String,
      jpegBytes: ByteArray,
      currentUrl: String?,
  ): Result<String>

  /**
   * Deletes every picture stored for the user, including an older one the profile no longer points
   * to. Having nothing to delete is a success, so a call that failed halfway can simply be
   * repeated. The profile is not changed: clearing its URL is the caller's job.
   *
   * @param userId stable authentication identifier; it names the stored pictures.
   * @return [Result.success] once no picture is left; [Result.failure] containing a
   *   [ProfilePictureException].
   * @throws kotlinx.coroutines.CancellationException when the coroutine is cancelled. Cancellation
   *   is propagated rather than converted into a failed [Result].
   */
  suspend fun deleteProfilePictures(userId: String): Result<Unit>
}
