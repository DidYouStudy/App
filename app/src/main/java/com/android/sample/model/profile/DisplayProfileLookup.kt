// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.model.profile

import kotlinx.coroutines.CancellationException

/** The outcome of looking up what a screen shows of a user: their username and picture. */
sealed interface DisplayProfileLookup {
  /**
   * The profile exists and has a non-blank [username].
   *
   * @property profilePictureUrl URL of the uploaded picture, or null without one; never blank.
   */
  data class Found(val username: String, val profilePictureUrl: String? = null) :
      DisplayProfileLookup

  /** No profile, or a blank username: shown as an unknown user. */
  data object Missing : DisplayProfileLookup

  /** The lookup failed (a [Result.failure] or a thrown exception): shown as unavailable. */
  data object Unavailable : DisplayProfileLookup
}

/**
 * Looks up the username and picture of [userId], and tells a missing name apart from a failed
 * lookup, so one bad profile never fails a whole screen. A picture is only returned with a
 * username, because screens show it beside the name. Cancellation is propagated.
 */
suspend fun ProfileRepository.lookupDisplayProfile(userId: String): DisplayProfileLookup =
    try {
      getProfile(userId)
          .fold(
              onSuccess = { profile ->
                val username = profile?.username?.takeIf { it.isNotBlank() }
                if (username == null) {
                  DisplayProfileLookup.Missing
                } else {
                  DisplayProfileLookup.Found(
                      username = username,
                      profilePictureUrl = profile.profilePictureUrl?.takeIf { it.isNotBlank() },
                  )
                }
              },
              onFailure = { DisplayProfileLookup.Unavailable },
          )
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      DisplayProfileLookup.Unavailable
    }
