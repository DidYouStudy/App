// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.EventTextLimits
import com.android.sample.model.event.SubjectCatalogFirestoreMapper
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.location.CampusLocationFilter
import com.android.sample.model.location.CampusLocationRepository
import com.android.sample.model.location.CampusLocationRepositoryProvider
import com.android.sample.model.preferences.OnboardingStore
import com.android.sample.model.preferences.OnboardingStoreProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.SubjectKey
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Most subjects the student can have in the Preferences list (guards against malicious input). */
internal const val MAX_SUBJECTS = 50

/** Longest subject name accepted when adding a subject by hand. */
internal const val MAX_SUBJECT_LENGTH = EventTextLimits.SUBJECT

/** One row of the "Choose subjects to track" section: a subject and whether it is tracked. */
data class TrackedSubjectItem(val spelling: String, val tracked: Boolean)

sealed interface PreferencesUiState {
  object Loading : PreferencesUiState

  data class Success(val preferences: UserPreferences) : PreferencesUiState

  /** Loading or saving failed; the screen shows the message for [error] and a Retry button. */
  data class Error(val error: PreferencesError) : PreferencesUiState
}

class PreferencesViewModel(
    private val repository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val onboardingStore: OnboardingStore = OnboardingStoreProvider.getStore(),
    private val campusLocationRepository: CampusLocationRepository? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow<PreferencesUiState>(PreferencesUiState.Loading)
  val uiState: StateFlow<PreferencesUiState> = _uiState.asStateFlow()

  private val _isSaving = MutableStateFlow(false)
  /** True while a save is in flight; the screen disables Save so it cannot be sent twice. */
  val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
  private val _locationSearchResults = MutableStateFlow<List<CampusLocation>>(emptyList())
  /** Campus locations currently matching the preferred-location search query. */
  val locationSearchResults: StateFlow<List<CampusLocation>> = _locationSearchResults.asStateFlow()
  private var locationSearchJob: Job? = null
  private var userId: String? = null

  /** Decisions as last stored; the base the unsaved [edits] are applied to. */
  private val storedDecisions = MutableStateFlow(SubjectDecisions())

  /** Unsaved changes to the subject list, by subject key; nothing is written until Save. */
  private val edits = MutableStateFlow<Map<String, TrackedSubjectItem>>(emptyMap())
  private var decisionsJob: Job? = null

  /** Subjects shown on screen (stored decisions plus unsaved edits), sorted ignoring case. */
  val subjects: StateFlow<List<TrackedSubjectItem>> =
      combine(storedDecisions, edits) { stored, edited -> mergeSubjects(stored, edited).values }
          .map { items -> items.sortedWith(compareBy { it.spelling.lowercase(Locale.ROOT) }) }
          .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  /** True when the subject list differs from what is stored, so Save has something to write. */
  val hasSubjectChanges: StateFlow<Boolean> =
      edits.map { it.isNotEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

  private val _subjectsSaveFailed = MutableStateFlow(false)
  /** True after saving the subjects failed; cleared by the next edit or a successful save. */
  val subjectsSaveFailed: StateFlow<Boolean> = _subjectsSaveFailed.asStateFlow()

  init {
    viewModelScope.launch {
      authRepository.currentUser.collect { user ->
        if (user?.uid != userId) resetSubjects()
        userId = user?.uid
        if (user == null) {
          _uiState.value = PreferencesUiState.Error(PreferencesError.NO_SIGNED_IN_USER)
        } else {
          loadPreferences()
          observeSubjects(user.uid)
        }
      }
    }
  }

  /** Follows the stored decisions of [ownerId]; a failed read keeps the last known decisions. */
  private fun observeSubjects(ownerId: String) {
    decisionsJob?.cancel()
    decisionsJob = viewModelScope.launch {
      trackedSubjectRepository.observeDecisions(ownerId).collect { result ->
        result
            .onSuccess { storedDecisions.value = it }
            .onFailure { Log.w(TAG, "Failed to observe subject decisions", it) }
      }
    }
  }

  /** Forgets the subjects of the previous user, including their unsaved edits. */
  private fun resetSubjects() {
    storedDecisions.value = SubjectDecisions()
    edits.value = emptyMap()
    _subjectsSaveFailed.value = false
  }

  /**
   * Adds [name] to the subject list as tracked, or marks it tracked if it exists already (ignoring
   * case and surrounding whitespace). Nothing is stored until Save.
   *
   * @return false when nothing changed: [name] is blank or longer than [MAX_SUBJECT_LENGTH], or the
   *   list already holds [MAX_SUBJECTS] subjects and [name] would be a new one.
   */
  fun addSubject(name: String): Boolean {
    val spelling = name.trim()
    if (spelling.isEmpty() || spelling.length > MAX_SUBJECT_LENGTH) return false
    val current = currentSubjects()
    val existing = current[SubjectKey.of(spelling)]
    if (existing == null && current.size >= MAX_SUBJECTS) return false
    stageSubject(TrackedSubjectItem(existing?.spelling ?: spelling, tracked = true))
    return true
  }

  /** Flips whether [spelling] is tracked; unknown subjects are ignored. Not stored until Save. */
  fun toggleSubject(spelling: String) {
    val item = currentSubjects()[SubjectKey.of(spelling)] ?: return
    stageSubject(item.copy(tracked = !item.tracked))
  }

  /** Current subjects (stored decisions plus unsaved edits) by subject key. */
  private fun currentSubjects() = mergeSubjects(storedDecisions.value, edits.value)

  /** Records [item] as an edit, or drops the edit when it matches what is stored. */
  private fun stageSubject(item: TrackedSubjectItem) {
    val key = SubjectKey.of(item.spelling)
    val stored = storedDecisions.value.decisions[key]
    // The spelling never changes here (see addSubject), so only the flag tells an edit apart.
    val unchanged = stored != null && stored.tracked == item.tracked
    edits.update { if (unchanged) it - key else it + (key to item) }
    _subjectsSaveFailed.value = false
  }

  /**
   * Writes the unsaved subject edits.
   *
   * @return true when there was nothing to write or the write succeeded.
   */
  private suspend fun saveSubjectEdits(ownerId: String): Boolean {
    val pending = edits.value
    if (pending.isEmpty()) return true
    val decisions = pending.values.associate { it.spelling to it.tracked }
    return trackedSubjectRepository
        .saveDecisions(ownerId, decisions)
        .onSuccess { _subjectsSaveFailed.value = false }
        .onFailure {
          Log.w(TAG, "Failed to save subject decisions", it)
          _subjectsSaveFailed.value = true
        }
        .isSuccess
  }

  fun loadPreferences() {
    val currentUserId = userId ?: return
    viewModelScope.launch {
      _uiState.value = PreferencesUiState.Loading
      repository
          .getPreferences(currentUserId)
          .onSuccess { prefs ->
            _uiState.value =
                // Fallback to default preferences if none exist for the user
                PreferencesUiState.Success(prefs ?: UserPreferences(userId = currentUserId))
          }
          .onFailure { exception ->
            // Users see only the translated message; the cause goes to the log for debugging.
            Log.w(TAG, "Failed to load preferences", exception)
            _uiState.value = PreferencesUiState.Error(PreferencesError.LOAD_FAILED)
          }
    }
  }

  /**
   * Searches campus locations for preferred locations, preserving the query exactly as entered.
   *
   * Blank queries clear results without calling the repository.
   */
  fun searchLocations(query: String) {
    locationSearchJob?.cancel()
    if (query.isBlank() || campusLocationRepository == null) {
      _locationSearchResults.value = emptyList()
      return
    }
    locationSearchJob = viewModelScope.launch {
      val result = campusLocationRepository.search(CampusLocationFilter(query = query))
      ensureActive()
      _locationSearchResults.value = result.getOrDefault(emptyList())
    }
  }

  /** Cancels any location search and clears the results visible to the preferences dialog. */
  fun clearLocationSearch() {
    locationSearchJob?.cancel()
    _locationSearchResults.value = emptyList()
  }

  /**
   * Saves the unsaved subject edits and then [updated], and calls [onSuccess] once both are
   * persisted.
   *
   * If the subjects cannot be saved nothing else is written, [subjectsSaveFailed] turns true and
   * the edits are kept so Save can be tried again.
   *
   * Calls made while a previous save is still in flight are ignored, so rapid taps on Save write
   * once and navigate once.
   */
  fun updatePreferences(updated: UserPreferences, onSuccess: () -> Unit = {}) {
    if (_isSaving.value) return
    _isSaving.value = true
    viewModelScope.launch {
      try {
        if (!saveSubjectEdits(updated.userId)) return@launch
        repository
            .savePreferences(updated)
            .onSuccess {
              edits.value = emptyMap()
              onboardingStore.setCompletedOnboarding(updated.userId, true)
              _uiState.value = PreferencesUiState.Success(updated)
              onSuccess()
            }
            .onFailure { exception ->
              // Users see only the translated message; the cause goes to the log for debugging.
              Log.w(TAG, "Failed to save preferences", exception)
              _uiState.value = PreferencesUiState.Error(PreferencesError.SAVE_FAILED)
            }
      } finally {
        // Re-enable Save even if the save was cancelled or threw.
        _isSaving.value = false
      }
    }
  }

  private companion object {
    const val TAG = "PreferencesViewModel"

    /** Stored decisions overlaid with unsaved [edits], by subject key. */
    fun mergeSubjects(
        stored: SubjectDecisions,
        edits: Map<String, TrackedSubjectItem>,
    ): Map<String, TrackedSubjectItem> =
        stored.decisions.mapValues { TrackedSubjectItem(it.value.spelling, it.value.tracked) } +
            edits
  }
}

/** Creates [PreferencesViewModel] instances with the application's repository contracts. */
class PreferencesViewModelFactory(
    private val repository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val onboardingStore: OnboardingStore? = null,
    private val campusLocationRepository: CampusLocationRepository? = null,
) : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == PreferencesViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return PreferencesViewModel(
        repository,
        authRepository,
        trackedSubjectRepository,
        onboardingStore ?: OnboardingStoreProvider.getStore(),
        campusLocationRepository,
    )
        as T
  }
}

/** Returns a preferences ViewModel backed by the application's repositories. */
@Composable
fun preferencesViewModel(): PreferencesViewModel {
  val context = androidx.compose.ui.platform.LocalContext.current
  return viewModel(
      factory =
          PreferencesViewModelFactory(
              PreferencesRepositoryProvider.getRepository(),
              AuthRepositoryProvider.getRepository(context),
              TrackedSubjectRepositoryProvider.getRepository(),
              OnboardingStoreProvider.getStore(context),
              CampusLocationRepositoryProvider.getRepository(context),
          ),
  )
}
