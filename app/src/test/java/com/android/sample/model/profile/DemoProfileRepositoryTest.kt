// Co-authored-by: Gemini 4 Neon
package com.android.sample.model.profile

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class DemoProfileRepositoryTest {
  /** getProfile resolves synthetic demo UIDs locally without hitting the delegate. */
  @Test
  fun getProfile_demoUser_returnsSyntheticProfileLocally() = runTest {
    val delegate = mock(ProfileRepository::class.java)
    val repo = DemoProfileRepository(delegate)

    val profile = repo.getProfile("demo-user-01").getOrThrow()
    val bob = repo.getProfile("demo-user-bob").getOrThrow()

    assertEquals(UserProfile(uid = "demo-user-01", username = "Alex"), profile)
    assertEquals(UserProfile(uid = "demo-user-bob", username = "Bob"), bob)
    verify(delegate, never()).getProfile("demo-user-01")
    verify(delegate, never()).getProfile("demo-user-bob")
  }

  /** Non-demo getProfile and all write operations delegate to the underlying repository. */
  @Test
  fun nonDemoOperations_delegateToUnderlyingRepository() = runTest {
    val delegate = mock(ProfileRepository::class.java)
    val realProfile = UserProfile(uid = "real-1", username = "dan")
    `when`(delegate.getProfile("real-1")).thenReturn(Result.success(realProfile))
    `when`(delegate.createProfile("real-1")).thenReturn(Result.success(realProfile))
    `when`(delegate.updateUsername("real-1", "dan2"))
        .thenReturn(Result.success(realProfile.copy(username = "dan2")))
    `when`(delegate.updateProfilePictureUrl("real-1", "https://example.test/pic.png"))
        .thenReturn(Result.success(Unit))
    val repo = DemoProfileRepository(delegate)

    assertEquals(realProfile, repo.getProfile("real-1").getOrThrow())
    assertEquals(realProfile, repo.createProfile("real-1").getOrThrow())
    assertEquals("dan2", repo.updateUsername("real-1", "dan2").getOrThrow().username)
    assertTrue(repo.updateProfilePictureUrl("real-1", "https://example.test/pic.png").isSuccess)
  }
}
