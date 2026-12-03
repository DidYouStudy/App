// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.profile

import androidx.lifecycle.ViewModel
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.profile.UserProfile
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests for [ProfileButtonViewModel] and its factory. The main dispatcher is unconfined, so each
 * read runs as soon as it starts, except one held by [FakeProfileRepository.hold].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileButtonViewModelTest {

  private val authRepository = TestAuthRepository()
  private val profileRepository = FakeProfileRepository()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun signedIn_showsThePicture() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)

    val viewModel = createViewModel()

    assertEquals(ProfileButtonUiState(PICTURE_URL), viewModel.uiState.value)
  }

  @Test
  fun signedOut_showsNothingAndReadsNoProfile() {
    val viewModel = createViewModel()

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
    assertTrue(profileRepository.getProfileUserIds.isEmpty())
  }

  /**
   * A first-time user is read as soon as they sign in, while sign-in is still creating their
   * profile: there is no profile, or one with a blank username, yet.
   */
  @Test
  fun profileNotSetUpYet_showsNoPicture() {
    authRepository.currentUser.value = account(USER_ID)

    val viewModel = createViewModel()

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
  }

  /** A picture is shown only once the profile has a username, at the next refresh. */
  @Test
  fun profileSetUpLater_showsThePictureAfterRefresh() {
    givenProfile(USER_ID, "", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()
    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)

    givenProfile(USER_ID, "Ann", PICTURE_URL)
    viewModel.refresh()

    assertEquals(ProfileButtonUiState(PICTURE_URL), viewModel.uiState.value)
  }

  @Test
  fun failedFirstRead_showsNoPicture() {
    profileRepository.enqueue(USER_ID, Result.failure(IllegalStateException("offline")))
    authRepository.currentUser.value = account(USER_ID)

    val viewModel = createViewModel()

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
  }

  @Test
  fun refresh_showsTheNewPicture() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    givenProfile(USER_ID, "Ann", NEW_PICTURE_URL)
    viewModel.refresh()

    assertEquals(ProfileButtonUiState(NEW_PICTURE_URL), viewModel.uiState.value)
  }

  @Test
  fun refresh_failedRead_keepsWhatIsShown() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    profileRepository.enqueue(USER_ID, Result.failure(IllegalStateException("offline")))
    viewModel.refresh()

    assertEquals(ProfileButtonUiState(PICTURE_URL), viewModel.uiState.value)
  }

  @Test
  fun refresh_removedUsername_showsNoPicture() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    givenProfile(USER_ID, " ", PICTURE_URL)
    viewModel.refresh()

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
  }

  @Test
  fun refresh_signedOut_readsNoProfile() {
    val viewModel = createViewModel()

    viewModel.refresh()

    assertTrue(profileRepository.getProfileUserIds.isEmpty())
  }

  /** The same account emitted again, with another detail changed, is not a new sign-in. */
  @Test
  fun sameAccountEmittedAgain_keepsThePictureAndReadsNothing() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    authRepository.currentUser.value = account(USER_ID).copy(displayName = "Annie")

    assertEquals(ProfileButtonUiState(PICTURE_URL), viewModel.uiState.value)
    assertEquals(listOf(USER_ID), profileRepository.getProfileUserIds)
  }

  /** Signing out removes the picture, and a later refresh reads nobody's profile. */
  @Test
  fun signOut_clearsTheState() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    authRepository.currentUser.value = null
    viewModel.refresh()

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
    assertEquals(listOf(USER_ID), profileRepository.getProfileUserIds)
  }

  /** A read still running when the user signs out is dropped, not shown to nobody. */
  @Test
  fun signOut_dropsInFlightReadCompletingAfterSignOut() {
    val inFlight = CompletableDeferred<Result<UserProfile?>>()
    profileRepository.hold(USER_ID, inFlight)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    authRepository.currentUser.value = null
    inFlight.complete(Result.success(profile(USER_ID, "Ann", PICTURE_URL)))

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
  }

  /** The previous account's picture goes at once, before the new account's profile is read. */
  @Test
  fun accountChange_clearsThePreviousPictureAtOnce() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()
    profileRepository.hold(OTHER_USER_ID, CompletableDeferred())

    authRepository.currentUser.value = account(OTHER_USER_ID)

    assertEquals(ProfileButtonUiState(), viewModel.uiState.value)
  }

  /** The new account's picture shows, and the previous account's late read is not applied. */
  @Test
  fun accountChange_showsTheNewAccountAndDropsTheLateRead() {
    val firstRead = CompletableDeferred<Result<UserProfile?>>()
    profileRepository.hold(USER_ID, firstRead)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()

    givenProfile(OTHER_USER_ID, "Ben", OTHER_PICTURE_URL)
    authRepository.currentUser.value = account(OTHER_USER_ID)
    firstRead.complete(Result.success(profile(USER_ID, "Ann", PICTURE_URL)))

    assertEquals(ProfileButtonUiState(OTHER_PICTURE_URL), viewModel.uiState.value)
  }

  /** A read that ends after a newer one does not bring back the older profile. */
  @Test
  fun refresh_olderReadEndingLast_isDropped() {
    givenProfile(USER_ID, "Ann", PICTURE_URL)
    authRepository.currentUser.value = account(USER_ID)
    val viewModel = createViewModel()
    val olderRead = CompletableDeferred<Result<UserProfile?>>()
    profileRepository.hold(USER_ID, olderRead)
    viewModel.refresh()

    givenProfile(USER_ID, "Ann", NEW_PICTURE_URL)
    viewModel.refresh()
    olderRead.complete(Result.success(profile(USER_ID, "Ann", PICTURE_URL)))

    assertEquals(ProfileButtonUiState(NEW_PICTURE_URL), viewModel.uiState.value)
  }

  @Test
  fun factory_createsAProfileButtonViewModel() {
    val viewModel = factory().create(ProfileButtonViewModel::class.java)

    assertEquals(ProfileButtonViewModel::class.java, viewModel.javaClass)
  }

  @Test
  fun factory_rejectsOtherViewModelTypesAndNamesThem() {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          factory().create(OtherViewModel::class.java)
        }

    assertTrue(error.message.orEmpty().contains(OtherViewModel::class.java.name))
  }

  private fun createViewModel() = ProfileButtonViewModel(authRepository, profileRepository)

  private fun factory() = ProfileButtonViewModelFactory(authRepository, profileRepository)

  /** Queues a profile of [userId] with [username] and [pictureUrl] as its next read. */
  private fun givenProfile(userId: String, username: String, pictureUrl: String?) {
    profileRepository.enqueue(userId, Result.success(profile(userId, username, pictureUrl)))
  }

  /** A profile of [userId] with [username] and the picture at [pictureUrl]. */
  private fun profile(userId: String, username: String, pictureUrl: String?) =
      UserProfile(uid = userId, username = username, profilePictureUrl = pictureUrl)

  /** A signed-in account with only its [userId]. */
  private fun account(userId: String) =
      UserAccount(uid = userId, email = null, displayName = null, photoUrl = null)

  private class OtherViewModel : ViewModel()

  private companion object {
    const val USER_ID = "ann"
    const val OTHER_USER_ID = "ben"
    const val PICTURE_URL = "https://example.com/ann.jpg"
    const val NEW_PICTURE_URL = "https://example.com/ann-new.jpg"
    const val OTHER_PICTURE_URL = "https://example.com/ben.jpg"
  }
}
