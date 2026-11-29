// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.profile.DisplayProfileLookup
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.profile.lookupDisplayProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the profile button in the top bar shows of the signed-in user.
 *
 * @property userId ID of the signed-in user, or null when nobody is signed in; picks the color of
 *   the avatar's initial.
 * @property username name the avatar's initial is taken from, or null when none is known.
 * @property pictureUrl URL of the picture the user uploaded, or null without one.
 */
data class ProfileButtonUiState(
    val userId: String? = null,
    val username: String? = null,
    val pictureUrl: String? = null,
)

/**
 * Loads the signed-in user's username and picture for the profile button.
 *
 * The state is cleared as soon as the account changes or the user signs out, so the button never
 * shows the previous user. A read that fails keeps what is shown, so a network error does not
 * replace a known picture with the person icon. Only the latest read is applied: a result that
 * arrives after a newer read or an account change is dropped.
 *
 * @param authRepository source of the signed-in user.
 * @param profileRepository source of the username and picture.
 */
class ProfileButtonViewModel(
    authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProfileButtonUiState())
  val uiState: StateFlow<ProfileButtonUiState> = _uiState.asStateFlow()

  /** Number of the latest read or account change; a read applies its result only if it matches. */
  private var latestRequest = 0

  init {
    viewModelScope.launch {
      authRepository.currentUser
          .map { it?.uid }
          .distinctUntilChanged()
          .collect { userId ->
            latestRequest++
            _uiState.value = ProfileButtonUiState(userId = userId)
            if (userId != null) load(userId)
          }
    }
  }

  /**
   * Reads the signed-in user's profile again, for example after they changed their username or
   * picture. Does nothing when nobody is signed in.
   */
  fun refresh() {
    val userId = _uiState.value.userId ?: return
    load(userId)
  }

  /** Reads the profile of [userId] and shows it, unless a newer read or account change came. */
  private fun load(userId: String) {
    val request = ++latestRequest
    viewModelScope.launch {
      val lookup = profileRepository.lookupDisplayProfile(userId)
      if (request != latestRequest) return@launch
      _uiState.update { state ->
        when (lookup) {
          is DisplayProfileLookup.Found ->
              state.copy(username = lookup.username, pictureUrl = lookup.profilePictureUrl)
          DisplayProfileLookup.Missing -> state.copy(username = null, pictureUrl = null)
          DisplayProfileLookup.Unavailable -> state
        }
      }
    }
  }
}

/** Supplies the repositories when Android creates the [ProfileButtonViewModel]. */
class ProfileButtonViewModelFactory(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModelProvider.Factory {
  /** Creates a [ProfileButtonViewModel] and rejects other ViewModel types. */
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == ProfileButtonViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return ProfileButtonViewModel(authRepository, profileRepository) as T
  }
}

/**
 * Returns the [ProfileButtonViewModel] of the current ViewModel owner, backed by the app's shared
 * repositories. Called outside the navigation graph, it lives as long as the Activity, so every
 * screen's profile button shows the same state.
 */
@Composable
fun profileButtonViewModel(): ProfileButtonViewModel {
  // The application context lives as long as the process, so the ViewModel never holds an Activity.
  val context = LocalContext.current.applicationContext
  return viewModel(
      factory =
          ProfileButtonViewModelFactory(
              authRepository = AuthRepositoryProvider.getRepository(context),
              profileRepository = ProfileRepositoryProvider.getRepository(),
          )
  )
}
