// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.EventsRepositoryProvider
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.session.minuteTicks
import com.android.sample.model.stats.SessionFocusStat
import com.android.sample.model.stats.StatsInput
import com.android.sample.model.stats.StatsRange
import com.android.sample.model.stats.StudyStatisticsCalculator
import com.android.sample.model.stats.observeLogsWithMoved
import com.android.sample.model.studylog.StudyLog
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogRepositoryProvider
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.SubjectKey
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.model.subject.TrackedSubjectRepositoryProvider
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Failures of the subject detail screen that the UI maps to localized messages. */
enum class SubjectStatsDetailError {
  /** The events, study logs or subject decisions of the selected week could not be observed. */
  LOAD_FAILED,
}

/** Tunable values of [SubjectStatsDetailViewModel]. */
object SubjectStatsDetailConstants {
  /** Number of weeks offered as chips, the current week included (about one semester). */
  const val WEEK_CHIP_COUNT = 22
}

/**
 * State of the subject detail statistics screen.
 *
 * @property subject the subject being shown, as passed to the screen.
 * @property weeks Mondays of the selectable weeks, the current week first, then earlier weeks.
 * @property selectedWeek Monday of the selected week; always one of [weeks].
 * @property sessions the subject's counted sessions of [selectedWeek], ordered by start.
 * @property sessionFeedback the text feedback the student left, by event id; sessions without
 *   feedback have no entry.
 * @property isLoading true until the selected week's data first arrives.
 * @property isSignedOut true when nobody is signed in, so there is nothing to show.
 * @property error the last load failure, cleared by the next successful load or a retry; the last
 *   [sessions] are kept so cached data stays visible.
 */
data class SubjectStatsDetailUiState(
    val subject: String,
    val weeks: List<LocalDate> = emptyList(),
    val selectedWeek: LocalDate,
    val sessions: List<SessionFocusStat> = emptyList(),
    val sessionFeedback: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val isSignedOut: Boolean = false,
    val error: SubjectStatsDetailError? = null,
) {
  /** True when the week has loaded and holds no counted session for the subject. */
  val isEmptyWeek: Boolean
    get() = !isLoading && !isSignedOut && error == null && sessions.isEmpty()
}

/**
 * Owns the data of the subject detail statistics screen: one tracked subject's session focus stats
 * for a selectable week.
 *
 * The weeks are computed from the injected [clock] (its time zone decides where a week starts), and
 * the sessions come from [StudyStatisticsCalculator], so the figures match the Dashboard's.
 *
 * @property subject the subject to show; matched to sessions ignoring case and surrounding
 *   whitespace like the calculator does.
 * @property authRepository source for the signed-in user.
 * @property preferencesRepository source for break settings and tracked event types; documented
 *   defaults are used if it fails.
 * @property trackedSubjectRepository source for the subject tracking decisions.
 * @property eventsRepository source for the personal events of the week.
 * @property studyLogRepository source for the study logs of the week.
 * @property clock provider for the current time and time zone.
 * @property minuteTicks emits at each minute boundary so sessions that just ended get counted;
 *   injected for tests.
 */
