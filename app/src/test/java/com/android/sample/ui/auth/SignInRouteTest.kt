// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Code
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.auth

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthError
import com.android.sample.model.auth.AuthException
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileResolutionCoordinator
import com.android.sample.model.profile.UserProfile
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignInRouteTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val viewModelStore = ViewModelStore()
  private lateinit var viewModel: AuthViewModel
  private lateinit var repository: TestAuthRepository
  private lateinit var recompositionTrigger: MutableState<Int>
  private val receivedActivities = mutableListOf<Activity>()
  private var signedInCount = 0

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  @Test
  fun passesCurrentActivityToPickerAndForwardsReturnedTokenToRepository() {
    setRoute()

    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf(composeTestRule.activity), receivedActivities)
    assertEquals(listOf("fake-token"), repository.tokens)
  }

  @Test
  fun successfulSignInCallsOnSignedInExactlyOnce() {
    setRoute()

    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, signedInCount)
    composeTestRule.runOnIdle { recompositionTrigger.value++ }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { recompositionTrigger.value++ }
    composeTestRule.waitForIdle()
    assertEquals(1, signedInCount)
  }

  @Test
  fun alreadySignedInUserCallsOnSignedInExactlyOnceWhenRouteAppears() {
    repositoryForTest().currentUser.value =
        UserAccount("test-user", "test@example.com", "Test User")

    setRoute()

    assertEquals(1, signedInCount)
    composeTestRule.runOnIdle { recompositionTrigger.value++ }
    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle { recompositionTrigger.value++ }
    composeTestRule.waitForIdle()
    assertEquals(1, signedInCount)
  }

  @Test
  fun showsLoadingDisablesButtonAndIgnoresAnotherClickUntilSignInCompletes() {
    val completion = CompletableDeferred<UserAccount>()
    repositoryForTest().signInAction = { completion.await() }
    setRoute()

    val button = composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON)
    button.performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SignInScreenTestTags.LOADING).assertIsDisplayed()
    button.assertIsNotEnabled().performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(composeTestRule.activity), receivedActivities)
    assertEquals(listOf("fake-token"), repository.tokens)

    completion.complete(UserAccount("test-user", null, null))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SignInScreenTestTags.LOADING).assertDoesNotExist()
    button.assertIsEnabled()
  }

  @Test
  fun repositoryNetworkFailureShowsLocalizedMessageAndReenablesButton() {
    repositoryForTest().signInAction = { throw AuthException(AuthError.NETWORK) }
    setRoute()

    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(SignInScreenTestTags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(composeTestRule.activity.getString(R.string.sign_in_error_network))
    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).assertIsEnabled()
    assertEquals(0, signedInCount)
    verifyCallbackRespondsToLaterSignedInUser()
  }

  @Test
  fun pickerWithoutCredentialShowsLocalizedNoCredentialMessage() {
    setRoute(
        getIdToken = { activity ->
          receivedActivities += activity
          throw AuthException(AuthError.NO_CREDENTIAL)
        }
    )

    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf(composeTestRule.activity), receivedActivities)
    composeTestRule
        .onNodeWithTag(SignInScreenTestTags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(composeTestRule.activity.getString(R.string.sign_in_error_no_credential))
    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).assertIsEnabled()
    assertEquals(emptyList<String>(), repository.tokens)
  }

  @Test
  fun dismissedPickerShowsNoErrorAndReenablesButton() {
    setRoute(
        getIdToken = { activity ->
          receivedActivities += activity
          throw AuthException(AuthError.CANCELLED)
        }
    )

    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf(composeTestRule.activity), receivedActivities)
    composeTestRule.onNodeWithTag(SignInScreenTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON).assertIsEnabled()
    assertEquals(emptyList<String>(), repository.tokens)
    assertEquals(0, signedInCount)
    verifyCallbackRespondsToLaterSignedInUser()
  }

  @Test
  fun retryClearsPreviousErrorAsNewSignInStarts() {
    var attempt = 0
    val retryCompletion = CompletableDeferred<UserAccount>()
    repositoryForTest().signInAction = {
      attempt++
      if (attempt == 1) throw AuthException(AuthError.NETWORK)
      retryCompletion.await()
    }
    setRoute()
    val button = composeTestRule.onNodeWithTag(SignInScreenTestTags.GOOGLE_BUTTON)

    button.performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SignInScreenTestTags.ERROR).assertIsDisplayed()

    button.performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SignInScreenTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SignInScreenTestTags.LOADING).assertIsDisplayed()
    assertEquals(listOf("fake-token", "fake-token"), repository.tokens)

    retryCompletion.complete(UserAccount("test-user", null, null))
    composeTestRule.waitForIdle()
  }

  private fun repositoryForTest(): TestAuthRepository {
    if (!::repository.isInitialized) repository = TestAuthRepository()
    return repository
  }

  private fun verifyCallbackRespondsToLaterSignedInUser() {
    repository.currentUser.value = UserAccount("test-user", null, null)
    composeTestRule.waitForIdle()
    assertEquals(1, signedInCount)
  }

  private fun setRoute(
      getIdToken: suspend (Activity) -> String = { activity ->
        receivedActivities += activity
        "fake-token"
      }
  ) {
    val testRepository = repositoryForTest()
    recompositionTrigger = mutableStateOf(0)
    viewModel = AuthViewModel(testRepository, testProfileResolutionCoordinator())
    viewModelStore.put("auth", viewModel)
    composeTestRule.setContent {
      SignInRoute(
          viewModel = viewModel,
          onSignedIn = { signedInCount++ },
          modifier = Modifier.testTag("route-${recompositionTrigger.value}"),
          getIdToken = getIdToken,
      )
    }
    composeTestRule.waitForIdle()
  }

  private fun testProfileResolutionCoordinator() =
      ProfileResolutionCoordinator(
          object : ProfileRepository {
            override suspend fun getProfile(userId: String): Result<UserProfile?> =
                Result.success(null)

            override suspend fun updateUsername(
                userId: String,
                username: String,
            ): Result<UserProfile> =
                Result.failure(UnsupportedOperationException("Not needed in this test"))

            override suspend fun createProfile(userId: String): Result<UserProfile> =
                Result.success(UserProfile(userId))

            override suspend fun updateProfilePictureUrl(
                userId: String,
                url: String?,
            ): Result<Unit> =
                Result.failure(UnsupportedOperationException("Not needed in this test"))
          }
      )
}
