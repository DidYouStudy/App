// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: GitHub Copilot
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.eventplanning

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
import com.android.sample.model.event.Event
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventTextLimits
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.event.applyTextLimit
import com.android.sample.model.groupsession.GroupSessionsRepository
import com.android.sample.model.groupsession.GroupSessionsRepositoryProvider
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.location.CampusLocationFilter
import com.android.sample.model.location.CampusLocationRepository
import com.android.sample.model.location.CampusLocationRepositoryProvider
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.SessionNotificationScheduler
import com.android.sample.model.notification.SessionNotificationSchedulerProvider
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.studylog.StudyLogLimits
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.SubjectKey
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Default priority level assigned when a student opts to start tracking a new subject. */
internal const val DEFAULT_TRACKED_SUBJECT_PRIORITY = 3

/**
 * Grace window allowing a newly created event's start time to be slightly before the current minute
 * so the minute rolling over while the user fills in the form does not trigger a past-start error.
 */
internal val PAST_START_GRACE: Duration = Duration.ofMinutes(5)

/**
 * State of the post-save prompt asking whether to track an unseen personal-event subject.
 *
 * @property subject trimmed display spelling of the newly saved subject.
 * @property isEditing whether the saved event was an edit (true) or a newly added event (false).
 * @property isSaving whether the tracking decision is currently being persisted.
 * @property error error encountered while saving the tracking decision, if any; displayed inside
 *   the dialog so the student can retry or dismiss without losing the saved event.
 */
data class SubjectTrackingPromptState(
    val subject: String,
    val isEditing: Boolean,
    val isSaving: Boolean = false,
    val error: EventPlanningError? = null,
)

/**
 * Categorizes whether an event being planned is private to the user or a collaborative group
 * session.
 */
enum class EventKind {
  /** A private event belonging to the authenticated user. */
  PERSONAL,

  /** A public or shared study session with multiple members. */
  GROUP_SESSION,
}

/**
 * Form values, subject suggestions and the result of the latest add request.
 *
 * The date and times are the local values shown by the pickers; the ViewModel converts them to
 * instants with the clock's time zone when adding. The date is the day the event starts: an end
 * time earlier than the start time means the event ends the next day.
 *
 * @property eventKind whether the event is personal or a group session.
 * @property recommendedSubjects subjects the user has used before, most recent first, for the
 *   suggestions.
 * @property locationSearchResults campus locations currently matching the location picker's search
 *   text.
 * @property preferredLocations the signed-in user's saved favorite locations.
 * @property isEditing whether the form was filled from an existing event by
 *   [EventPlanningViewModel.loadEvent].
 * @property isLoading whether an existing event is being loaded into the form.
 * @property isDeleting whether an event is being deleted.
 * @property isEventAdded set after a successful add until
 *   [EventPlanningViewModel.onEventAddedHandled] is called; the screen navigates away on it.
 * @property isEventEdited same for a successful edit, cleared by
 *   [EventPlanningViewModel.onEventEditedHandled].
 * @property isEventDeleted same for a successful delete, cleared by
 *   [EventPlanningViewModel.onEventDeletedHandled].
 * @property hasSetCustomEndTime whether a custom end time has been set or loaded.
 * @property isOffline whether the device currently has no internet connection. It belongs to the
 *   device, so it survives form resets.
 * @property subjectTrackingPrompt active post-save prompt asking whether to track an unseen
 *   personal-event subject, or null when no prompt is open.
 */
data class EventPlanningUiState(
    val eventKind: EventKind = EventKind.PERSONAL,
    val type: EventType = EventType.STUDY_SESSION,
    val subject: String = "",
    val date: LocalDate? = null,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val hasSetCustomEndTime: Boolean = false,
    val location: String = "",
    val description: String = "",
    val tasks: List<EventTask> = emptyList(),
    val recommendedSubjects: List<String> = emptyList(),
    val locationSearchResults: List<CampusLocation> = emptyList(),
    val preferredLocations: List<String> = emptyList(),
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isEventAdded: Boolean = false,
    val isEventEdited: Boolean = false,
    val isEventDeleted: Boolean = false,
    val isOffline: Boolean = false,
    val error: EventPlanningError? = null,
    val subjectTrackingPrompt: SubjectTrackingPromptState? = null,
) {
  /** Whether the task checklist section should be shown in the form. */
  val showTasksSection: Boolean
    get() = eventKind == EventKind.PERSONAL

  /** Whether the task checklist has reached [StudyLogLimits.MAX_TASKS] and cannot accept more. */
  val isTaskLimitReached: Boolean
    get() = tasks.size >= StudyLogLimits.MAX_TASKS

  /** The subject is mandatory for every type except [EventType.OTHER] ("Subject (optional)"). */
  val isSubjectRequired: Boolean
    get() = type != EventType.OTHER

  /**
   * Whether saving or deleting is blocked because the device is offline. Group session writes are
   * online-only; personal events are stored locally and are never blocked.
   */
  val isWriteBlockedOffline: Boolean
    get() = isOffline && eventKind == EventKind.GROUP_SESSION

  /** Whether a request is running; the screen can disable its buttons meanwhile. */
  val isBusy: Boolean
    get() = isSaving || isLoading || isDeleting

  /** Keeps Edit open until a write fails or its success callback is delivered. */
  val canLeaveEdit: Boolean
    get() =
        !isSaving &&
            !isDeleting &&
            !isEventEdited &&
            !isEventDeleted &&
            subjectTrackingPrompt == null

  /** The same state without the previous error and add, edit or delete result. */
  internal fun withoutResults() =
      copy(error = null, isEventAdded = false, isEventEdited = false, isEventDeleted = false)
}