class SubjectStatsDetailViewModel(
    private val subject: String,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    trackedSubjectRepository: TrackedSubjectRepository? = null,
    studyLogRepository: StudyLogRepository? = null,
    eventsRepository: EventsRepository? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val minuteTicks: Flow<Unit> = minuteTicks(clock),
) : ViewModel() {
  private val trackedSubjectRepository: TrackedSubjectRepository =
      trackedSubjectRepository ?: TrackedSubjectRepositoryProvider.getRepository()
  private val studyLogRepository: StudyLogRepository =
      studyLogRepository ?: StudyLogRepositoryProvider.getRepository()
  private val eventsRepository: EventsRepository =
      eventsRepository ?: EventsRepositoryProvider.getRepository()

  private val currentWeek: LocalDate = mondayOf(LocalDate.now(clock))
  private val weeks: List<LocalDate> =
      List(SubjectStatsDetailConstants.WEEK_CHIP_COUNT) { currentWeek.minusWeeks(it.toLong()) }
  private val retryRequest = MutableStateFlow(0L)
  private val selectedWeek = MutableStateFlow(currentWeek)

  private val _uiState =
      MutableStateFlow(
          SubjectStatsDetailUiState(subject = subject, weeks = weeks, selectedWeek = currentWeek)
      )

  /** The subject's weekly sessions, the week chips and the loading, signed-out and error flags. */
  val uiState: StateFlow<SubjectStatsDetailUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      try {
        combine(authRepository.currentUser, selectedWeek, retryRequest) { user, week, retry ->
              Triple(user?.uid, week, retry)
            }
            .collectLatest { (userId, week, _) -> observeWeek(userId, week) }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        showLoadError()
      }
    }
  }

  /**
   * Selects the week starting on [monday] and loads its sessions. Ignored when it is not one of the
   * offered [SubjectStatsDetailUiState.weeks] or already selected.
   */
  fun selectWeek(monday: LocalDate) {
    if (monday !in weeks || monday == selectedWeek.value) return
    selectedWeek.value = monday
  }

  /** Observes the selected week again after a [SubjectStatsDetailError]. */
  fun retry() {
    retryRequest.update { it + 1 }
  }

  /** Resets the state for [week] and observes it, or shows the signed-out state if no [userId]. */
  private suspend fun observeWeek(userId: String?, week: LocalDate) {
    if (userId.isNullOrBlank()) {
      _uiState.value =
          SubjectStatsDetailUiState(
              subject = subject,
              weeks = weeks,
              selectedWeek = week,
              isLoading = false,
              isSignedOut = true,
          )
      return
    }
    _uiState.update {
      it.copy(
          selectedWeek = week,
          // Sessions of another week must not stay under this week's chip, even on failure.
          sessions = if (it.selectedWeek == week) it.sessions else emptyList(),
          sessionFeedback = if (it.selectedWeek == week) it.sessionFeedback else emptyMap(),
          isLoading = true,
          isSignedOut = false,
          error = null,
      )
    }
    val preferences = loadPreferences(userId)
    val range = StudyStatisticsCalculator.weekRange(week, clock.zone)
    try {
      combine(
              eventsRepository.observeEvents(userId, range.start, range.end),
              studyLogRepository.observeLogs(userId, range.start, range.end),
              trackedSubjectRepository.observeDecisions(userId),
          ) { events, logs, decisions ->
            Triple(events, logs, decisions)
          }
          .collectLatest { (events, logs, decisions) ->
            val eventList = events.getOrNull()
            val logList = logs.getOrNull()
            val decisionList = decisions.getOrNull()
            if (eventList == null || logList == null || decisionList == null) {
              // Keep the last sessions (possibly cached) and let the user retry.
              showLoadError()
              return@collectLatest
            }
            val input = statsInput(eventList, logList, decisionList, preferences)
            // The minute ticks are combined after the logs are gathered, so a tick recounts the
            // sessions without restarting the observation of the moved logs.
            studyLogRepository
                .observeLogsWithMoved(userId, eventList, input.logsByEventId) {
                  it.countsForThisSubject(input)
                }
                .combine(weekTicks(range)) { logs, _ -> logs }
                .collect { logs -> applySessions(range, input.copy(logsByEventId = logs)) }
          }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      showLoadError()
    }
  }

  /**
   * Emits right away, then at each minute boundary until [range] has ended: sessions only change
   * with time while the week is not over, and the ticks of a past week would only recount it.
   */
  private fun weekTicks(range: StatsRange): Flow<Unit> = flow {
    emit(Unit)
    if (clock.instant() < range.end) {
      emitAll(minuteTicks.takeWhile { clock.instant() < range.end })
    }
  }

  /** Whether the event is this screen's subject and may count in the statistics. */
  private fun PersonalEvent.countsForThisSubject(input: StatsInput): Boolean {
    val eventSubject = details.subject ?: return false
    return sameSubject(eventSubject) &&
        details.type in input.trackedEventTypes &&
        input.subjectDecisions.isTracked(eventSubject)
  }

  /** Publishes the subject's sessions of [range] computed from [input]. */
  private fun applySessions(range: StatsRange, input: StatsInput) {
    val sessions =
        StudyStatisticsCalculator.sessionStats(input, range, clock.instant()).filter {
          sameSubject(it.subject)
        }
    // The comment of each shown session's log; blank comments count as no feedback.
    val feedback =
        sessions
            .mapNotNull { stat ->
              input.logsByEventId[stat.eventId]
                  ?.comment
                  ?.takeIf { it.isNotBlank() }
                  ?.let { stat.eventId to it }
            }
            .toMap()
    _uiState.update {
      it.copy(sessions = sessions, sessionFeedback = feedback, isLoading = false, error = null)
    }
  }

  /** Builds the calculator input; the tracked event types come from the preferences. */
  private fun statsInput(
      events: List<PersonalEvent>,
      logs: List<StudyLog>,
      decisions: SubjectDecisions,
      preferences: UserPreferences,
  ) =
      StatsInput(
          events = events,
          logsByEventId = logs.associateBy { it.eventId },
          subjectDecisions = decisions,
          preferences = preferences,
          trackedEventTypes = preferences.trackedEventTypes,
      )

  /** Reads the preferences, falling back silently to the documented defaults. */
  private suspend fun loadPreferences(userId: String): UserPreferences =
      try {
        preferencesRepository.getPreferences(userId).getOrNull()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        null
      } ?: UserPreferences(userId = userId)

  /** Marks the load as failed, keeping the last sessions. */
  private fun showLoadError() {
    _uiState.update { it.copy(isLoading = false, error = SubjectStatsDetailError.LOAD_FAILED) }
  }

  /** Whether [other] is this screen's subject, compared the way the calculator groups subjects. */
  private fun sameSubject(other: String): Boolean = SubjectKey.of(other) == SubjectKey.of(subject)

  private companion object {
    /** Returns the Monday of the week containing [date]. */
    fun mondayOf(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())
  }
}

/**
 * Factory creating [SubjectStatsDetailViewModel] for one [subject] with injected dependencies.
 *
 * @property subject the subject to show.
 * @property authRepository source for the signed-in user.
 * @property preferencesRepository source for break settings and tracked event types.
 * @property trackedSubjectRepository source for subject tracking decisions; the app's shared one
 *   when null.
 * @property studyLogRepository source for study logs; the app's shared one when null.
 * @property eventsRepository source for personal events; the app's shared one when null.
 * @property clock provider for the current time and time zone.
 */
class SubjectStatsDetailViewModelFactory(
    private val subject: String,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val trackedSubjectRepository: TrackedSubjectRepository? = null,
    private val studyLogRepository: StudyLogRepository? = null,
    private val eventsRepository: EventsRepository? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    require(modelClass == SubjectStatsDetailViewModel::class.java) {
      "Unsupported ViewModel: ${modelClass.name}"
    }
    @Suppress("UNCHECKED_CAST")
    return SubjectStatsDetailViewModel(
        subject = subject,
        authRepository = authRepository,
        preferencesRepository = preferencesRepository,
        trackedSubjectRepository = trackedSubjectRepository,
        studyLogRepository = studyLogRepository,
        eventsRepository = eventsRepository,
        clock = clock,
    )
        as T
  }
}
