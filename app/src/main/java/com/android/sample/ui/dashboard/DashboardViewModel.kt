// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.AuthRepositoryProvider
import com.android.sample.model.event.Event
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.GetUserScheduleUseCase
import com.android.sample.model.event.GroupSession
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.PreferencesRepositoryProvider
import com.android.sample.model.profile.ProfileRepository
import com.android.sample.model.profile.ProfileRepositoryProvider
import com.android.sample.model.session.RingState
import com.android.sample.model.session.StudyRingCalculator
import com.android.sample.model.session.minuteTicks
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.groupsession.GroupSessionParticipantsSheet
import com.android.sample.ui.groupsession.ParticipantsSheetController
import java.time.Clock
import java.time.Duration as JavaDuration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Categorized failures that the dashboard screen can map to localized messages. */
enum class DashboardViewModelError {
  /** The study session stream could not be observed. */
  LOAD_SESSIONS_FAILED,
}

/**
 * State holding today's study sessions, loading indicator, and any load error.
 *
 * @property currentSessions sessions covering the current minute with their ring states.
 */
data class DashboardUiState(
    val sessions: List<DashboardSession> = emptyList(),
    val currentSessions: List<CurrentSession> = emptyList(),
    val participantsSheet: GroupSessionParticipantsSheet? = null,
    val isLoading: Boolean = true,
    val error: DashboardViewModelError? = null,
    val actionError: DashboardActionError? = null,
    val midnightDelay: Duration = 0.toDuration(DurationUnit.SECONDS),
)

/** Specific user action errors that can occur during time-tracking or task operations. */
enum class DashboardActionError {
  START_RECORDING_FAILED,
  PAUSE_RECORDING_FAILED,
  END_EVENT_FAILED,
  SAVE_TASKS_FAILED,
}

/**
 * A dashboard session currently covering the injected clock time and its ring state.
 *
 * @property session dashboard display data for the current session.
 * @property ring computed study or break ring state.
 * @property canRecord whether time tracking can be started for this session (true for tracked
 *   personal events).
 * @property isBlockedByOtherRunning true if another card is actively tracking time, disabling start
 *   tracking.
 * @property isRecording true if an interval is currently running for this session.
 * @property studiedSeconds total seconds recorded for closed intervals in this session.
 * @property tasks task checklist associated with this event.
 * @property ownerId owner identifier of the event.
 * @property intervals list of logged focus intervals for time tracking.
 */
data class CurrentSession(
    val session: DashboardSession,
    val ring: RingState,
    val canRecord: Boolean = false,
    val isBlockedByOtherRunning: Boolean = false,
    val isRecording: Boolean = false,
    val studiedSeconds: Long = 0L,
    val tasks: List<EventTask> = emptyList(),
    val ownerId: String = "",
    val intervals: List<StudyInterval> = emptyList(),
)

/**
 * Owns dashboard data loading and observes the signed-in user's study sessions for today.
 *
 * Combines personal events and joined group sessions through [GetUserScheduleUseCase] for the
 * currently signed-in student and today's date.
 *
 * @property authRepository source for the current authenticated user.
 * @property getUserSchedule use case combining personal events and joined group sessions.
 * @property preferencesRepository source for break settings, read in parallel with the schedule;
 *   documented defaults are used until preferences arrive.
 * @property trackedSubjectRepository source for subject tracking decisions and priorities.
 * @property studyLogRepository source for session time tracking logs and task snapshots.
 * @property clock provider for current time and time zone calculations.
 * @property minuteTicks emits at each minute boundary; injected for tests.
 */