/**
 * Builds, adds, edits and deletes events for the currently authenticated user through repository
 * contracts.
 *
 * @param campusLocationRepository source of the campus locations shown by the location picker.
 * @param clock source of the current time (task completion, creation and update times) and of the
 *   time zone used to turn the picked date and times into instants.
 * @param connectivityObserver source of the device's connectivity. It drives
 *   [EventPlanningUiState.isOffline], blocks saving and deleting group sessions while offline, and
 *   makes a group session write fail with a clear error if the connection drops while it runs. Null
 *   when connectivity is not tracked: the form then never reports offline.
 * @param notificationScheduler schedules saved personal events and cancels deleted ones; null uses
 *   the one of [SessionNotificationSchedulerProvider] at each call.
 * @param savedSignal created after a personal event is saved, so the UI can offer to turn the
 *   reminders on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventPlanningViewModel(
    private val authRepository: AuthRepository,
    private val eventsRepository: EventsRepository,
    private val campusLocationRepository: CampusLocationRepository,
    private val groupSessionsRepository: GroupSessionsRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val preferencesRepository: PreferencesRepository =
        object : PreferencesRepository {
          override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
              Result.success(null)

          override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
              Result.success(Unit)
        },
    private val trackedSubjectRepository: TrackedSubjectRepository =
        object : TrackedSubjectRepository {
          override fun observeDecisions(ownerId: String): Flow<Result<SubjectDecisions>> =
              flowOf(Result.success(SubjectDecisions()))

          override suspend fun saveDecisions(
              ownerId: String,
              decisions: Map<String, Boolean>,
          ): Result<Unit> = Result.success(Unit)

          override suspend fun savePriority(
              ownerId: String,
              subject: String,
              priority: Int,
          ): Result<Unit> = Result.success(Unit)

          override suspend fun deleteSubjects(
              ownerId: String,
              subjects: Collection<String>,
          ): Result<Unit> = Result.success(Unit)
        },
    private val connectivityObserver: ConnectivityObserver? = null,
    private val notificationScheduler: SessionNotificationScheduler? = null,
    private val savedSignal: EventSavedSignal = EventSavedSignal.shared,
) : ViewModel() {
  private val _uiState = MutableStateFlow(EventPlanningUiState())
  val uiState: StateFlow<EventPlanningUiState> = _uiState.asStateFlow()

  private var currentUserId: String? = null
  private var sessionLengthMinutes: Int = PreferenceDefaults.DEFAULT_SESSION_MINUTES

  /**
   * Latest subject decisions loaded from [trackedSubjectRepository], or null while decisions have
   * not loaded successfully (or failed to load). A null value suppresses the tracking prompt so a
   * read failure can never re-prompt or overwrite an earlier decision.
   */
  private var latestSubjectDecisions: SubjectDecisions? = null

  /**
   * ID of the event being added. Generated on the first attempt and reused by retries, so that a
   * retry replaces the event instead of duplicating it.
   */
  private var pendingEventId: String? = null

  /**
   * The event loaded by [loadEvent]; [editEvent] replaces it and keeps its ID and creation time.
   */
  private var editingEvent: Event? = null

  /**
   * The latest [searchLocations] request; cancelled on every new call so a slow, stale response
   * cannot overwrite a newer one's results.
   */
  private var locationSearchJob: Job? = null

  init {
    observeConnectivity()
    viewModelScope.launch {
      try {
        authRepository.currentUser
            .distinctUntilChangedBy { it?.uid }
            .onEach { user ->
              currentUserId = user?.uid
              val preferences = user?.let {
                preferencesRepository.getPreferences(it.uid).getOrNull()
              }
              sessionLengthMinutes =
                  preferences?.sessionLengthMinutes ?: PreferenceDefaults.DEFAULT_SESSION_MINUTES
              _uiState.update { state ->
                val updatedEndTime =
                    if (!state.hasSetCustomEndTime && state.startTime != null) {
                      state.startTime.plusMinutes(sessionLengthMinutes.toLong())
                    } else {
                      state.endTime
                    }
                state.copy(
                    endTime = updatedEndTime,
                    preferredLocations = preferences?.preferredLocations.orEmpty(),
                )
              }
            }
            .flatMapLatest { user ->
              if (user == null) {
                latestSubjectDecisions = null
                flowOf(Result.success(emptyList()))
              } else {
                combine(
                    eventsRepository.observeSubjects(user.uid),
                    trackedSubjectRepository.observeDecisions(user.uid),
                ) { subjectsResult, decisionsResult ->
                  val catalogSubjects = subjectsResult.getOrDefault(emptyList())
                  val decisions = decisionsResult.getOrNull()
                  latestSubjectDecisions = decisions
                  val trackedSubjects = decisions?.trackedSubjects.orEmpty()
                  val combined =
                      (catalogSubjects + trackedSubjects).distinctBy { SubjectKey.of(it) }
                  Result.success(combined)
                }
              }
            }
            // Suggestions are optional: if they cannot be read the list is simply empty and the
            // user can still type a subject.
            .collect { result ->
              _uiState.update { it.copy(recommendedSubjects = result.getOrDefault(emptyList())) }
            }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        currentUserId = null
        latestSubjectDecisions = null
        _uiState.update {
          it.withoutResults()
              .copy(error = exception.toUserError(EventPlanningError.FAILED_TO_OBSERVE_USER))
        }
      }
    }
  }

  /**
   * Keeps [EventPlanningUiState.isOffline] in step with the connectivity reported by
   * [connectivityObserver], only while the UI state has an active observer, so a ViewModel kept
   * alive in the background does not hold the shared network callback. The observer emits the
   * current connectivity as soon as collection starts, so the form re-enables as soon as the
   * connection returns. Does nothing when no observer was provided.
   */
  private fun observeConnectivity() {
    val observer = connectivityObserver ?: return
    viewModelScope.launch {
      observer.collectWhileObserved(_uiState.subscriptionCount) { isOnline ->
        _uiState.update { it.copy(isOffline = !isOnline) }
      }
    }
  }

  /**
   * Resolves campus locations matching [query] via [campusLocationRepository] and exposes them as
   * [EventPlanningUiState.locationSearchResults] for the location picker. A blank query clears the
   * results directly, without calling the repository: the picker starts empty, not pre-loaded with
   * every location. Like [recommendedSubjects][EventPlanningUiState.recommendedSubjects], a lookup
   * failure is not shown as an error: the results are simply left empty.
   */
  fun searchLocations(query: String) {
    locationSearchJob?.cancel()
    if (query.isBlank()) {
      _uiState.update { it.copy(locationSearchResults = emptyList()) }
      return
    }
    locationSearchJob = viewModelScope.launch {
      val result = campusLocationRepository.search(CampusLocationFilter(query = query))
      _uiState.update { it.copy(locationSearchResults = result.getOrDefault(emptyList())) }
    }
  }

  /** Updates the category of the event being planned (personal vs group session). */
  fun setEventKind(kind: EventKind) {
    if (
        (_uiState.value.eventKind == kind && !_uiState.value.isEditing) ||
            _uiState.value.subjectTrackingPrompt != null
    ) {
      return
    }
    resetForm(kind)
  }

  /**
   * Pre-fills the create form with demo defaults for [kind], leaving
   * [EventPlanningUiState.hasSetCustomEndTime] false so the end time autocompletes from user
   * preferences.
   */
  fun applyDemoDefaults(kind: EventKind) {
    if (_uiState.value.isEditing || _uiState.value.subjectTrackingPrompt != null) {
      return
    }
    val preset = DemoEventDefaults.presetFor(kind, clock)
    val computedEndTime = preset.startTime.plusMinutes(sessionLengthMinutes.toLong())
    _uiState.update {
      it.withoutResults()
          .copy(
              eventKind = kind,
              type = preset.type,
              subject = preset.subject,
              date = preset.date,
              startTime = preset.startTime,
              endTime = computedEndTime,
              hasSetCustomEndTime = false,
              location = preset.location,
              description = preset.description,
              tasks = preset.tasks,
          )
    }
  }

  /** Updates the event activity kind. */
  fun setType(type: EventType) = updateForm { copy(type = type) }

  /** Updates the event subject. */
  fun setSubject(subject: String) = updateForm {
    copy(
        subject =
            applyTextLimit(
                current = this.subject,
                newValue = subject,
                limit = EventTextLimits.SUBJECT,
            )
    )
  }

  /** Updates the event date. */
  fun setDate(date: LocalDate?) = updateForm { copy(date = date) }

  /**
   * Updates the start time of day and automatically sets the end time to start time plus
   * sessionLengthMinutes from user preferences unless a custom end time has already been set.
   */
  fun setStartTime(startTime: LocalTime?) {
    updateForm {
      val computedEndTime =
          if (!hasSetCustomEndTime && startTime != null) {
            startTime.plusMinutes(sessionLengthMinutes.toLong())
          } else {
            endTime
          }
      copy(startTime = startTime, endTime = computedEndTime)
    }
  }

  /** Updates the end time of day. */
  fun setEndTime(endTime: LocalTime?) = updateForm {
    copy(endTime = endTime, hasSetCustomEndTime = true)
  }

  /** Updates the optional event location, capped at [EventTextLimits.LOCATION] characters. */
  fun setLocation(location: String) = updateForm {
    copy(
        location =
            applyTextLimit(
                current = this.location,
                newValue = location,
                limit = EventTextLimits.LOCATION,
            )
    )
  }

  /** Updates the optional event description. */
  fun setDescription(description: String) = updateForm {
    copy(
        description =
            applyTextLimit(
                current = this.description,
                newValue = description,
                limit = EventTextLimits.DESCRIPTION,
            )
    )
  }

  /**
   * Replaces the event checklist, capped at [StudyLogLimits.MAX_TASKS] items. Forbidden for group
   * sessions.
   */
  fun setTasks(tasks: List<EventTask>) {
    requirePersonalEvent()
    updateForm { copy(tasks = tasks.take(StudyLogLimits.MAX_TASKS)) }
  }

  /**
   * Appends an open task; blank text or adding past [StudyLogLimits.MAX_TASKS] is ignored.
   * Forbidden for group sessions.
   */
  fun addTask(text: String) {
    requirePersonalEvent()
    if (_uiState.value.isTaskLimitReached) return
    if (text.trim().isEmpty()) return
    val limitedText = applyTextLimit(current = "", newValue = text, limit = EventTextLimits.TASK)
    updateForm { copy(tasks = addTaskItem(tasks, limitedText)) }
  }

  /**
   * Removes the task at [index]; an index outside the list is ignored. Forbidden for group
   * sessions.
   */
  fun removeTask(index: Int) {
    requirePersonalEvent()
    if (index !in _uiState.value.tasks.indices) return
    updateForm { copy(tasks = removeTaskItem(tasks, index)) }
  }

  /**
   * Checks off or reopens the task at [index]; an index outside the list is ignored. Forbidden for
   * group sessions.
   */
  fun toggleTask(index: Int) {
    requirePersonalEvent()
    if (index !in _uiState.value.tasks.indices) return
    updateForm { copy(tasks = toggleTaskItem(tasks, index, clock)) }
  }

  /** Clears a displayed save error. */
  fun clearError() {
    _uiState.update { it.copy(error = null) }
  }

  /**
   * Fills the form from one of the signed-in user's existing events, for the edit screen. Call
   * [editEvent] afterwards to save the changes.
   */
  fun loadEvent(eventId: String, kind: EventKind = EventKind.PERSONAL) {
    if (eventId.isBlank()) return
    // Already loaded (e.g. after rotation), loading right now, or awaiting tracking prompt:
    // keep the current state.
    if (
        editingEvent?.id == eventId ||
            _uiState.value.isLoading ||
            _uiState.value.subjectTrackingPrompt != null
    ) {
      return
    }

    pendingEventId = null
    editingEvent = null
    _uiState.update {
      EventPlanningUiState(
          eventKind = kind,
          isLoading = true,
          recommendedSubjects = it.recommendedSubjects,
          preferredLocations = it.preferredLocations,
          isOffline = it.isOffline,
      )
    }
    viewModelScope.launch {
      try {
        // Suspends until the auth flow has delivered its first value.
        val ownerId = authRepository.currentUser.first()?.uid
        if (ownerId == null) {
          fail(EventPlanningError.NO_SIGNED_IN_USER)
          return@launch
        }
        val result: Result<Event> =
            when (kind) {
              EventKind.PERSONAL -> eventsRepository.getEvent(ownerId, eventId)
              EventKind.GROUP_SESSION -> groupSessionsRepository.getSession(eventId)
            }
        result
            .onSuccess { event -> populateForm(event) }
            .onFailure { exception ->
              _uiState.update {
                it.copy(
                    error = exception.toUserError(EventPlanningError.FAILED_TO_LOAD_EVENT),
                    isEditing = false,
                )
              }
            }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(
              error = exception.toUserError(EventPlanningError.FAILED_TO_LOAD_EVENT),
              isEditing = false,
          )
        }
      } finally {
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /**
   * Creates and adds a new event from the current form, always under a new ID, even if an event was
   * loaded (which makes "duplicate" possible).
   *
   * The authenticated UID is always used as the owner; callers cannot select another user's
   * repository partition. Missing or invalid form values and repository failures are exposed in
   * [uiState]. The event starts on the picked date; an end time earlier than the start time means
   * it ends the next day, while an end time equal to the start time is rejected. On success the
   * form is reset and [EventPlanningUiState.isEventAdded] is set.
   *
   * A group session is online-only: while offline nothing is sent and [EventPlanningError.OFFLINE]
   * is set; if the connection drops, or the server does not answer in time, while it is being
   * saved, [EventPlanningError.CONNECTION_LOST] is set and the form stays editable for a retry.
   */
  fun addEvent() = save(isEditing = false)

  /**
   * Replaces the event loaded by [loadEvent] with the current form. The event keeps its ID and
   * creation time; its update time becomes now. Times, including the next-day rule, and failures
   * behave as in [addEvent]; on success the form is reset and [EventPlanningUiState.isEventEdited]
   * is set. Group sessions are online-only, with the same offline and connection-lost errors as
   * [addEvent].
   */
  fun editEvent() {
    if (editingEvent == null) {
      fail(EventPlanningError.NO_EVENT_TO_EDIT)
      return
    }
    save(isEditing = true)
  }

  /**
   * Deletes the signed-in user's event [eventId]; deleting an event that does not exist also
   * succeeds. On success the form is reset and [EventPlanningUiState.isEventDeleted] is set. Group
   * sessions are online-only, with the same offline and connection-lost errors as [addEvent].
   */
  fun deleteEvent(eventId: String) {
    if (_uiState.value.isBusy) return
    if (_uiState.value.isWriteBlockedOffline) {
      fail(EventPlanningError.OFFLINE)
      return
    }

    val userId = currentUserId
    if (userId == null) {
      fail(EventPlanningError.NO_SIGNED_IN_USER)
      return
    }

    val kind = _uiState.value.eventKind
    _uiState.update { it.withoutResults().copy(isDeleting = true) }
    viewModelScope.launch {
      try {
        val result =
            when (kind) {
              EventKind.PERSONAL -> eventsRepository.deleteEvent(userId, eventId)
              EventKind.GROUP_SESSION ->
                  runOnlineWrite(connectivityObserver) {
                    groupSessionsRepository.deleteSession(userId, eventId)
                  }
            }
        result
            .onSuccess {
              // Group sessions have no notifications.
              if (kind == EventKind.PERSONAL) scheduler().cancelForEvent(eventId)
              pendingEventId = null
              editingEvent = null
              _uiState.update {
                EventPlanningUiState(
                    eventKind = it.eventKind,
                    recommendedSubjects = it.recommendedSubjects,
                    preferredLocations = it.preferredLocations,
                    isOffline = it.isOffline,
                    isEventDeleted = true,
                )
              }
            }
            .onFailure { exception ->
              _uiState.update {
                it.copy(error = exception.toUserError(EventPlanningError.FAILED_TO_DELETE_EVENT))
              }
            }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update {
          it.copy(error = exception.toUserError(EventPlanningError.FAILED_TO_DELETE_EVENT))
        }
      } finally {
        _uiState.update { it.copy(isDeleting = false) }
      }
    }
  }

  /**
   * Acknowledges a successful add after the screen has navigated away, so that reopening the screen
   * does not navigate away again.
   */
  fun onEventAddedHandled() {
    _uiState.update { it.copy(isEventAdded = false) }
  }

  /** Acknowledges a successful edit after the screen has navigated away. */
  fun onEventEditedHandled() {
    _uiState.update { it.copy(isEventEdited = false) }
  }

  /** Acknowledges a successful delete after the screen has navigated away. */
  fun onEventDeletedHandled() {
    _uiState.update { it.copy(isEventDeleted = false) }
  }

  /**
   * Records that the student wants to track the prompted subject at
   * [DEFAULT_TRACKED_SUBJECT_PRIORITY] and completes navigation back once saved.
   *
   * On failure, keeps the dialog open with an error message so the student can retry or dismiss
   * without losing the already-saved event.
   */
  fun confirmTrackSubject() = saveSubjectTrackingDecision(tracked = true)

  /**
   * Records that the student does not want to track the prompted subject and completes navigation
   * back once saved.
   *
   * On failure, keeps the dialog open with an error message so the student can retry or dismiss
   * without losing the already-saved event.
   */
  fun declineTrackSubject() = saveSubjectTrackingDecision(tracked = false)

  /**
   * Dismisses the subject-tracking prompt without recording any decision and completes navigation
   * back. The event itself is already saved.
   */
  fun dismissTrackSubjectPrompt() {
    val prompt = _uiState.value.subjectTrackingPrompt ?: return
    if (prompt.isSaving) return
    completePendingSave(prompt.isEditing)
  }

  /** Persists the tracking decision (and default priority when tracked) for the active prompt. */
  private fun saveSubjectTrackingDecision(tracked: Boolean) {
    val prompt = _uiState.value.subjectTrackingPrompt ?: return
    if (prompt.isSaving) return

    val userId = currentUserId
    if (userId == null) {
      showPromptError(prompt, EventPlanningError.NO_SIGNED_IN_USER)
      return
    }

    _uiState.update { it.copy(subjectTrackingPrompt = prompt.copy(isSaving = true, error = null)) }
    viewModelScope.launch {
      try {
        val decisionResult =
            trackedSubjectRepository.saveDecisions(userId, mapOf(prompt.subject to tracked))
        if (decisionResult.isFailure) {
          showPromptError(prompt)
          return@launch
        }
        if (tracked) {
          val priorityResult =
              trackedSubjectRepository.savePriority(
                  userId,
                  prompt.subject,
                  DEFAULT_TRACKED_SUBJECT_PRIORITY,
              )
          if (priorityResult.isFailure) {
            showPromptError(prompt)
            return@launch
          }
        }
        completePendingSave(prompt.isEditing)
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        showPromptError(prompt)
      }
    }
  }

  /** Shows [error] inside the active subject-tracking prompt and re-enables its actions. */
  private fun showPromptError(
      prompt: SubjectTrackingPromptState,
      error: EventPlanningError = EventPlanningError.FAILED_TO_SAVE_TRACKING_DECISION,
  ) {
    _uiState.update {
      it.copy(subjectTrackingPrompt = prompt.copy(isSaving = false, error = error))
    }
  }

  /** Resets the form and emits the deferred add/edit completion signal to navigate back. */
  private fun completePendingSave(isEditing: Boolean) {
    pendingEventId = null
    editingEvent = null
    _uiState.update {
      EventPlanningUiState(
          eventKind = it.eventKind,
          recommendedSubjects = it.recommendedSubjects,
          preferredLocations = it.preferredLocations,
          isOffline = it.isOffline,
          isEventAdded = !isEditing,
          isEventEdited = isEditing,
      )
    }
  }

  /** Discards the form, e.g. when the user leaves the screen without adding or changes kind. */
  fun resetForm(kind: EventKind? = null) {
    pendingEventId = null
    editingEvent = null
    _uiState.update {
      EventPlanningUiState(
          eventKind = kind ?: it.eventKind,
          recommendedSubjects = it.recommendedSubjects,
          preferredLocations = it.preferredLocations,
          isOffline = it.isOffline,
      )
    }
  }

  /** Validates form inputs and builds [EventDetails], or sets the error and returns null. */
  private fun validateAndBuildDetails(original: EventDetails?, isEditing: Boolean): EventDetails? {
    val state = _uiState.value
    val date = state.date
    val startTime = state.startTime
    val endTime = state.endTime
    if (
        date == null ||
            startTime == null ||
            endTime == null ||
            (state.type != EventType.OTHER && state.subject.isBlank())
    ) {
      fail(EventPlanningError.REQUIRED_FIELDS_MISSING)
      return null
    }
    val (startsAt, endsAt) = calculateStartAndEndInstants(date, startTime, endTime, clock, original)
    if (startsAt == endsAt) {
      fail(EventPlanningError.INVALID_TIME_RANGE)
      return null
    }
    // Compare at minute precision with a short grace window: the time picker selects hours and
    // minutes (seconds = 0), and the minute may roll over while the user fills in the form.
    val earliestAllowedStart =
        clock.instant().minus(PAST_START_GRACE).truncatedTo(ChronoUnit.MINUTES)
    if (!isEditing && startsAt.isBefore(earliestAllowedStart)) {
      fail(EventPlanningError.EVENT_IN_PAST)
      return null
    }
    if (Duration.between(startsAt, endsAt) > EventDetails.MAX_DURATION) {
      fail(EventPlanningError.EVENT_TOO_LONG)
      return null
    }

    return try {
      EventDetails(
          type = state.type,
          subject = state.subject.trim().takeIf(String::isNotEmpty),
          startsAt = startsAt,
          endsAt = endsAt,
          location = state.location.trim().takeIf(String::isNotEmpty),
          description = state.description.trim().takeIf(String::isNotEmpty),
      )
    } catch (_: IllegalArgumentException) {
      fail(EventPlanningError.INVALID_EVENT)
      null
    }
  }

  /**
   * Saves the current form as a new event (when [isEditing] is false) or an update to
   * [editingEvent].
   */
  private fun save(isEditing: Boolean) {
    val state = _uiState.value
    if (state.isBusy) return
    if (state.isWriteBlockedOffline) {
      fail(EventPlanningError.OFFLINE)
      return
    }

    val userId = currentUserId
    if (userId == null) {
      fail(EventPlanningError.NO_SIGNED_IN_USER)
      return
    }

    val details =
        validateAndBuildDetails(editingEvent?.details?.takeIf { isEditing }, isEditing) ?: return
    val now = clock.instant()
    val defaultError =
        if (isEditing) EventPlanningError.FAILED_TO_EDIT_EVENT
        else EventPlanningError.FAILED_TO_ADD_EVENT

    _uiState.update { it.withoutResults().copy(isSaving = true) }
    viewModelScope.launch {
      try {
        val result =
            when (state.eventKind) {
              EventKind.PERSONAL -> savePersonalEvent(userId, details, state.tasks, now, isEditing)
              EventKind.GROUP_SESSION ->
                  runOnlineWrite(connectivityObserver) {
                    saveGroupSession(userId, details, now, isEditing)
                  }
            }
        result
            .onSuccess {
              pendingEventId = null
              editingEvent = null
              val savedSubject = details.subject
              val decisions = latestSubjectDecisions
              val shouldPromptTracking =
                  state.eventKind == EventKind.PERSONAL &&
                      !savedSubject.isNullOrBlank() &&
                      decisions != null &&
                      !decisions.isDecided(savedSubject)
              if (shouldPromptTracking) {
                _uiState.update {
                  it.copy(
                      error = null,
                      subjectTrackingPrompt =
                          SubjectTrackingPromptState(
                              subject = savedSubject,
                              isEditing = isEditing,
                          ),
                  )
                }
              } else {
                completePendingSave(isEditing)
              }
            }
            .onFailure { exception ->
              _uiState.update { it.copy(error = exception.toUserError(defaultError)) }
            }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(error = exception.toUserError(defaultError)) }
      } finally {
        _uiState.update { it.copy(isSaving = false) }
      }
    }
  }

  /** Saves a [PersonalEvent], preserving its ID and creation timestamp when [isEditing]. */
  private suspend fun savePersonalEvent(
      userId: String,
      details: EventDetails,
      tasks: List<EventTask>,
      now: Instant,
      isEditing: Boolean,
  ): Result<Unit> {
    val editing = if (isEditing) editingEvent as? PersonalEvent else null
    val event =
        if (editing == null) {
          val id = pendingEventId ?: eventsRepository.newEventId().also { pendingEventId = it }
          PersonalEvent(
              id = id,
              ownerId = userId,
              details = details,
              createdAt = now,
              updatedAt = now,
              tasks = tasks,
          )
        } else {
          editing.copy(
              ownerId = userId,
              details = details,
              updatedAt = now,
              tasks = tasks,
          )
        }
    val result = eventsRepository.saveEvent(event)
    if (result.isSuccess) {
      // The notifications are scheduled before the user answers the permission prompt, on purpose:
      // waiting for the answer would leave the events saved meanwhile without alarms. The cost is
      // alarms that never show if the user refuses. Limiting alarms, and skipping them while the
      // device does not show notifications, is left to later work on issue #392.
      scheduleNotifications(userId, event)
      savedSignal.create()
    }
    return result
  }

  /**
   * Schedules the notifications of the saved [event]. Unreadable preferences fall back to the
   * defaults, so they never fail the save.
   */
  private suspend fun scheduleNotifications(userId: String, event: PersonalEvent) {
    val preferences =
        preferencesRepository.getPreferences(userId).getOrNull() ?: UserPreferences(userId = userId)
    scheduler().scheduleForEvent(event, preferences)
  }

  /** The injected scheduler, or else the shared one. */
  private fun scheduler(): SessionNotificationScheduler =
      notificationScheduler ?: SessionNotificationSchedulerProvider.getScheduler()

  /** Saves a [GroupSession], preserving its ID and creation timestamp when [isEditing]. */
  private suspend fun saveGroupSession(
      userId: String,
      details: EventDetails,
      now: Instant,
      isEditing: Boolean,
  ): Result<Unit> {
    val editing = if (isEditing) editingEvent as? GroupSession else null
    val session =
        if (editing == null) {
          val id =
              pendingEventId ?: groupSessionsRepository.newSessionId().also { pendingEventId = it }
          GroupSession(
              id = id,
              createdBy = userId,
              memberIds = listOf(userId),
              details = details,
              createdAt = now,
              updatedAt = now,
          )
        } else {
          editing.copy(details = details, updatedAt = now)
        }
    return groupSessionsRepository.saveSession(userId, session)
  }

  /** Fills the form from [event] and remembers it for [editEvent]. */
  private fun populateForm(event: Event) {
    val start = event.details.startsAt.atZone(clock.zone)
    val end = event.details.endsAt.atZone(clock.zone)
    editingEvent = event
    _uiState.update {
      it.copy(
          eventKind =
              when (event) {
                is PersonalEvent -> EventKind.PERSONAL
                is GroupSession -> EventKind.GROUP_SESSION
              },
          type = event.details.type,
          subject = event.details.subject.orEmpty(),
          date = start.toLocalDate(),
          startTime = start.toLocalTime(),
          endTime = end.toLocalTime(),
          hasSetCustomEndTime = true,
          location = event.details.location.orEmpty(),
          description = event.details.description.orEmpty(),
          tasks = (event as? PersonalEvent)?.tasks.orEmpty(),
          isEditing = true,
      )
    }
  }

  private fun fail(error: EventPlanningError) {
    _uiState.update { it.withoutResults().copy(error = error) }
  }

  /** Ensures tasks are only modified when planning a personal event. */
  private fun requirePersonalEvent() {
    // Debugging error for developer misuse, not a user-facing error; safe to keep as a Kotlin
    // string literal rather than in strings.xml.
    require(_uiState.value.showTasksSection) { "Tasks are only supported for personal events" }
  }

  /** Applies a form edit and clears the previous save result. */
  private fun updateForm(update: EventPlanningUiState.() -> EventPlanningUiState) {
    _uiState.update { it.update().withoutResults() }
  }

  /** Turns a repository failure into a stable [EventPlanningError] category for the UI. */
  private fun Throwable.toUserError(default: EventPlanningError): EventPlanningError =
      toEventPlanningError(default)
}

