// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.settings

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.connectivity.ConnectivityObserver
import com.android.sample.model.connectivity.ConnectivityObserverProvider
import com.android.sample.model.connectivity.collectWhileObserved
import com.android.sample.model.connectivity.runOnlineWrite
import com.android.sample.model.profile.AndroidImageCompressor
import com.android.sample.model.profile.ImageCompressor
import com.android.sample.model.profile.ProfileException
import com.android.sample.model.profile.ProfilePictureRepository
import com.android.sample.model.profile.ProfilePictureRepositoryProvider
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.profile.UsernamePolicy
import com.android.sample.model.settings.AppSettings
import com.android.sample.model.settings.AppSettingsRepository
import com.android.sample.model.settings.AppSettingsRepositoryProvider
import com.android.sample.model.settings.InMemoryAppSettingsRepository
import com.android.sample.model.settings.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Holds UI state for the Settings screen.
 *
 * @property username Name to greet the user with, or null when none is known; the screen then shows
 *   the translated default name.
 * @property profilePictureUrl URL of the picture the user uploaded, or null without one.
 * @property isLoading Whether the profile is still loading.
 * @property isUploadingPicture Whether the profile picture is being changed: a new one prepared,
 *   uploaded and saved, or the current one removed.
 * @property error Failure to report to the user, or null when there is none.
 * @property usernameEdit State of the "Edit username" dialog, or null while it is closed.
 * @property isOffline Whether the device has no connection; the screen then shows the offline
 *   banner. Always false when the ViewModel has no connectivity observer.
 * @property email Google email of the signed-in user, or null when nobody is signed in or the
 *   account has no email.
 * @property appSettings Current device-local app settings (theme, reminders and timer feedback).
 */
data class SettingsUiState(
    val username: String? = null,
    val profilePictureUrl: String? = null,
    val isLoading: Boolean = false,
    val isUploadingPicture: Boolean = false,
    val error: SettingsError? = null,
    val usernameEdit: UsernameEditState? = null,
    val isOffline: Boolean = false,
    val email: String? = null,
    val appSettings: AppSettings = AppSettings(),
)

/**
 * Manages Settings screen state by observing the authenticated user and fetching their profile.
 *
 * Exposes profile information and actions like signing out and changing or removing the profile
 * picture. The username falls back to Google Auth values when the profile has none; the picture is
 * only the one saved in the profile, never the Google account photo. [connectivityObserver] drives
 * [SettingsUiState.isOffline] while [uiState] has a collector; with the default null nothing is
 * observed and the screen never shows the offline banner.The device-local app settings are read
 * from and written to [appSettingsRepository], and the signed-in user's email is exposed alongside
 * them.
 *
 * @param authRepository source of the signed-in user.
 * @param profileRepository reads the profile and saves or clears the picture URL in it.
 * @param profilePictureRepository stores and deletes the picture files.
 * @param imageCompressor turns a picked image into a small JPEG before the upload.
 * @param connectivityObserver reports whether the device is online, or null to skip the banner.
 * @param appSettingsRepository device-local settings (theme, reminders and timer feedback).
 */