class DashboardViewModel(
    private val authRepository: AuthRepository,
    private val getUserSchedule: GetUserScheduleUseCase,
    private val preferencesRepository: PreferencesRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val minuteTicks: Flow<Unit> = minuteTicks(clock),
    trackedSubjectRepository: TrackedSubjectRepository? = null,
    studyLogRepository: StudyLogRepository? = null,
    eventsRepository: EventsRepository? = null,
    profileRepository: ProfileRepository? = null,
) : ViewModel() {
  private val trackedSubjectRepository: TrackedSubjectRepository =
      trackedSubjectRepository ?: TrackedSubjectRepositoryProvider.getRepository()
  private val studyLogRepository: StudyLogRepository =
      studyLogRepository ?: StudyLogRepositoryProvider.getRepository()
  private val eventsRepository: EventsRepository =
      eventsRepository ?: EventsRepositoryProvider.getRepository()
  private val profileRepository: ProfileRepository by lazy {
    profileRepository ?: ProfileRepositoryProvider.getRepository()
  }
  private val currentDate = MutableStateFlow(LocalDate.now(clock))
  private val retryRequest = MutableStateFlow(0L)
  private var latestEvents: List<Event> = emptyList()
  private var latestSubjectDecisions: SubjectDecisions = SubjectDecisions()
  private var latestStudyLogs: Map<String, StudyLog> = emptyMap()
  private var breakFrequency = defaultBreakSettings().first
  private var breakLength = defaultBreakSettings().second
  private var observedStudentId: String? = null

  private val _uiState =
      MutableStateFlow(
          DashboardUiState(
              midnightDelay = calculateMidnightDelay(),
          )
      )

  private val participantsController =
      ParticipantsSheetController(
          scope = viewModelScope,
          profileRepositoryProvider = { this.profileRepository },
          currentUserId = { observedStudentId },
          findSession = { id ->
            latestEvents.filterIsInstance<GroupSession>().firstOrNull { it.id == id }
          },
          onSheetChanged = { sheet -> _uiState.update { it.copy(participantsSheet = sheet) } },
      )

  /** The observed sessions, loading state, and any error for the dashboard. */
  val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

  /** Retries observing study sessions for today. */
  fun retry() {
    retryRequest.update { it + 1 }
  }

  /** Clears any active user action error state. */
  fun clearActionError() {
    _uiState.update { it.copy(actionError = null) }
  }

  /** Opens the participant roster sheet for the group session with [sessionId]. */
  fun openParticipants(sessionId: String) {
    participantsController.open(sessionId)
  }

  /** Closes the participant roster sheet. */
  fun dismissParticipants() {
    participantsController.dismiss()
  }

  /** Updates today's date if midnight has passed. */
  fun updateToday(): LocalDate {
    val today = LocalDate.now(clock)
    currentDate.update { today }
    return today
  }

  /** Calculates the duration until the next midnight according to [clock]. */
  fun calculateMidnightDelay(): Duration {
    val now = LocalDateTime.now(clock)
    val nextMidnight =
        now.toLocalDate().plusDays(DashboardViewModelConstants.MIDNIGHT_ADVANCE_DAYS).atStartOfDay()
    return JavaDuration.between(now, nextMidnight).toKotlinDuration()
  }

  /** Starts recording time for the event with [eventId]. */
  fun startRecording(eventId: String) {
    val studentId = observedStudentId ?: return
    val event = latestEvents.firstOrNull { it.id == eventId } as? PersonalEvent ?: return
    val currentCard =
        _uiState.value.currentSessions.firstOrNull { it.session.id == eventId } ?: return
    if (!currentCard.canRecord || currentCard.isBlockedByOtherRunning || currentCard.isRecording)
        return

    val tasks = event.tasks
    val target = event.toStudyLogTarget()
    val now = clock.instant()
    viewModelScope.launch {
      val startResult = studyLogRepository.startInterval(studentId, target, now)
      if (startResult.isSuccess) {
        if (tasks.isNotEmpty()) {
          studyLogRepository.saveTasks(studentId, target, tasks)
        }
      } else {
        _uiState.update { it.copy(actionError = DashboardActionError.START_RECORDING_FAILED) }
      }
    }
  }

  /** Pauses recording time for the event with [eventId]. */
  fun pauseRecording(eventId: String) {
    val studentId = observedStudentId ?: return
    val event = latestEvents.firstOrNull { it.id == eventId } as? PersonalEvent ?: return
    val currentCard =
        _uiState.value.currentSessions.firstOrNull { it.session.id == eventId } ?: return
    if (!currentCard.isRecording) return

    val tasks = event.tasks
    val target = event.toStudyLogTarget()
    val now = clock.instant()
    viewModelScope.launch {
      val stopResult = studyLogRepository.stopInterval(studentId, event.id, now)
      if (stopResult.isSuccess) {
        if (tasks.isNotEmpty()) {
          studyLogRepository.saveTasks(studentId, target, tasks)
        }
      } else {
        _uiState.update { it.copy(actionError = DashboardActionError.PAUSE_RECORDING_FAILED) }
      }
    }
  }

  /** Ends the event with [eventId], closing any running interval and saving the task snapshot. */
  fun endEvent(eventId: String) {
    val studentId = observedStudentId ?: return
    val event = latestEvents.firstOrNull { it.id == eventId } as? PersonalEvent ?: return
    val tasks = event.tasks
    val currentCard = _uiState.value.currentSessions.firstOrNull { it.session.id == eventId }
    val shouldSaveSnapshot =
        (currentCard?.canRecord == true || latestStudyLogs[event.id] != null) && tasks.isNotEmpty()

    viewModelScope.launch { executeEndEvent(studentId, event, tasks, shouldSaveSnapshot) }
  }

  /** Executes coroutine actions to close running intervals, save tasks, and truncate schedule. */
  private suspend fun executeEndEvent(
      studentId: String,
      event: PersonalEvent,
      tasks: List<EventTask>,
      shouldSaveSnapshot: Boolean,
  ) {
    val now = clock.instant()
    val target = event.toStudyLogTarget()
    var isSuccess = true

    if (latestStudyLogs[event.id]?.isRunning == true) {
      val stopResult = studyLogRepository.stopInterval(studentId, event.id, now)
      if (stopResult.isFailure) isSuccess = false
    }
    if (shouldSaveSnapshot) {
      studyLogRepository.saveTasks(studentId, target, tasks)
    }
    if (!truncateEventSchedule(event, now)) {
      isSuccess = false
    }
    if (!isSuccess) {
      _uiState.update { it.copy(actionError = DashboardActionError.END_EVENT_FAILED) }
    }
  }

  /** Truncates [event]'s planned end time to [now] if currently active. */
  private suspend fun truncateEventSchedule(event: PersonalEvent, now: Instant): Boolean {
    if (!now.isAfter(event.details.startsAt) || !now.isBefore(event.details.endsAt)) {
      return true
    }
    val endsAt =
        now.truncatedTo(ChronoUnit.MINUTES).takeIf { it.isAfter(event.details.startsAt) } ?: now
    val saveResult =
        eventsRepository.saveEvent(
            event.copy(details = event.details.copy(endsAt = endsAt), updatedAt = now)
        )
    return saveResult.isSuccess
  }

  /** Toggles completion of the task at [taskIndex] for [eventId]. */
  fun toggleTask(eventId: String, taskIndex: Int) {
    val studentId = observedStudentId ?: return
    val event = latestEvents.firstOrNull { it.id == eventId } as? PersonalEvent ?: return
    if (taskIndex !in event.tasks.indices) return

    val currentCard = _uiState.value.currentSessions.firstOrNull { it.session.id == eventId }
    val shouldSaveSnapshot = currentCard?.canRecord == true || latestStudyLogs[event.id] != null
    val now = clock.instant()
    val updatedTasks = toggleTaskAtIndex(event.tasks, taskIndex, now)

    viewModelScope.launch { executeToggleTask(studentId, event, updatedTasks, shouldSaveSnapshot) }
  }

  /** Toggles completion timestamp for the task at [targetIndex]. */
  private fun toggleTaskAtIndex(
      tasks: List<EventTask>,
      targetIndex: Int,
      now: Instant,
  ): List<EventTask> = tasks.mapIndexed { idx, task ->
    if (idx == targetIndex) {
      task.copy(completedAt = if (task.isCompleted) null else now)
    } else {
      task
    }
  }

  /** Executes coroutine actions to persist updated task list in events and study logs. */
  private suspend fun executeToggleTask(
      studentId: String,
      event: PersonalEvent,
      updatedTasks: List<EventTask>,
      shouldSaveSnapshot: Boolean,
  ) {
    val now = clock.instant()
    val target = event.toStudyLogTarget()
    val updateResult = eventsRepository.updateEventTasks(studentId, event.id, updatedTasks, now)
    val saveResultSuccess =
        if (shouldSaveSnapshot) {
          studyLogRepository.saveTasks(studentId, target, updatedTasks).isSuccess
        } else {
          true
        }

    if (updateResult.isFailure || !saveResultSuccess) {
      _uiState.update { it.copy(actionError = DashboardActionError.SAVE_TASKS_FAILED) }
    }
  }

  /** Maps a [PersonalEvent] to a [StudyLogTarget]. */
  private fun PersonalEvent.toStudyLogTarget(): StudyLogTarget =
      StudyLogTarget(
          eventId = id,
          eventType = details.type,
          subject = details.subject,
          plannedStart = details.startsAt,
          plannedEnd = details.endsAt,
      )

  init {
    viewModelScope.launch {
      var lastHandledRetry = retryRequest.value
      try {
        combine(
                authRepository.currentUser,
                currentDate,
                retryRequest,
            ) { user, date, retryCount ->
              Triple(user, date, retryCount)
            }
            .collectLatest { (user, date, retryCount) ->
              val isRetry = retryCount != lastHandledRetry
              lastHandledRetry = retryCount
              observeDate(user?.uid, date, isRetry)
            }
      } catch (exception: CancellationException) {
        throw exception
      } catch (_: Exception) {
        showLoadError()
      }
    }
    viewModelScope.launch {
      minuteTicks.collect {
        val now = clock.instant().truncatedTo(ChronoUnit.MINUTES)
        autoCloseOvershoots(now)
        updateCurrentSessions()
      }
    }
  }

  private val inFlightAutoCloses = mutableSetOf<String>()
  private var preferencesJob: Job? = null
  private var decisionsJob: Job? = null
  private var scheduleJob: Job? = null
  private var logsJob: Job? = null

  /** Resets state or preserves error state during retry, then observes today's sessions. */
  private fun observeDate(
      studentId: String?,
      date: LocalDate,
      isRetry: Boolean,
  ) {
    if (studentId.isNullOrBlank()) {
      resetSignedOutState()
      return
    }

    prepareObserveDateState(studentId, isRetry)
    launchObservationJobs(studentId, date)
  }

  /** Clears events and resets UI state when the user is signed out. */
  private fun resetSignedOutState() {
    clearEvents()
    observedStudentId = null
    participantsController.resetForAuthChange()
    _uiState.value =
        DashboardUiState(
            sessions = emptyList(),
            currentSessions = emptyList(),
            isLoading = false,
            error = null,
            midnightDelay = calculateMidnightDelay(),
        )
  }

  /** Updates observed student ID and initializes UI state before launching observation jobs. */
  private fun prepareObserveDateState(studentId: String, isRetry: Boolean) {
    if (studentId != observedStudentId) {
      clearEvents()
      observedStudentId = studentId
      resetBreakSettings()
      participantsController.resetForAuthChange()
    }
    if (isRetry) {
      _uiState.update { it.copy(isLoading = true) }
    } else {
      _uiState.value =
          DashboardUiState(
              sessions = emptyList(),
              currentSessions = emptyList(),
              isLoading = true,
              error = null,
              midnightDelay = calculateMidnightDelay(),
          )
    }
  }

  /** Launches background observation jobs for user preferences, decisions, logs, and schedule. */
  private fun launchObservationJobs(studentId: String, date: LocalDate) {
    launchPreferencesJob(studentId)
    launchDecisionsJob(studentId)
    launchLogsJob(studentId, date)
    launchScheduleJob(studentId, date)
  }

  /** Launches job to load user break preferences. */
  private fun launchPreferencesJob(studentId: String) {
    preferencesJob?.cancel()
    preferencesJob = viewModelScope.launch {
      loadPreferences(studentId)
      updateCurrentSessions()
    }
  }

  /** Launches job to observe subject tracking decisions. */
  private fun launchDecisionsJob(studentId: String) {
    decisionsJob?.cancel()
    decisionsJob = viewModelScope.launch {
      try {
        trackedSubjectRepository.observeDecisions(studentId).collect { result ->
          latestSubjectDecisions = result.getOrDefault(SubjectDecisions())
          updateCurrentSessions()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        // Ignore decisions error
      }
    }
  }

  /** Launches job to observe study logs around the selected date. */
  private fun launchLogsJob(studentId: String, date: LocalDate) {
    logsJob?.cancel()
    logsJob = viewModelScope.launch {
      try {
        val startOfDay =
            date
                .atStartOfDay(clock.zone)
                .toInstant()
                .minus(JavaDuration.ofDays(DashboardViewModelConstants.LOG_WINDOW_PREVIOUS_DAYS))
        val endOfDay =
            date
                .plusDays(DashboardViewModelConstants.LOG_WINDOW_NEXT_DAYS)
                .atStartOfDay(clock.zone)
                .toInstant()
        studyLogRepository.observeLogs(studentId, startOfDay, endOfDay).collect { result ->
          val logs = result.getOrDefault(emptyList())
          latestStudyLogs = logs.associateBy { it.eventId }
          val now = clock.instant().truncatedTo(ChronoUnit.MINUTES)
          autoCloseOvershoots(now)
          updateCurrentSessions()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        // Ignore logs error
      }
    }
  }

  /** Launches job to observe today's schedule from GetUserScheduleUseCase. */
  private fun launchScheduleJob(studentId: String, date: LocalDate) {
    scheduleJob?.cancel()
    scheduleJob = viewModelScope.launch {
      try {
        getUserSchedule(studentId, date).collect(::updateSessions)
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        showLoadError()
      }
    }
  }

  /** Returns the default break settings used before preferences are available. */
  private fun defaultBreakSettings(): Pair<JavaDuration, JavaDuration> =
      JavaDuration.ofMinutes(PreferenceDefaults.DEFAULT_FREQUENCY_MINUTES.toLong()) to
          JavaDuration.ofMinutes(PreferenceDefaults.DEFAULT_BREAK_MINUTES.toLong())

  /** Resets break settings when observing a different user. */
  private fun resetBreakSettings() {
    val (frequency, length) = defaultBreakSettings()
    breakFrequency = frequency
    breakLength = length
  }

  /** Loads break settings, falling back silently to the documented defaults. */
  private suspend fun loadPreferences(studentId: String) {
    val preferences =
        try {
          preferencesRepository.getPreferences(studentId).getOrNull()
        } catch (exception: CancellationException) {
          throw exception
        } catch (_: Exception) {
          null
        }
    breakFrequency =
        JavaDuration.ofMinutes(
            (preferences?.breakFrequencyMinutes ?: PreferenceDefaults.DEFAULT_FREQUENCY_MINUTES)
                .toLong()
        )
    breakLength =
        JavaDuration.ofMinutes(
            (preferences?.breakLengthMinutes ?: PreferenceDefaults.DEFAULT_BREAK_MINUTES).toLong()
        )
  }

  /** Converts incoming domain [Event] items to display-ready [DashboardSession] models. */
  private fun updateSessions(result: Result<List<Event>>) {
    result.fold(
        onSuccess = { events ->
          latestEvents = events
          val sessions = events.map(::toDashboardSession)
          _uiState.update {
            it.copy(
                sessions = sessions,
                currentSessions = currentSessions(events),
                isLoading = false,
                error = null,
                midnightDelay = calculateMidnightDelay(),
            )
          }
          participantsController.refresh()
        },
        onFailure = { showLoadError() },
    )
  }

  /** Converts one domain event to the dashboard display model. */
  private fun toDashboardSession(event: Event): DashboardSession {
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(clock.zone)
    return DashboardSession(
        id = event.id,
        startTime = timeFormatter.format(event.details.startsAt),
        endTime = timeFormatter.format(event.details.endsAt),
        subject = event.details.subject,
        eventType = event.details.type,
        location = event.details.location,
        isClickable = true,
        participantCount = (event as? GroupSession)?.memberIds?.size,
        eventKind = if (event is GroupSession) EventKind.GROUP_SESSION else EventKind.PERSONAL,
    )
  }

  /** Recomputes the current-session projection from the retained event list. */
  private fun updateCurrentSessions() {
    _uiState.update { it.copy(currentSessions = currentSessions(latestEvents)) }
  }

  /** Auto-closes running logs whose plannedEnd + 2h has passed. */
  private fun autoCloseOvershoots(now: Instant) {
    val studentId = observedStudentId ?: return
    latestStudyLogs.values.forEach { log ->
      if (!log.isRunning) return@forEach
      val autoCloseTime =
          log.plannedEnd.plus(
              JavaDuration.ofHours(DashboardViewModelConstants.RUNNING_SESSION_OVERSHOOT_HOURS)
          )
      if (!now.isBefore(autoCloseTime) && inFlightAutoCloses.add(log.eventId)) {
        viewModelScope.launch {
          try {
            studyLogRepository.stopInterval(studentId, log.eventId, autoCloseTime)
          } finally {
            inFlightAutoCloses.remove(log.eventId)
          }
        }
      }
    }
  }

  /** Maps events covering the current minute to sessions with their ring state. */
  private fun currentSessions(events: List<Event>): List<CurrentSession> {
    val now = clock.instant().truncatedTo(ChronoUnit.MINUTES)
    val studentId = observedStudentId ?: return emptyList()

    // Filter covering or active overtime sessions
    val activeEvents = events.filter { event ->
      val startsAt = event.details.startsAt
      val endsAt = event.details.endsAt
      val log = latestStudyLogs[event.id]
      val isRunningOvertime =
          log?.isRunning == true &&
              !now.isBefore(endsAt) &&
              now.isBefore(
                  endsAt.plus(
                      JavaDuration.ofHours(
                          DashboardViewModelConstants.RUNNING_SESSION_OVERSHOOT_HOURS
                      )
                  )
              )
      val isNormalCurrent = !now.isBefore(startsAt) && now.isBefore(endsAt)
      isNormalCurrent || isRunningOvertime
    }

    val mappedSessions = activeEvents.map { event ->
      val startsAt = event.details.startsAt
      val endsAt = event.details.endsAt
      val log = latestStudyLogs[event.id]
      val canRecord =
          event is PersonalEvent && latestSubjectDecisions.isTracked(event.details.subject)
      val tasks = (event as? PersonalEvent)?.tasks ?: emptyList()

      CurrentSession(
          session = toDashboardSession(event),
          ring =
              StudyRingCalculator.compute(
                  startsAt,
                  endsAt,
                  now,
                  breakFrequency,
                  breakLength,
              ),
          canRecord = canRecord,
          isBlockedByOtherRunning = false,
          isRecording = log?.isRunning == true,
          studiedSeconds = log?.studiedSeconds ?: 0L,
          tasks = tasks,
          ownerId = (event as? PersonalEvent)?.ownerId ?: studentId,
          intervals = log?.intervals ?: emptyList(),
      )
    }

    // Sort by priority descending (SubjectDecisions.priorityOf), then startTime, then id
    val sortedSessions =
        mappedSessions.sortedWith(
            compareByDescending<CurrentSession> { session ->
                  latestSubjectDecisions.priorityOf(session.session.subject)?.value
                      ?: DashboardViewModelConstants.DEFAULT_SUBJECT_PRIORITY
                }
                .thenBy { it.session.startTime }
                .thenBy { it.session.id }
        )

    // Enforce mutual exclusion
    val anyRunning = sortedSessions.any { it.isRecording }
    return sortedSessions.map { session ->
      session.copy(isBlockedByOtherRunning = anyRunning && !session.isRecording)
    }
  }

  /** Drops retained events so ticks cannot resurrect data from an old user or failed load. */
  private fun clearEvents() {
    decisionsJob?.cancel()
    decisionsJob = null
    scheduleJob?.cancel()
    scheduleJob = null
    logsJob?.cancel()
    logsJob = null
    latestEvents = emptyList()
    latestSubjectDecisions = SubjectDecisions()
    latestStudyLogs = emptyMap()
  }

  /** Clears stale sessions and sets the error state. */
  private fun showLoadError() {
    clearEvents()
    _uiState.update {
      it.copy(
          sessions = emptyList(),
          currentSessions = emptyList(),
          isLoading = false,
          error = DashboardViewModelError.LOAD_SESSIONS_FAILED,
      )
    }
  }
}

private object DashboardViewModelConstants {
  /** Number of days before the selected date to include in the study log observation window. */
  const val LOG_WINDOW_PREVIOUS_DAYS = 1L

  /**
   * Number of days after the selected date to cap the half-open `[from, to)` study log observation
   * window (covers today and tomorrow up to midnight).
   */
  const val LOG_WINDOW_NEXT_DAYS = 2L

  /** Number of days to advance from today to calculate the next midnight. */
  const val MIDNIGHT_ADVANCE_DAYS = 1L

  /**
   * Maximum hours past planned end time a session is allowed to auto-record before auto-closing.
   */
  const val RUNNING_SESSION_OVERSHOOT_HOURS = 2L

  /** Default priority rank assigned when no subject priority decision is set. */
  const val DEFAULT_SUBJECT_PRIORITY = 0
}

/**
 * Factory creating [DashboardViewModel] with injected dependencies.
 *
 * @property authRepository source for the current authenticated user.
 * @property getUserSchedule use case combining personal events and joined group sessions.
 * @property preferencesRepository source for break settings, read in parallel with the schedule;
 *   documented defaults are used until preferences arrive.
 * @property trackedSubjectRepository source for subject tracking decisions and priorities.
 * @property studyLogRepository source for session time tracking logs and task snapshots.
 * @property clock provider for current time and time zone calculations.
 * @property minuteTicks emits at each minute boundary; injected for tests.
 */
class DashboardViewModelFactory(
    private val authRepository: AuthRepository,
    private val getUserSchedule: GetUserScheduleUseCase,
    private val preferencesRepository: PreferencesRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val minuteTicks: Flow<Unit> = minuteTicks(clock),
    private val trackedSubjectRepository: TrackedSubjectRepository? = null,
    private val studyLogRepository: StudyLogRepository? = null,
    private val eventsRepository: EventsRepository? = null,
    private val profileRepository: ProfileRepository? = null,
) : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == DashboardViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return DashboardViewModel(
        authRepository = authRepository,
        getUserSchedule = getUserSchedule,
        preferencesRepository = preferencesRepository,
        clock = clock,
        minuteTicks = minuteTicks,
        trackedSubjectRepository =
            trackedSubjectRepository ?: TrackedSubjectRepositoryProvider.getRepository(),
        studyLogRepository = studyLogRepository ?: StudyLogRepositoryProvider.getRepository(),
        eventsRepository = eventsRepository ?: EventsRepositoryProvider.getRepository(),
        profileRepository = profileRepository,
    )
        as T
  }
}

/** Returns the dashboard ViewModel backed by the app's shared repository wiring. */
@Composable
fun dashboardViewModel(): DashboardViewModel =
    viewModel(
        factory =
            DashboardViewModelFactory(
                authRepository = AuthRepositoryProvider.getRepository(LocalContext.current),
                getUserSchedule = GetUserScheduleUseCase(),
                preferencesRepository = PreferencesRepositoryProvider.getRepository(),
                trackedSubjectRepository = TrackedSubjectRepositoryProvider.getRepository(),
                studyLogRepository = StudyLogRepositoryProvider.getRepository(),
                eventsRepository = EventsRepositoryProvider.getRepository(),
            )
    )
