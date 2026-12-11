// Co-authored-by: Claude AI Agent
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.profile.ImageCompressor
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfilePictureRepositoryProvider
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.profile.UserProfile
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import com.android.sample.model.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests for [SettingsViewModelFactory] and the [settingsViewModel] composable that uses it.
 *
 * The providers' repositories are replaced with fakes, so Firebase and Firestore are never
 * initialized. They are cleared after each test because the Robolectric sandbox shares static state
 * between tests.
 */
@RunWith(AndroidJUnit4::class)
class SettingsViewModelFactoryTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val authRepository = FakeAuthRepository()
  private val profileRepository = FakeProfileRepository()
  private val pictureRepository = FakeProfilePictureRepository()
  private val imageCompressor = FakeImageCompressor()
  private val settingsRepository = InMemoryAppSettingsRepository()
  private val factory =
      SettingsViewModelFactory(
          authRepository,
          profileRepository,
          pictureRepository,
          imageCompressor,
          appSettingsRepository = settingsRepository,
      )

  @After
  fun clearProviders() {
    setAuthProviderRepository(null)
    setProfileProviderRepository(null)
    ProfilePictureRepositoryProvider.setRepository(null)
    AppSettingsRepositoryProvider.setRepository(null)
  }

  // ---------------------------------------------------------------------------
  // SettingsViewModelFactory
  // ---------------------------------------------------------------------------

  @Test
  fun createReturnsASettingsViewModel() {
    val viewModel = factory.create(SettingsViewModel::class.java)

    assertEquals(SettingsViewModel::class.java, viewModel.javaClass)
  }

  @Test
  fun createRejectsOtherViewModelTypesAndNamesTheOffendingType() {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          factory.create(OtherViewModel::class.java)
        }

    assertTrue(error.message.orEmpty().contains(OtherViewModel::class.java.name))
  }

  @Test
  fun createdViewModelSignsOutThroughTheInjectedAuthRepository() {
    useEmptyComposition()
    val viewModel = factory.create(SettingsViewModel::class.java)

    viewModel.signOut()

    composeTestRule.waitUntil(timeoutMillis = 5_000) { authRepository.signOutCalls == 1 }
    assertEquals(1, authRepository.signOutCalls)
  }

  @Test
  fun createdViewModelObservesTheInjectedAuthRepository() {
    useEmptyComposition()
    val viewModel = factory.create(SettingsViewModel::class.java)

    // The ViewModel starts in the loading state and only leaves it once the injected repository
    // reports the current user (here: nobody is signed in).
    composeTestRule.waitUntil(timeoutMillis = 5_000) { !viewModel.uiState.value.isLoading }
    assertNull(viewModel.uiState.value.error)
  }

  // ---------------------------------------------------------------------------
  // settingsViewModel()
  // ---------------------------------------------------------------------------

  @Test
  fun settingsViewModelUsesProviderRepositoriesAndSurvivesRecomposition() {
    val settingsRepository = InMemoryAppSettingsRepository()
    setAuthProviderRepository(authRepository)
    setProfileProviderRepository(
        FakeProfileRepository(UserProfile(uid = "test-user", username = "Alice"))
    )
    AppSettingsRepositoryProvider.setRepository(settingsRepository)
    // Without this, creating the ViewModel would build a real Cloud Storage client.
    ProfilePictureRepositoryProvider.setRepository(pictureRepository)
    val trigger = mutableStateOf(0)
    val received = mutableListOf<SettingsViewModel>()
    composeTestRule.setContent {
      trigger.value
      received += settingsViewModel()
    }
    composeTestRule.runOnIdle { trigger.value++ }
    composeTestRule.waitForIdle()

    // Recomposing returns the very same ViewModel instead of creating a new one.
    assertTrue(received.size >= 2)
    assertTrue(received.all { it === received.first() })

    // The user comes from the auth provider's repository and the name from the profile
    // provider's repository, so both providers feed the ViewModel.
    authRepository.currentUser.value =
        UserAccount(uid = "test-user", displayName = null, email = null)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      received.first().uiState.value.username == "Alice"
    }
    assertEquals("Alice", received.first().uiState.value.username)

    received.first().onThemeModeChange(ThemeMode.DARK)
    assertEquals(ThemeMode.DARK, settingsRepository.settings.value.themeMode)
  }

  // ---------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------

  /**
   * Starts an (empty) composition so the compose rule can idle the main thread while the
   * ViewModel's coroutines run. That way the tests behave the same on a device and under
   * Robolectric.
   */
  private fun useEmptyComposition() {
    composeTestRule.setContent {}
  }

  private fun setAuthProviderRepository(repository: AuthRepository?) {
    AuthRepositoryProvider::class.java.getDeclaredField("instance").apply {
      isAccessible = true
      set(AuthRepositoryProvider, repository)
    }
  }

  private fun setProfileProviderRepository(repository: ProfileRepository?) {
    ProfileRepositoryProvider::class.java.getDeclaredField("instance").apply {
      isAccessible = true
      set(ProfileRepositoryProvider, repository)
    }
  }

  private class OtherViewModel : ViewModel()

  /** Picture repository that is never used by these tests. */
  private class FakeProfilePictureRepository : ProfilePictureRepository {
    override suspend fun uploadProfilePicture(
        userId: String,
        jpegBytes: ByteArray,
        currentUrl: String?,
    ): Result<String> = Result.failure(UnsupportedOperationException("Not needed in this test"))

    override suspend fun deleteProfilePictures(userId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))
  }

  /** Compressor that is never used by these tests. */
  private class FakeImageCompressor : ImageCompressor {
    override suspend fun compress(uri: String): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))
  }

  /** Minimal in-memory repository: nobody is signed in and sign-outs are counted. */
  private class FakeAuthRepository : AuthRepository {
    override val isAuthenticated: Boolean
      get() = false

    override val currentUserId: String?
      get() = null

    override val currentUser = MutableStateFlow<UserAccount?>(null)

    var signOutCalls = 0
      private set

    override suspend fun signInWithGoogle(idToken: String): UserAccount =
        throw UnsupportedOperationException("Not needed by these tests")

    override suspend fun signOut() {
      signOutCalls++
    }
  }

  /** Minimal in-memory repository that always returns [profile] (or no profile at all). */
  private class FakeProfileRepository(private val profile: UserProfile? = null) :
      ProfileRepository {
    override suspend fun getProfile(userId: String): Result<UserProfile?> = Result.success(profile)

    override suspend fun updateUsername(userId: String, username: String): Result<UserProfile> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))

    override suspend fun createProfile(userId: String): Result<UserProfile> =
        Result.success(UserProfile(uid = userId))

    override suspend fun updateProfilePictureUrl(userId: String, url: String?): Result<Unit> =
        Result.failure(UnsupportedOperationException("Not needed in this test"))
  }
}
