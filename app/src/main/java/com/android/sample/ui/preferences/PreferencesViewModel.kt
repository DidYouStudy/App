// Co-authored-by: OpenAI Codex
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Claude Sonnet 5.5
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
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.location.CampusLocationFilter
import com.android.sample.model.location.CampusLocationRepository
import com.android.sample.model.location.CampusLocationRepositoryProvider
import com.android.sample.model.notification.SessionNotificationResync
import com.android.sample.model.preferences.OnboardingStore
import com.android.sample.model.preferences.OnboardingStoreProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.SubjectKey
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext

/** Most subjects the student can have in the Preferences list (guards against malicious input). */
internal const val MAX_SUBJECTS = 50

/** Longest subject name accepted when adding a subject by hand. */
internal const val MAX_SUBJECT_LENGTH = EventTextLimits.SUBJECT

/**
 * Priority shown for a tracked subject the student has not rated yet: the middle of the scale (3 on
 * the 1 to 5 scale). It is stored for that subject the next time the student taps Save.
 */
internal val DEFAULT_SUBJECT_PRIORITY =
    SubjectPriority((SubjectPriority.MIN + SubjectPriority.MAX) / 2)

/**
 * One row of the "Choose subjects to track" section.
 *
 * @property spelling Display name of the subject.
 * @property tracked Whether the student wants this subject tracked.
 * @property priority How important the student rates the subject: the unsaved choice if there is
 *   one, otherwise the stored priority, otherwise [DEFAULT_SUBJECT_PRIORITY]. It is kept while the
 *   subject is untracked, so tracking it again restores it, but only shown for tracked subjects.
 */
data class TrackedSubjectItem(
    val spelling: String,
    val tracked: Boolean,
    val priority: SubjectPriority = DEFAULT_SUBJECT_PRIORITY,
)

sealed interface PreferencesUiState {
  object Loading : PreferencesUiState

  data class Success(val preferences: UserPreferences) : PreferencesUiState

  /** Loading or saving failed; the screen shows the message for [error] and a Retry button. */
  data class Error(val error: PreferencesError) : PreferencesUiState
}

/**
 * Loads and saves the signed-in user's preferences and tracked subjects.
 *
 * @param notificationResync rebuilds the session notifications after a save that changes the break
 *   settings; null leaves them untouched.
 */
