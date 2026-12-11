// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.profile.ImageCompressor
import com.android.sample.model.profile.ProfilePictureError
import com.android.sample.model.profile.ProfilePictureException
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.UserProfile
import com.android.sample.ui.sharedComponents.FakeImageLoaderRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf

/**
 * Tests how the stateful [SettingsScreen] changes and removes the profile picture. "Change profile
 * picture" opens the system photo picker for images, and its answer reaches the
 * [SettingsViewModel]. "Remove profile picture" removes nothing until the user confirms.
 *
 * The picker is not replaced. As in `ScheduleImportLauncherTest`, the test reads the request the
 * system would have received and answers it by hand, so the real launcher code runs.
 */
@RunWith(AndroidJUnit4::class)
class SettingsScreenPictureTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // Keeps tests that show a picture off the network.
  @get:Rule val imageLoader = FakeImageLoaderRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  // Lets a test recreate the screen as a rotation would.
  private val restorationTester = StateRestorationTester(composeTestRule)

  // No account until a test asks for one, so no profile or picture is shown by default.
  private val currentUser = MutableStateFlow<UserAccount?>(null)

  private lateinit var imageCompressor: ImageCompressor
  private lateinit var profileRepository: ProfileRepository
  private lateinit var profilePictureRepository: ProfilePictureRepository

  /**
   * Shows the real screen on a real ViewModel. Compression is the first step of a picture change
   * and always fails here, so a pick ends in the upload error message and nothing is uploaded.
   * Removing a picture succeeds.
   */
  @Before
  fun setUp() {
    val authRepository = mock<AuthRepository>()
    whenever(authRepository.currentUser).thenReturn(currentUser)
    whenever(authRepository.currentUserId).thenReturn(USER_ID)
    imageCompressor = mock()
    profileRepository = mock()
    profilePictureRepository = mock()
    runBlocking {
      whenever(imageCompressor.compress(any()))
          .thenReturn(Result.failure(ProfilePictureException(ProfilePictureError.INVALID_IMAGE)))
      whenever(profileRepository.getProfile(USER_ID))
          .thenReturn(Result.success(UserProfile(uid = USER_ID, profilePictureUrl = PICTURE_URL)))
      whenever(profileRepository.updateProfilePictureUrl(USER_ID, null))
          .thenReturn(Result.success(Unit))
      whenever(profilePictureRepository.deleteProfilePictures(USER_ID))
          .thenReturn(Result.success(Unit))
    }
    val viewModel =
        SettingsViewModel(
            authRepository,
            profileRepository,
            profilePictureRepository,
            imageCompressor,
        )
    restorationTester.setContent { SettingsScreen(viewModel = viewModel) }
  }

  /** Signs in a user who has an uploaded picture, then chooses the menu's remove item. */
  private fun chooseRemovePhoto() {
    currentUser.value = UserAccount(uid = USER_ID, email = null, displayName = null)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.EDIT_PICTURE_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMOVE_PROFILE_PICTURE_BUTTON)
        .performClick()
  }

  /** Checks that no stored file was deleted and the profile was left as it was. */
  private fun verifyNothingRemoved() {
    verifyBlocking(profilePictureRepository, never()) { deleteProfilePictures(any()) }
    verifyBlocking(profileRepository, never()) { updateProfilePictureUrl(any(), any()) }
  }

  /** Chooses the menu's change item and returns the picker request the system would receive. */
  private fun chooseUploadPhotoAndGetPickerRequest(): Intent {
    composeTestRule.onNodeWithTag(SettingsScreenTestTags.EDIT_PICTURE_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.CHANGE_PROFILE_PICTURE_BUTTON)
        .performClick()
    return checkNotNull(shadowOf(composeTestRule.activity).nextStartedActivityForResult).intent
  }

  /** The error message the screen shows when a picture change fails, in the device language. */
  private fun uploadFailedMessage() =
      context.getString(SettingsError.UPLOAD_PICTURE_FAILED.toMessageRes())

  /** Choosing "Change profile picture" opens the picker once, for images only. */
  @Test
  fun uploadPhoto_opensThePickerForImagesOnly() {
    val request = chooseUploadPhotoAndGetPickerRequest()

    assertEquals("image/*", request.type)
  }

  /** The chosen image reaches the ViewModel as its URI string, and the change goes ahead. */
  @Test
  fun pickedImage_isHandedToTheViewModelAsAString() {
    val request = chooseUploadPhotoAndGetPickerRequest()

    shadowOf(composeTestRule.activity)
        .receiveResult(request, Activity.RESULT_OK, Intent().setData(Uri.parse(PICKED_URI)))

    // The failing compression ends the change with the error message, which the screen shows.
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText(uploadFailedMessage()).fetchSemanticsNodes().isNotEmpty()
    }
    verifyBlocking(imageCompressor) { compress(PICKED_URI) }
  }

  /** A picker closed without a choice changes nothing: no compression and no error. */
  @Test
  fun closedPicker_changesNothing() {
    val request = chooseUploadPhotoAndGetPickerRequest()

    shadowOf(composeTestRule.activity).receiveResult(request, Activity.RESULT_CANCELED, null)
    composeTestRule.waitForIdle()

    verifyBlocking(imageCompressor, never()) { compress(any()) }
    assertEquals(
        0,
        composeTestRule.onAllNodesWithText(uploadFailedMessage()).fetchSemanticsNodes().size,
    )
  }

  /** Choosing "Remove profile picture" only asks; nothing is removed yet. */
  @Test
  fun removePhoto_asksForConfirmationBeforeRemovingAnything() {
    chooseRemovePhoto()

    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_remove_picture_dialog_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.settings_remove_picture_dialog_message))
        .assertIsDisplayed()
    verifyNothingRemoved()
  }

  /** Confirming closes the dialog, removes the picture and shows the default avatar. */
  @Test
  fun confirmedRemoval_removesThePicture() {
    chooseRemovePhoto()

    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_CONFIRM_BUTTON)
        .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_DIALOG).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.DEFAULT_AVATAR_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
    verifyBlocking(profilePictureRepository) { deleteProfilePictures(USER_ID) }
    verifyBlocking(profileRepository) { updateProfilePictureUrl(USER_ID, null) }
  }

  /** Cancelling closes the dialog and keeps the picture. */
  @Test
  fun cancelledRemoval_changesNothing() {
    chooseRemovePhoto()

    composeTestRule
        .onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_CANCEL_BUTTON)
        .performClick()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_DIALOG).assertDoesNotExist()
    verifyNothingRemoved()
  }

  /** The question is still there after the screen is recreated, as on rotation. */
  @Test
  fun confirmationDialog_survivesRecreation() {
    chooseRemovePhoto()

    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_DIALOG).assertIsDisplayed()
  }

  /** The question is dropped when the picture it was about is no longer shown. */
  @Test
  fun confirmationDialog_closesWhenThePictureChanges() {
    chooseRemovePhoto()

    currentUser.value = null
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SettingsScreenTestTags.REMOVE_PICTURE_DIALOG).assertDoesNotExist()
    verifyNothingRemoved()
  }

  private companion object {
    const val PICTURE_URL = "https://example.test/avatar.jpg"
    const val USER_ID = "user123"
    const val PICKED_URI = "content://media/picker/1"
  }
}