/** Supplies an injected repository when Android creates the settings ViewModel. */
class EventPlanningViewModelFactory(
    private val authRepository: AuthRepository,
    private val eventsRepository: EventsRepository,
    private val campusLocationRepository: CampusLocationRepository,
    private val groupSessionsRepository: GroupSessionsRepository,
    private val preferencesRepository: PreferencesRepository =
        PreferencesRepositoryProvider.getRepository(),
    private val trackedSubjectRepository: TrackedSubjectRepository =
        TrackedSubjectRepositoryProvider.getRepository(),
    private val connectivityObserver: ConnectivityObserver? = null,
) : ViewModelProvider.Factory {
  /**
   * Creates an EventsPlanningViewModel and rejects unrelated ViewModel types rather than casting
   * blindly.
   */
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == EventPlanningViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return EventPlanningViewModel(
        authRepository,
        eventsRepository,
        campusLocationRepository,
        groupSessionsRepository,
        Clock.systemDefaultZone(),
        preferencesRepository,
        trackedSubjectRepository,
        connectivityObserver,
    )
        as T
  }
}

/**
 * Returns the [EventPlanningViewModel] of the current ViewModel owner (Activity or navigation
 * entry), backed by the app's in memory repository. The Add new ... and Edit ... screens use this
 * as their default.
 */
@Composable
fun eventsPlanningViewModel(): EventPlanningViewModel {
  val context = LocalContext.current
  val connectivityObserver = remember(context) { ConnectivityObserverProvider.getObserver(context) }
  return viewModel(
      factory =
          EventPlanningViewModelFactory(
              authRepository = AuthRepositoryProvider.getRepository(context),
              eventsRepository = EventsRepositoryProvider.getRepository(),
              campusLocationRepository = CampusLocationRepositoryProvider.getRepository(context),
              groupSessionsRepository = GroupSessionsRepositoryProvider.getRepository(),
              preferencesRepository = PreferencesRepositoryProvider.getRepository(),
              connectivityObserver = connectivityObserver,
          )
  )
}