class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val profilePictureRepository: ProfilePictureRepository,
    private val imageCompressor: ImageCompressor,
    private val connectivityObserver: ConnectivityObserver? = null,
    private val appSettingsRepository: AppSettingsRepository = InMemoryAppSettingsRepository(),
) : ViewModel() {

  private val _uiState =
      MutableStateFlow(
          SettingsUiState(isLoading = true, appSettings = appSettingsRepository.settings.value)
      )
  val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

  /** ID of the signed-in user, or null when nobody is signed in; target of username changes. */
  private var currentUserId: String? = null

  /**
   * ID of the account whose profile the state shows, or null before the first one or at sign-out.
   */
  private var observedUserId: String? = null

  init {
    observeConnectivityWhileObserved()
    observeAppSettings()
    viewModelScope.launch {
      try {
        authRepository.currentUser.collect { userAccount ->
          // safely prevent null pointer exception and stops the loading state
          currentUserId = userAccount?.uid
          if (userAccount == null) {
            observedUserId = null
            // Keep the connectivity indication: it does not depend on who is signed in.
            _uiState.update {
              SettingsUiState(
                  isLoading = false,
                  isOffline = it.isOffline,
                  appSettings = it.appSettings,
              )
            }
            return@collect
          }

          _uiState.update { it.copy(email = userAccount.email) }

          val profileResult = profileRepository.getProfile(userAccount.uid)
          val profile = profileResult.getOrNull()

          val username =
              profile?.username?.takeIf { it.isNotBlank() }
                  ?: userAccount.displayName?.takeIf { it.isNotBlank() }
                  ?: userAccount.email?.substringBefore("@")

          // Only an uploaded picture is shown, so the user sees what classmates see.
          val pictureUrl = profile?.profilePictureUrl?.takeIf { it.isNotBlank() }

          // Another account replacing the shown one does not inherit its picture upload: that
          // upload's result is discarded when it arrives (see onPictureSelected), so the indicator
          // must not wait for it. The first account seen is not a replacement: a pick made before
          // the profile loaded is still its own.
          val previousUserId = observedUserId
          val accountReplaced = previousUserId != null && previousUserId != userAccount.uid
          observedUserId = userAccount.uid

          _uiState.update {
            it.copy(
                username = username,
                profilePictureUrl = pictureUrl,
                email = userAccount.email,
                isLoading = false,
                isUploadingPicture = it.isUploadingPicture && !accountReplaced,
                error = null,
            )
          }
        }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // Users see only the translated message; the cause goes to the log for debugging.
        Log.w(TAG, "Failed to load the user profile", exception)
        _uiState.update { it.copy(isLoading = false, error = SettingsError.LOAD_PROFILE_FAILED) }
      }
    }
  }

  /** Keeps [SettingsUiState.appSettings] in sync with the [appSettingsRepository]. */
  private fun observeAppSettings() {
    viewModelScope.launch {
      appSettingsRepository.settings.collect { settings ->
        _uiState.update { it.copy(appSettings = settings) }
      }
    }
  }

  /** Saves the appearance chosen by the user; the whole app follows it immediately. */
  fun onThemeModeChange(mode: ThemeMode) = appSettingsRepository.setThemeMode(mode)

  /** Saves whether study-session reminders are turned on. */
  fun onNotificationsEnabledChange(enabled: Boolean) =
      appSettingsRepository.setNotificationsEnabled(enabled)

  /**
   * Saves how many minutes before a session the reminder is due.
   *
   * @param minutes Lead time in minutes; 0 means at the start.
   */
  fun onReminderLeadMinutesChange(minutes: Int) =
      appSettingsRepository.setReminderLeadMinutes(minutes)

  /** Saves whether the study timer plays a sound when it ends. */
  fun onTimerSoundEnabledChange(enabled: Boolean) =
      appSettingsRepository.setTimerSoundEnabled(enabled)

  /** Saves whether the device vibrates when the study timer ends. */
  fun onTimerVibrationEnabledChange(enabled: Boolean) =
      appSettingsRepository.setTimerVibrationEnabled(enabled)

  /**
   * Tracks whether the device is offline, only while the UI state has an active observer.
   *
   * The observer emits the current connectivity as soon as collection starts, so returning to the
   * screen never shows an outdated banner. Nothing is collected when no [connectivityObserver] was
   * provided.
   */
  private fun observeConnectivityWhileObserved() {
    val observer = connectivityObserver ?: return
    viewModelScope.launch {
      observer.collectWhileObserved(_uiState.subscriptionCount) { isOnline ->
        _uiState.update { it.copy(isOffline = !isOnline) }
      }
    }
  }

  /** Initiates sign-out via the authentication repository and reports successful completion. */
  fun signOut(onSuccess: () -> Unit = {}) {
    viewModelScope.launch {
      try {
        authRepository.signOut()
        onSuccess()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        // Users see only the translated message; the cause goes to the log for debugging.
        Log.w(TAG, "Failed to sign out", exception)
        _uiState.update { it.copy(error = SettingsError.SIGN_OUT_FAILED) }
      }
    }
  }

  /**
   * Replaces the signed-in user's profile picture with the image at [uri].
   *
   * The image is compressed, uploaded, and its URL saved in the profile, in that order; the state's
   * [SettingsUiState.profilePictureUrl] changes only once all three steps have succeeded. Does
   * nothing when [uri] is null (the user closed the picker without choosing), or while a previous
   * picture is still uploading. Any failure is reported as [SettingsError.UPLOAD_PICTURE_FAILED]
   * and the previous URL is kept. The same happens when the device goes offline, or the change
   * takes longer than the time limit of [runOnlineWrite].
   *
   * If the signed-in account changes during the upload (sign-out, or another account signing in),
   * the result belongs to the previous user and is not written to the state, which by then shows
   * someone else. The picture is still saved in the previous user's profile.
   *
   * @param uri location of the picked image, or null when nothing was picked.
   */
  fun onPictureSelected(uri: String?) {
    if (uri == null) return
    changePicture(SettingsError.UPLOAD_PICTURE_FAILED) { userId -> uploadPicture(userId, uri) }
  }

  /**
   * Removes the signed-in user's profile picture; to be called once the user has confirmed it.
   *
   * The state's [SettingsUiState.profilePictureUrl] becomes null once the files are deleted and the
   * profile is cleared. Does nothing while a picture change is still running. Any failure is
   * reported as [SettingsError.REMOVE_PICTURE_FAILED] and the URL is kept, so calling this again
   * finishes the removal. Going offline, the time limit and account changes are handled as in
   * [onPictureSelected].
   */
  fun onRemovePicture() {
    changePicture(SettingsError.REMOVE_PICTURE_FAILED) { userId ->
      // On success the state shows no picture.
      removePicture(userId).map { null }
    }
  }

  /**
   * Runs [change], a write to the signed-in user's profile picture, while the state shows it as in
   * progress. Does nothing while a previous change is still running.
   *
   * The write is bounded by [runOnlineWrite], so it also fails when the device goes offline or it
   * takes too long. Any failure, whether returned or thrown, is reported as [failureError] and the
   * previous URL is kept; so is it when nobody is signed in. If the signed-in account changes
   * during the write, the result belongs to the previous user and is not written to the state.
   *
   * @param failureError the error shown when the change fails.
   * @param change the write for the given user ID; returns the URL the state shows once it
   *   succeeds, or null for no picture.
   */
  private fun changePicture(
      failureError: SettingsError,
      change: suspend (userId: String) -> Result<String?>,
  ) {
    if (_uiState.value.isUploadingPicture) return
    val userId = authRepository.currentUserId
    if (userId == null) {
      _uiState.update { it.copy(error = failureError) }
      return
    }
    _uiState.update { it.copy(isUploadingPicture = true) }
    viewModelScope.launch {
      // Bounded, so an offline or stalled write cannot keep the spinner running.
      val result =
          runOnlineWrite(connectivityObserver) {
            try {
              change(userId)
            } catch (exception: CancellationException) {
              throw exception
            } catch (exception: Exception) {
              // The steps should return their failures; one that throws must not crash the app.
              Result.failure(exception)
            }
          }
      // Users see only the translated message; the cause goes to the log for debugging.
      result.exceptionOrNull()?.let { Log.w(TAG, "Failed to change the profile picture", it) }
      if (authRepository.currentUserId != userId) return@launch
      _uiState.update { state ->
        result.fold(
            onSuccess = { url ->
              state.copy(profilePictureUrl = url, isUploadingPicture = false, error = null)
            },
            onFailure = { state.copy(isUploadingPicture = false, error = failureError) },
        )
      }
    }
  }

  /**
   * Compresses the image, uploads it and saves its URL in the profile, stopping at the first
   * failure. The current URL is read from the profile just before uploading, not taken from the
   * screen, as [ProfilePictureRepository.uploadProfilePicture] requires.
   *
   * @param userId authentication ID of the user whose picture is replaced.
   * @param uri location of the picked image.
   * @return the new picture URL, or the failure a step returned; what a step throws is left to
   *   [changePicture].
   * @throws CancellationException when the coroutine is cancelled, also by the time limit.
   */
  private suspend fun uploadPicture(userId: String, uri: String): Result<String> {
    val jpegBytes =
        imageCompressor.compress(uri).getOrElse {
          return Result.failure(it)
        }
    // By userId, not from the screen, which may show another account by now.
    val profile =
        profileRepository.getProfile(userId).getOrElse {
          return Result.failure(it)
        }
    val currentUrl = profile?.profilePictureUrl
    val url =
        profilePictureRepository.uploadProfilePicture(userId, jpegBytes, currentUrl).getOrElse {
          return Result.failure(it)
        }
    return profileRepository.updateProfilePictureUrl(userId, url).map { url }
  }

  /**
   * Deletes the stored pictures, then clears the URL in the profile, stopping at the first failure.
   *
   * The files go first. If clearing the URL then fails, the profile still points to a deleted file,
   * which screens show as their fallback. Calling this again finishes the removal, because deleting
   * files that are already gone succeeds.
   *
   * @param userId authentication ID of the user whose picture is removed.
   * @return success once both are done, or the failure a step returned; what a step throws is left
   *   to [changePicture].
   * @throws CancellationException when the coroutine is cancelled, also by the time limit.
   */
  private suspend fun removePicture(userId: String): Result<Unit> {
    profilePictureRepository.deleteProfilePictures(userId).getOrElse {
      return Result.failure(it)
    }
    // A null URL is how a profile says it has no picture, as when it was created.
    return profileRepository.updateProfilePictureUrl(userId, null)
  }

  /** Opens the "Edit username" dialog pre-filled with the current username. */
  fun openUsernameEditor() {
    val state = _uiState.value
    if (currentUserId == null || state.isLoading) return
    _uiState.update { it.copy(usernameEdit = editState(state.username.orEmpty(), state.username)) }
  }

  /** Closes the "Edit username" dialog without saving, unless a save is in progress. */
  fun dismissUsernameEditor() {
    _uiState.update { state ->
      if (state.usernameEdit?.isSaving == true) state else state.copy(usernameEdit = null)
    }
  }

  /**
   * Updates the text typed in the dialog and re-validates it. Leading whitespace is dropped and the
   * text is capped at [UsernamePolicy.MAX_LENGTH], so spaces never use up the limit. Ignored while
   * a save is running.
   */
  fun onUsernameInputChange(input: String) {
    _uiState.update { state ->
      val edit = state.usernameEdit
      if (edit == null || edit.isSaving) state
      else
          state.copy(
              usernameEdit =
                  editState(input.trimStart().take(UsernamePolicy.MAX_LENGTH), state.username)
          )
    }
  }

  /**
   * Saves the typed username through [ProfileRepository.updateUsername].
   *
   * On success Settings shows the returned username and the dialog closes; on failure the dialog
   * stays open with the matching [UsernameError]. Does nothing when [UsernameEditState.canSave] is
   * false.
   */
  fun saveUsername() {
    val userId = currentUserId ?: return
    val edit = _uiState.value.usernameEdit ?: return
    if (!edit.canSave) return
    _uiState.update { it.copy(usernameEdit = edit.copy(isSaving = true, canSave = false)) }
    viewModelScope.launch {
      val result =
          try {
            profileRepository.updateUsername(userId, edit.input.trim())
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            Result.failure(exception)
          }
      // The user may have signed out while the request was running; drop the stale result.
      if (currentUserId != userId) return@launch
      result
          .onSuccess { profile ->
            _uiState.update { it.copy(username = profile.username, usernameEdit = null) }
          }
          .onFailure { exception ->
            Log.w(TAG, "Failed to update the username", exception)
            val error =
                (exception as? ProfileException)?.error?.toUsernameError() ?: UsernameError.FAILURE
            _uiState.update {
              it.copy(
                  usernameEdit =
                      edit.copy(
                          isSaving = false,
                          error = error,
                          // A storage failure or a lost connection may be temporary, so the same
                          // name can be retried; the other errors need a different name.
                          canSave =
                              error == UsernameError.FAILURE || error == UsernameError.OFFLINE,
                      )
              )
            }
          }
    }
  }

  /** Builds the dialog state for [input]: local validation error and whether Save is enabled. */
  private fun editState(input: String, currentUsername: String?): UsernameEditState {
    val error = validateUsernameInput(input)
    val trimmed = input.trim()
    return UsernameEditState(
        input = input,
        error = error,
        canSave = error == null && trimmed.isNotEmpty() && trimmed != currentUsername,
    )
  }

  /** Clears any active error message. */
  fun clearError() {
    _uiState.update { it.copy(error = null) }
  }

  private companion object {
    const val TAG = "SettingsViewModel"
  }
}

