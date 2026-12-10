// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.event.applyTextLimit
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogLimits
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.studylog.StudyLogTarget
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Failure categories shown on the Session comment screen. */
enum class SessionCommentError {
  /** Nobody is signed in, so there is no study log to read or write. */
  NO_SIGNED_IN_USER,
  /** The event or its study log could not be read. Saving stays disabled. */
  LOAD_FAILED,
  /** The comment could not be saved. The draft is kept so the user can retry. */
  SAVE_FAILED,
}

/**
 * UI state of the Session comment screen.
 *
 * @property isLoading true until the event and the first study log emission are read.
 * @property subject subject of the event, or null when it has none.
 * @property startsAt planned start of the event, or null before it is loaded.
 * @property endsAt planned end of the event, or null before it is loaded.
 * @property focusedSeconds recorded focus time in closed intervals, or null when nothing was
 *   recorded (no log, or no closed interval).
 * @property plannedSeconds planned duration of the event.
 * @property savedComment the comment currently stored, or "" when there is none.
 * @property draft the text in the field.
 * @property isSaving true while a save is in flight.
 * @property loadError why the screen could not load, or null.
 * @property saveError why the last save failed, or null.
 * @property isSaved one-shot flag set after a successful save, cleared by
 *   [SessionCommentViewModel.onSavedHandled].
 */
data class SessionCommentUiState(
    val isLoading: Boolean = true,
    val subject: String? = null,
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
    val focusedSeconds: Long? = null,
    val plannedSeconds: Long = 0,
    val savedComment: String = "",
    val draft: String = "",
    val isSaving: Boolean = false,
    val loadError: SessionCommentError? = null,
    val saveError: SessionCommentError? = null,
    val isSaved: Boolean = false,
    /** True after a dictated phrase was cut at the comment limit, until the screen says so. */
    val isDictationTruncated: Boolean = false,
) {
  /** True when the trimmed draft differs from the trimmed saved comment. */
  val hasUnsavedChanges: Boolean
    get() = draft.trim() != savedComment.trim()

  /** True when the screen is loaded, not saving, and the draft has unsaved changes. */
  val canSave: Boolean
    get() = !isLoading && loadError == null && !isSaving && hasUnsavedChanges
}

/**
 * ViewModel of the Session comment screen: loads a personal event and its study log, edits the
 * comment draft, and saves it through [StudyLogRepository].
 *
 * @param authRepository source of the signed-in user.
 * @param eventsRepository source of the personal event (subject, planned times).
 * @param studyLogRepository source of the focus time and comment, and target of the save.
 */
