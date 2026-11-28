// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.studylog.StudyLogRepository
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
) {
  /** True when the trimmed draft differs from the trimmed saved comment. */
  val hasUnsavedChanges: Boolean
    get() = TODO("Slice A-S1")

  /** True when the screen is loaded, not saving, and the draft has unsaved changes. */
  val canSave: Boolean
    get() = TODO("Slice A-S1")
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

  private val _uiState = MutableStateFlow(SessionCommentUiState())
  /** Current state of the Session comment screen. */
  val uiState: StateFlow<SessionCommentUiState> = _uiState.asStateFlow()

  /**
   * Loads the event with [eventId] and starts observing its study log. Repeated calls are ignored.
   */
  fun load(eventId: String) {
    TODO("Slice A-S1")
  }

  /** Replaces the draft with [text], capped at the comment limit, and clears a save error. */
  fun onDraftChange(text: String) {
    TODO("Slice A-S1")
  }

  /** Appends the recognized [spoken] text to the draft, capped at the comment limit. */
  fun onDictationResult(spoken: String) {
    TODO("Slice A-S1")
  }

  /** Saves the trimmed draft, or clears the comment when it is blank. Ignored unless canSave. */
  fun save() {
    TODO("Slice A-S1")
  }

  /** Acknowledges a successful save so navigation happens only once. */
  fun onSavedHandled() {
    TODO("Slice A-S1")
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
    TODO("Slice A-S2")
  }
}

/** Returns the [SessionCommentViewModel] of the current owner, backed by the app's repositories. */
@Composable
fun sessionCommentViewModel(): SessionCommentViewModel {
  TODO("Slice A-S1")
}