/** Supplies the injected repositories when Android creates the settings ViewModel. */
class SettingsViewModelFactory(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val profilePictureRepository: ProfilePictureRepository,
    private val imageCompressor: ImageCompressor,
    private val connectivityObserver: ConnectivityObserver? = null,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModelProvider.Factory {
  /**
   * Creates a SettingsViewModel and rejects unrelated ViewModel types rather than casting blindly.
   */
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == SettingsViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return SettingsViewModel(
        authRepository,
        profileRepository,
        profilePictureRepository,
        imageCompressor,
        connectivityObserver,
        appSettingsRepository,
    )
        as T
  }
}

/**
 * Returns the [SettingsViewModel] of the current ViewModel owner (Activity or navigation entry),
 * backed by the app's shared repository. The SettingsScreen uses this as their default.
 */
@Composable
fun settingsViewModel(): SettingsViewModel {
  val context = LocalContext.current
  val connectivityObserver = remember(context) { ConnectivityObserverProvider.getObserver(context) }
  return viewModel(
      factory =
          SettingsViewModelFactory(
              authRepository = AuthRepositoryProvider.getRepository(context),
              profileRepository = ProfileRepositoryProvider.getRepository(),
              profilePictureRepository = ProfilePictureRepositoryProvider.getRepository(context),
              connectivityObserver = connectivityObserver,
              imageCompressor = AndroidImageCompressor(context),
              appSettingsRepository = AppSettingsRepositoryProvider.getRepository(context),
          )
  )
}