class PreferencesViewModel(
    private val repository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val onboardingStore: OnboardingStore = OnboardingStoreProvider.getStore(),
    private val campusLocationRepository: CampusLocationRepository? = null,
    private val notificationResync: SessionNotificationResync? = null,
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

  /**
   * Unsaved priorities chosen by the student, by subject key; nothing is written until Save. An
   * entry stays while its subject is untracked, so tracking it again restores the chosen value.
   */
  private val priorityEdits = MutableStateFlow<Map<String, SubjectPriority>>(emptyMap())

  /**
   * Stored subjects the student deleted, as spelling by subject key; nothing is deleted until Save.
   * A key stays here if the same name is added again, so the old entry and its priority are still
   * deleted and the added subject starts fresh.
   */
  private val removals = MutableStateFlow<Map<String, String>>(emptyMap())
  private var decisionsJob: Job? = null

  /**
   * Subjects shown on screen (stored decisions without the deleted ones, plus unsaved edits and
   * priorities), sorted ignoring case.
   */
  val subjects: StateFlow<List<TrackedSubjectItem>> =
      combine(storedDecisions, edits, priorityEdits, removals) { stored, edited, priorities, removed
            ->
            mergeSubjects(stored.without(removed.keys), edited, priorities).values
          }
          .map { items -> items.sortedWith(compareBy { it.spelling.lowercase(Locale.ROOT) }) }
          .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  /**
   * True when Save has something to write: a deleted subject, an edit of the subject list, a
   * priority picked for a tracked subject, or a tracked subject with no stored priority yet.
   *
   * The last case covers subjects tracked before priorities existed or by a schedule import. Their
   * card shows [DEFAULT_SUBJECT_PRIORITY], which only gets stored on Save, so Save stays enabled
   * until it has been. Untracked subjects never count, as their priority cannot be stored.
   */
  val hasSubjectChanges: StateFlow<Boolean> =
      combine(storedDecisions, edits, priorityEdits, removals) { stored, edited, priorities, removed
            ->
            val kept = stored.without(removed.keys)
            removed.isNotEmpty() ||
                edited.isNotEmpty() ||
                mergeSubjects(kept, edited, priorities).any { (key, item) ->
                  item.tracked && (key in priorities || kept.decisions[key]?.priority == null)
                }
          }
          .stateIn(viewModelScope, SharingStarted.Eagerly, false)

  private val _subjectsSaveFailed = MutableStateFlow(false)
  /**
   * True after saving the subjects or their priorities failed; cleared by the next edit or a
   * successful save.
   */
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

  /** Forgets the subjects of the previous user, including all their unsaved changes. */
  private fun resetSubjects() {
    storedDecisions.value = SubjectDecisions()
    edits.value = emptyMap()
    priorityEdits.value = emptyMap()
    removals.value = emptyMap()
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

  /**
   * Removes [spelling] from the subject list, along with its unsaved edits and priority; unknown
   * subjects are ignored. A stored subject is only deleted from storage on Save.
   *
   * @param spelling Spelling of the subject to delete, compared ignoring case and whitespace.
   */
  fun removeSubject(spelling: String) {
    val key = SubjectKey.of(spelling)
    val item = currentSubjects()[key] ?: return
    // A subject that was only added in the draft has nothing stored to delete.
    if (key in storedDecisions.value.decisions) removals.update { it + (key to item.spelling) }
    edits.update { it - key }
    priorityEdits.update { it - key }
    _subjectsSaveFailed.value = false
  }

  /**
   * Sets the priority of the tracked subject [spelling] in the draft; unknown and untracked
   * subjects are ignored. Nothing is stored until Save, and picking the stored priority again drops
   * the edit.
   *
   * @param spelling Spelling of the subject to rate, compared ignoring case and whitespace.
   * @param priority The priority the student picked.
   */
  fun setSubjectPriority(spelling: String, priority: SubjectPriority) {
    val key = SubjectKey.of(spelling)
    if (currentSubjects()[key]?.tracked != true) return
    val stored = keptDecisions().decisions[key]?.priority
    priorityEdits.update { if (priority == stored) it - key else it + (key to priority) }
    _subjectsSaveFailed.value = false
  }

  /** Stored decisions without the subjects the student deleted and has not saved yet. */
  private fun keptDecisions() = storedDecisions.value.without(removals.value.keys)

  /** Current subjects (kept decisions plus unsaved edits and priorities) by subject key. */
  private fun currentSubjects() = mergeSubjects(keptDecisions(), edits.value, priorityEdits.value)

  /** Records [item] as an edit, or drops the edit when it matches what is stored. */
  private fun stageSubject(item: TrackedSubjectItem) {
    val key = SubjectKey.of(item.spelling)
    val stored = keptDecisions().decisions[key]
    // The spelling never changes here (see addSubject), so only the flag tells an edit apart.
    val unchanged = stored != null && stored.tracked == item.tracked
    edits.update { if (unchanged) it - key else it + (key to item) }
    _subjectsSaveFailed.value = false
  }

  /**
   * Priorities to write on Save, by subject spelling: the priority the student picked for each
   * tracked subject, plus [DEFAULT_SUBJECT_PRIORITY] for each tracked subject that has no stored
   * priority yet and was not rated. Untracked subjects are left out, as they cannot be rated.
   */
  private fun pendingPriorities(): Map<String, SubjectPriority> {
    val stored = keptDecisions().decisions
    val picked = priorityEdits.value
    return currentSubjects()
        .mapNotNull { (key, item) ->
          if (!item.tracked) return@mapNotNull null
          val priority =
              picked[key] ?: DEFAULT_SUBJECT_PRIORITY.takeIf { stored[key]?.priority == null }
          priority?.let { item.spelling to it }
        }
        .toMap()
  }

  /**
   * Writes the unsaved subject changes: first the deletions, then the tracked flags, then the
   * priorities.
   *
   * The order matters: a deleted subject may have been added again, so it is deleted before it is
   * written, and [TrackedSubjectRepository.savePriority] only accepts subjects that are already
   * tracked. The first failure stops the save and keeps every change, so Save can be tried again.
   *
   * @return true when there was nothing to write or every write succeeded.
   */
  private suspend fun saveSubjectEdits(ownerId: String): Boolean {
    val removed = removals.value.values
    val pending = edits.value
    val priorities = pendingPriorities()
    if (removed.isNotEmpty()) {
      val deleted = trackedSubjectRepository.deleteSubjects(ownerId, removed)
      deleted.exceptionOrNull()?.let {
        Log.w(TAG, "Failed to delete subjects", it)
        _subjectsSaveFailed.value = true
        return false
      }
    }
    if (pending.isNotEmpty()) {
      val decisions = pending.values.associate { it.spelling to it.tracked }
      val saved = trackedSubjectRepository.saveDecisions(ownerId, decisions)
      saved.exceptionOrNull()?.let {
        Log.w(TAG, "Failed to save subject decisions", it)
        _subjectsSaveFailed.value = true
        return false
      }
    }
    for ((spelling, priority) in priorities) {
      val saved = trackedSubjectRepository.savePriority(ownerId, spelling, priority.value)
      saved.exceptionOrNull()?.let {
        Log.w(TAG, "Failed to save subject priority", it)
        _subjectsSaveFailed.value = true
        return false
      }
    }
    _subjectsSaveFailed.value = false
    return true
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
   * Saves the unsaved subject deletions, edits and priorities and then [updated], and calls
   * [onSuccess] once everything is persisted.
   *
   * The tracked flags are written before the priorities, and tracked subjects without a stored
   * priority get [DEFAULT_SUBJECT_PRIORITY]. If the subjects or their priorities cannot be saved
   * nothing else is written, [subjectsSaveFailed] turns true and the edits are kept so Save can be
   * tried again.
   *
   * Calls made while a previous save is still in flight are ignored, so rapid taps on Save write
   * once and navigate once.
   */
  fun updatePreferences(updated: UserPreferences, onSuccess: () -> Unit = {}) {
    if (_isSaving.value) return
    _isSaving.value = true
    val previous = (_uiState.value as? PreferencesUiState.Success)?.preferences
    viewModelScope.launch {
      try {
        if (!saveSubjectEdits(updated.userId)) return@launch
        repository
            .savePreferences(updated)
            .onSuccess {
              edits.value = emptyMap()
              priorityEdits.value = emptyMap()
              removals.value = emptyMap()
              onboardingStore.setCompletedOnboarding(updated.userId, true)
              _uiState.value = PreferencesUiState.Success(updated)
              onSuccess()
              if (breaksChanged(previous, updated)) {
                // Finishes even when onSuccess closes the screen and clears this ViewModel.
                withContext(NonCancellable) { notificationResync?.resync() }
              }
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

    /** Whether [updated] has other break settings than [previous]; true when [previous] is null. */
    fun breaksChanged(previous: UserPreferences?, updated: UserPreferences): Boolean =
        previous == null ||
            previous.breakFrequencyMinutes != updated.breakFrequencyMinutes ||
            previous.breakLengthMinutes != updated.breakLengthMinutes

    /** These decisions without the subjects whose key is in [keys]. */
    fun SubjectDecisions.without(keys: Set<String>) = SubjectDecisions(decisions - keys)

    /**
     * Stored decisions overlaid with unsaved [edits], by subject key. Each subject gets the
     * priority from [priorities] if the student picked one, else its stored priority, else
     * [DEFAULT_SUBJECT_PRIORITY].
     */
    fun mergeSubjects(
        stored: SubjectDecisions,
        edits: Map<String, TrackedSubjectItem>,
        priorities: Map<String, SubjectPriority>,
    ): Map<String, TrackedSubjectItem> =
        (stored.decisions.mapValues { TrackedSubjectItem(it.value.spelling, it.value.tracked) } +
                edits)
            .mapValues { (key, item) ->
              item.copy(
                  priority =
                      priorities[key] ?: stored.decisions[key]?.priority ?: DEFAULT_SUBJECT_PRIORITY
              )
            }
  }
}

/** Creates [PreferencesViewModel] instances with the application's repository contracts. */
class PreferencesViewModelFactory(
    private val repository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val onboardingStore: OnboardingStore? = null,
    private val campusLocationRepository: CampusLocationRepository? = null,
    private val notificationResync: SessionNotificationResync? = null,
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
        notificationResync,
    )
        as T
  }
}

/** Returns a preferences ViewModel backed by the application's repositories. */
@Composable
fun preferencesViewModel(): PreferencesViewModel {
  val context = androidx.compose.ui.platform.LocalContext.current
  val repository = PreferencesRepositoryProvider.getRepository()
  val authRepository = AuthRepositoryProvider.getRepository(context)
  return viewModel(
      factory =
          PreferencesViewModelFactory(
              repository,
              authRepository,
              TrackedSubjectRepositoryProvider.getRepository(),
              OnboardingStoreProvider.getStore(context),
              CampusLocationRepositoryProvider.getRepository(context),
              SessionNotificationResync(authRepository, preferences = repository),
          ),
  )
}