class SessionCommentViewModel(
    private val authRepository: AuthRepository,
    private val eventsRepository: EventsRepository,
    private val studyLogRepository: StudyLogRepository,
) : ViewModel() {

  /** Owner and study log target captured when the session loads. */
  private data class LoadedSession(val ownerId: String, val target: StudyLogTarget)

  private val _uiState = MutableStateFlow(SessionCommentUiState())
  /** Current state of the Session comment screen. */
  val uiState: StateFlow<SessionCommentUiState> = _uiState.asStateFlow()
  private var selectedEventId: String? = null
  private var loadJob: Job? = null
  private var saveJob: Job? = null
  private var loadedSession: LoadedSession? = null

  /**
   * Loads the event with [eventId] and starts observing its study log. Repeated calls are ignored.
   */
  fun load(eventId: String) {
    if (selectedEventId == eventId) return
    selectedEventId = eventId
    loadJob?.cancel()
    saveJob?.cancel()
    loadedSession = null
    _uiState.value = SessionCommentUiState()

    loadJob = viewModelScope.launch {
      try {
        val ownerId = authRepository.currentUser.first()?.uid
        // The repositories only promise a Flow or a suspend call, which may not check
        // cancellation: drop results that arrive after load() moved to another event.
        ensureActive()
        if (ownerId == null) {
          showLoadError(SessionCommentError.NO_SIGNED_IN_USER)
          return@launch
        }
        val event = eventsRepository.getEvent(ownerId, eventId).getOrThrow()
        ensureActive()
        showEvent(ownerId, event)

        var isFirstLog = true
        studyLogRepository.observeLog(ownerId, eventId).collect { result ->
          ensureActive() // Same guard: a late emission of the previous event is dropped.
          result.fold(
              onSuccess = { log ->
                applyLog(log, isFirstLog)
                isFirstLog = false
              },
              onFailure = { failure ->
                if (failure is CancellationException) throw failure
                Log.w(TAG, "Failed to observe the study log", failure)
                showLoadError(SessionCommentError.LOAD_FAILED)
              },
          )
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (exception: Exception) {
        ensureActive()
        Log.w(TAG, "Failed to load the session comment", exception)
        showLoadError(SessionCommentError.LOAD_FAILED)
      }
    }
  }

  /** Stores the save target and publishes the event details. */
  private fun showEvent(ownerId: String, event: PersonalEvent) {
    val details = event.details
    loadedSession =
        LoadedSession(
            ownerId = ownerId,
            target =
                StudyLogTarget(
                    eventId = event.id,
                    eventType = details.type,
                    subject = details.subject,
                    plannedStart = details.startsAt,
                    plannedEnd = details.endsAt,
                ),
        )
    _uiState.update {
      it.copy(
          subject = details.subject,
          startsAt = details.startsAt,
          endsAt = details.endsAt,
          plannedSeconds = Duration.between(details.startsAt, details.endsAt).seconds,
      )
    }
  }

  /** Publishes the latest study log while preserving edited drafts after the first load. */
  private fun applyLog(log: StudyLog?, isFirstLog: Boolean) {
    val focusedSeconds =
        log?.takeIf { it.intervals.any { interval -> interval.endedAt != null } }?.studiedSeconds
    val savedComment = log?.comment.orEmpty()
    _uiState.update {
      it.copy(
          focusedSeconds = focusedSeconds,
          savedComment = savedComment,
          draft = if (isFirstLog || !it.hasUnsavedChanges) savedComment else it.draft,
          isLoading = false,
      )
    }
  }

  /** Ends loading and publishes the cause of the failure. */
  private fun showLoadError(error: SessionCommentError) {
    _uiState.update { it.copy(isLoading = false, loadError = error) }
  }

  /** Replaces the draft with [text], capped at the comment limit, and clears a save error. */
  fun onDraftChange(text: String) {
    _uiState.update {
      it.copy(draft = applyTextLimit(it.draft, text, StudyLogLimits.COMMENT), saveError = null)
    }
  }

  /**
   * Appends [spoken] text up to the comment limit, and flags
   * [SessionCommentUiState.isDictationTruncated] when part of it did not fit. Ignored while saving.
   */
  fun onDictationResult(spoken: String) {
    _uiState.update {
      if (it.isSaving) return@update it
      val capped = appendDictation(it.draft, spoken, StudyLogLimits.COMMENT)
      // The speech app has no length option, so the cut can only be detected after the fact.
      val isTruncated = capped.length < appendDictation(it.draft, spoken, Int.MAX_VALUE).length
      it.copy(
          draft = capped,
          saveError = null,
          isDictationTruncated = it.isDictationTruncated || isTruncated,
      )
    }
  }

  /** Clears [SessionCommentUiState.isDictationTruncated] once the screen has shown the message. */
  fun onDictationTruncationShown() {
    _uiState.update { it.copy(isDictationTruncated = false) }
  }

  /** Saves the trimmed draft, or clears the comment when it is blank. Ignored unless canSave. */
  fun save() {
    val state = _uiState.value
    if (!state.canSave) return
    val loaded = loadedSession ?: return
    val comment = state.draft.trim()
    _uiState.update { it.copy(isSaving = true, saveError = null) }
    saveJob = viewModelScope.launch {
      try {
        studyLogRepository
            .saveComment(loaded.ownerId, loaded.target, comment.ifBlank { null })
            .getOrThrow()
        ensureActive()
        _uiState.update { it.copy(isSaving = false, isSaved = true, savedComment = comment) }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (exception: Exception) {
        ensureActive()
        Log.w(TAG, "Failed to save the session comment", exception)
        _uiState.update { it.copy(isSaving = false, saveError = SessionCommentError.SAVE_FAILED) }
      }
    }
  }

  /** Acknowledges a successful save so navigation happens only once. */
  fun onSavedHandled() {
    _uiState.update { it.copy(isSaved = false) }
  }

  private companion object {
    const val TAG = "SessionCommentViewModel"
  }
}

/** Supplies the repositories when Android creates the [SessionCommentViewModel]. */
class SessionCommentViewModelFactory(
    private val authRepository: AuthRepository,
    private val eventsRepository: EventsRepository,
    private val studyLogRepository: StudyLogRepository,
) : ViewModelProvider.Factory {
  /** Creates a [SessionCommentViewModel] and rejects unrelated ViewModel types. */
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == SessionCommentViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return SessionCommentViewModel(authRepository, eventsRepository, studyLogRepository) as T
  }
}

/** Returns the [SessionCommentViewModel] of the current owner, backed by the app's repositories. */
@Composable
fun sessionCommentViewModel(): SessionCommentViewModel =
    viewModel(
        factory =
            SessionCommentViewModelFactory(
                AuthRepositoryProvider.getRepository(LocalContext.current),
                EventsRepositoryProvider.getRepository(),
                StudyLogRepositoryProvider.getRepository(),
            )
    )
