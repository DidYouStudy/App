// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.profile

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests [lookupDisplayProfile], which turns any profile lookup outcome into a name and picture, a
 * missing name, or an unavailable profile.
 */
class DisplayProfileLookupTest {
  private val repository = FakeProfileRepository()

  /** An existing profile yields its username. */
  @Test
  fun lookupDisplayProfile_profileFound_returnsFound() = runTest {
    repository.setUsername("alice", "alice_s")

    assertEquals(DisplayProfileLookup.Found("alice_s"), repository.lookupDisplayProfile("alice"))
    assertEquals(listOf("alice"), repository.getProfileUserIds)
  }

  /** A profile with a username and a picture yields both. */
  @Test
  fun lookupDisplayProfile_profileWithPicture_returnsItsUrl() = runTest {
    repository.enqueue("alice", Result.success(profile(username = "alice_s", url = PICTURE_URL)))

    assertEquals(
        DisplayProfileLookup.Found("alice_s", PICTURE_URL),
        repository.lookupDisplayProfile("alice"),
    )
  }

  /** A blank picture URL is returned as null, so no image is requested. */
  @Test
  fun lookupDisplayProfile_blankPictureUrl_returnsNullUrl() = runTest {
    repository.enqueue("alice", Result.success(profile(username = "alice_s", url = "  ")))

    assertEquals(DisplayProfileLookup.Found("alice_s"), repository.lookupDisplayProfile("alice"))
  }

  /** A picture without a username is dropped, because screens show it beside the name. */
  @Test
  fun lookupDisplayProfile_pictureWithoutUsername_returnsMissing() = runTest {
    repository.enqueue("alice", Result.success(profile(username = "", url = PICTURE_URL)))

    assertEquals(DisplayProfileLookup.Missing, repository.lookupDisplayProfile("alice"))
  }

  /** Builds the profile of "alice" with [username] and the picture at [url]. */
  private fun profile(username: String, url: String?) =
      UserProfile(uid = "alice", username = username, profilePictureUrl = url)

  private companion object {
    const val PICTURE_URL = "https://example.com/alice.jpg"
  }

  /** A missing profile yields Missing. */
  @Test
  fun lookupDisplayProfile_nullProfile_returnsMissing() = runTest {
    repository.enqueue("alice", Result.success(null))

    assertEquals(DisplayProfileLookup.Missing, repository.lookupDisplayProfile("alice"))
  }

  /** An empty username yields Missing. */
  @Test
  fun lookupDisplayProfile_emptyUsername_returnsMissing() = runTest {
    repository.setUsername("alice", "")

    assertEquals(DisplayProfileLookup.Missing, repository.lookupDisplayProfile("alice"))
  }

  /** A whitespace-only username yields Missing. */
  @Test
  fun lookupDisplayProfile_whitespaceUsername_returnsMissing() = runTest {
    repository.setUsername("alice", "   ")

    assertEquals(DisplayProfileLookup.Missing, repository.lookupDisplayProfile("alice"))
  }

  /** A failed lookup result yields Unavailable instead of an error. */
  @Test
  fun lookupDisplayProfile_resultFailure_returnsUnavailable() = runTest {
    repository.enqueue("alice", Result.failure(ProfileException(ProfileError.FIRESTORE_FAILURE)))

    assertEquals(DisplayProfileLookup.Unavailable, repository.lookupDisplayProfile("alice"))
  }

  /** A thrown non-cancellation exception yields Unavailable instead of propagating. */
  @Test
  fun lookupDisplayProfile_thrownException_returnsUnavailable() = runTest {
    repository.throwFor("alice", IllegalStateException("boom"))

    assertEquals(DisplayProfileLookup.Unavailable, repository.lookupDisplayProfile("alice"))
  }

  /** Cancellation is never swallowed, so structured concurrency keeps working. */
  @Test
  fun lookupDisplayProfile_cancellationException_isRethrown() = runTest {
    repository.throwFor("alice", CancellationException("cancelled"))

    val thrown =
        try {
          repository.lookupDisplayProfile("alice")
          null
        } catch (exception: CancellationException) {
          exception
        }

    assertEquals("cancelled", thrown?.message)
  }
}
