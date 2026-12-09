// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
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
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.ImportSummary
import com.android.sample.model.event.ScheduleImporter
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.SessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Progress of a schedule import, shown to the user once it finishes. */
sealed interface ScheduleImportState {
  /** Nothing to report. */
  object Idle : ScheduleImportState

  /** An import is running. */
  object Importing : ScheduleImportState

  /**
   * [count] events were imported; [skipped] malformed entries of the file were ignored, and the
   * file was [incomplete] if it lacks its closing `END:VCALENDAR` line.
   */
  data class Success(val count: Int, val skipped: Int = 0, val incomplete: Boolean = false) :
      ScheduleImportState

  /** The import failed: no signed-in user, unreadable file, no valid event, or a storage error. */
  object Failure : ScheduleImportState
}

/**
 * Runs schedule imports for the signed-in user; free of Android and Firebase types.
 *
 * @param preferencesRepository read once per import to schedule the imported events' notifications.
 * @param notificationScheduler schedules the imported events and cancels the pruned ones; null uses
 *   the one of [SessionNotificationSchedulerProvider] at each call.
 * @param savedSignal created after an import that saved events, so the UI can offer to turn the
 *   reminders on.
 */
class ScheduleImportViewModel(
    private val importer: ScheduleImporter,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val preferencesRepository: PreferencesRepository,
    private val notificationScheduler: SessionNotificationScheduler? = null,
    private val savedSignal: EventSavedSignal = EventSavedSignal.shared,
) : ViewModel() {

  private val _state = MutableStateFlow<ScheduleImportState>(ScheduleImportState.Idle)
  val state: StateFlow<ScheduleImportState> = _state.asStateFlow()

  /**
   * Imports the schedule opened by [openStream] into the signed-in user's calendar. Ignored while
   * another import is running.
   *
   * After a successful import, the notifications of the imported events are scheduled and those of
   * the pruned events cancelled (see [updateNotifications]), and every imported subject without an
   * earlier decision is tracked (see [trackNewSubjects]); the outcome shown to the user does not
   * depend on these steps.
   */
  fun importSchedule(openStream: () -> InputStream?) {
    if (_state.value == ScheduleImportState.Importing) return
    _state.value = ScheduleImportState.Importing
    viewModelScope.launch {
      val ownerId = authRepository.currentUser.first()?.uid
      _state.value =
          if (ownerId == null) ScheduleImportState.Failure
          else
              importer
                  .import(ownerId, openStream)
                  .fold(
                      onSuccess = {
                        updateNotifications(ownerId, it)
                        trackNewSubjects(ownerId, it)
                        ScheduleImportState.Success(it.imported, it.skipped, it.incomplete)
                      },
                      onFailure = { ScheduleImportState.Failure },
                  )
    }
  }

  /**
   * Schedules the notifications of the events [summary] saved and cancels those of the stale events
   * it deleted, so no alarm outlives an event. Preferences are read once; unreadable ones fall back
   * to the defaults, so they never fail the import.
   */
  private suspend fun updateNotifications(ownerId: String, summary: ImportSummary) {
    val scheduler = notificationScheduler ?: SessionNotificationSchedulerProvider.getScheduler()
    summary.removedEventIds.forEach(scheduler::cancelForEvent)
    if (summary.savedEvents.isEmpty()) return
    val preferences =
        preferencesRepository.getPreferences(ownerId).getOrNull()
            ?: UserPreferences(userId = ownerId)
    summary.savedEvents.forEach { scheduler.scheduleForEvent(it, preferences) }
    // Scheduled before the user is asked for the permission, as for a single event (see
    // EventPlanningViewModel.savePersonalEvent); the alarm window of PR 3 of #392 bounds their
    // number.
    savedSignal.create()
  }

  /**
   * Saves the subjects of [summary] that have no decision yet as tracked, leaving earlier decisions
   * (including subjects the student unticked) untouched. At most [MAX_SUBJECTS] subjects end up
   * decided and names longer than [MAX_SUBJECT_LENGTH] are skipped; those stay undecided.
   *
   * Best effort: if the current decisions cannot be read nothing is written (saving blind could
   * overwrite a choice), and a failed write is only logged, since the events are already imported
   * and the student can still pick subjects on the Preferences screen.
   */
  private suspend fun trackNewSubjects(ownerId: String, summary: ImportSummary) {
    if (summary.subjects.isEmpty()) return
    val decisions =
        trackedSubjectRepository.observeDecisions(ownerId).first().getOrElse {
          Log.w(TAG, "Could not read subject decisions after import", it)
          return
        }
    // A file is the easiest way to send many subjects: respect the same limits as the manual add.
    val room = (MAX_SUBJECTS - decisions.decidedCount).coerceAtLeast(0)
    val undecided =
        decisions.undecided(summary.subjects).filter { it.length <= MAX_SUBJECT_LENGTH }.take(room)
    if (undecided.isEmpty()) return
    trackedSubjectRepository.saveDecisions(ownerId, undecided.associateWith { true }).onFailure {
      Log.w(TAG, "Could not track the imported subjects", it)
    }
  }

  /** Resets to [ScheduleImportState.Idle] once the screen has shown the outcome. */
  fun consumeResult() {
    if (_state.value !is ScheduleImportState.Importing) _state.value = ScheduleImportState.Idle
  }

  private companion object {
    const val TAG = "ScheduleImportViewModel"
  }
}

/** Creates [ScheduleImportViewModel] instances with the application's repositories. */
class ScheduleImportViewModelFactory(
    private val importer: ScheduleImporter,
    private val authRepository: AuthRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == ScheduleImportViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return ScheduleImportViewModel(
        importer,
        authRepository,
        trackedSubjectRepository,
        preferencesRepository,
    )
        as T
  }
}

/** Returns a schedule import ViewModel backed by the application's repositories. */
@Composable
fun scheduleImportViewModel(): ScheduleImportViewModel =
    viewModel(
        factory =
            ScheduleImportViewModelFactory(
                ScheduleImporter(EventsRepositoryProvider.getRepository()),
                AuthRepositoryProvider.getRepository(
                    androidx.compose.ui.platform.LocalContext.current
                ),
                TrackedSubjectRepositoryProvider.getRepository(),
                PreferencesRepositoryProvider.getRepository(),
            ),
    )
