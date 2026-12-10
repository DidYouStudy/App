// Co-authored-by: Claude AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: OpenAI Codex
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.model.preferences.TimeOfDay
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.SubjectPriority
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.sharedComponents.SecondaryMediumTopAppBar
import com.android.sample.ui.sharedComponents.SegmentedChoiceRow
import com.android.sample.ui.sharedComponents.rememberIsOffline
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/*
   Actual stateful preference screen
*/
/**
 * Displays the preference screen, loading saved preferences and allowing the user to edit and save
 * them.
 *
 * @param modifier Modifier applied to the screen and its content.
 * @param viewModel ViewModel that loads and updates the user's preferences.
 * @param onImportClick Called when the user requests to import a schedule.
 * @param onSaved Called after the user saves the edited preferences.
 * @param onBack Called when the user taps the back button. When non-null the screen is in edit mode
 *   (opened from Settings): it shows a back button and the edit title instead of the onboarding
 *   title, and Save stays disabled until something changes. When null (first-time onboarding) there
 *   is no way back.
 */
@Composable
fun PreferencesScreen(
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = preferencesViewModel(),
    onImportClick: () -> Unit,
    onSaved: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
  Scaffold(
      topBar = {
        val isOffline = rememberIsOffline()
        SecondaryMediumTopAppBar(
            isOffline = isOffline,
            title =
                stringResource(
                    id =
                        if (onBack == null) R.string.preferences_header
                        else R.string.preferences_edit_header
                ),
            titleTestTag = Tags.PREFERENCE_TITLE,
            onBackClick = onBack,
        )
      },
      modifier = modifier.fillMaxSize(),
      content = { pd ->
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
        val subjects by viewModel.subjects.collectAsStateWithLifecycle()
        val hasSubjectChanges by viewModel.hasSubjectChanges.collectAsStateWithLifecycle()
        val subjectsSaveFailed by viewModel.subjectsSaveFailed.collectAsStateWithLifecycle()
        val locationSearchResults by viewModel.locationSearchResults.collectAsStateWithLifecycle()

        when (val state = uiState) {
          // if the screen should be loading
          is PreferencesUiState.Loading ->
              Box(modifier.fillMaxSize().padding(pd), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
              }

          // if an error occurred
          is PreferencesUiState.Error ->
              Column(
                  modifier.fillMaxSize().padding(pd),
                  verticalArrangement = Arrangement.Center,
                  horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(stringResource(id = state.error.toMessageRes()))
                Button(
                    onClick = viewModel::loadPreferences,
                ) {
                  Text(stringResource(id = R.string.preferences_retry_button_on_error))
                }
              }

          is PreferencesUiState.Success -> {
            var draft by
                rememberSaveable(state.preferences, stateSaver = UserPreferencesSaver) {
                  mutableStateOf(state.preferences)
                }
            var showLocations by rememberSaveable { mutableStateOf(false) }
            if (showLocations) {
              PreferredLocationsDialog(
                  initialLocations = draft.preferredLocations,
                  searchResults = locationSearchResults,
                  onSearchQueryChange = viewModel::searchLocations,
                  onDone = {
                    draft = draft.copy(preferredLocations = it)
                    showLocations = false
                    viewModel.clearLocationSearch()
                  },
                  onDismiss = {
                    showLocations = false
                    viewModel.clearLocationSearch()
                  },
              )
            }
            PreferenceScreenStateless(
                selectedStudyTimes = draft.preferredStudyTimes.map { StudyTime.from(it) },
                selectedSessionLength = SessionLength.fromMinutes(draft.sessionLengthMinutes),
                selectedBreakDuration = BreakDuration.fromMinutes(draft.breakLengthMinutes),
                selectedBreakFrequency = BreakFrequency.fromMinutes(draft.breakFrequencyMinutes),
                selectedTrackedEventTypes = draft.trackedEventTypes,
                onImportClick = onImportClick,
                preferredLocations = draft.preferredLocations,
                onAddLocationClick = { showLocations = true },
                onStudyTimeToggle = { time ->
                  val tod = time.timeOfDay
                  draft =
                      draft.copy(
                          preferredStudyTimes =
                              if (tod in draft.preferredStudyTimes) draft.preferredStudyTimes - tod
                              else draft.preferredStudyTimes + tod
                      )
                },
                onSessionLengthSelect = { draft = draft.copy(sessionLengthMinutes = it.minutes) },
                onBreakDurationSelect = { draft = draft.copy(breakLengthMinutes = it.minutes) },
                onBreakFrequencySelect = { draft = draft.copy(breakFrequencyMinutes = it.minutes) },
                subjects = subjects,
                onSubjectAdd = viewModel::addSubject,
                onSubjectToggle = viewModel::toggleSubject,
                onSubjectPriorityChange = viewModel::setSubjectPriority,
                subjectsSaveFailed = subjectsSaveFailed,
                onTrackedEventTypeToggle = { eventType ->
                  draft =
                      draft.copy(
                          trackedEventTypes =
                              if (eventType in draft.trackedEventTypes)
                                  draft.trackedEventTypes.filterNot { it == eventType }
                              else draft.trackedEventTypes + eventType
                      )
                },
                onSaveClick = { viewModel.updatePreferences(draft, onSaved) },
                saveEnabled =
                    !isSaving &&
                        canSavePreferences(
                            draft,
                            state.preferences,
                            isEditing = onBack != null,
                            hasOtherChanges = hasSubjectChanges,
                        ),
                modifier = modifier.padding(pd),
            )
          }
        }
      },
  )
}

/*
   Stateless preference screen used for the Success state and for previewing
*/
/**
 * Displays the preference controls for an already-loaded preference state.
 *
 * @param modifier Modifier applied to the screen content.
 * @param selectedStudyTimes Currently selected study times.
 * @param selectedSessionLength Currently selected study session length.
 * @param selectedBreakDuration Currently selected break duration.
 * @param selectedBreakFrequency Currently selected break frequency.
 * @param selectedTrackedEventTypes Currently selected event types to track.
 * @param onImportClick Called when the user requests to import a schedule.
 * @param onAddLocationClick Called when the user requests to add study locations.
 * @param preferredLocations Current draft preferred locations, shown below the Add button.
 * @param onStudyTimeToggle Called when a study-time option is toggled.
 * @param onSessionLengthSelect Called when a session length is selected.
 * @param onBreakDurationSelect Called when a break duration is selected.
 * @param onBreakFrequencySelect Called when a break frequency is selected.
 * @param onTrackedEventTypeToggle Called when a tracked event type chip is toggled.
 * @param onSaveClick Called when the user saves the selected preferences.
 * @param subjects Subjects of the "Choose subjects to track" section, sorted.
 * @param onSubjectAdd Called with a typed subject name; returns true if it was accepted.
 * @param onSubjectToggle Called with a subject's spelling when its checkbox is tapped.
 * @param onSubjectPriorityChange Called with a tracked subject's spelling and the priority button
 *   (1 to 5) the student tapped.
 * @param subjectsSaveFailed Whether saving the subjects or their priorities failed.
 * @param saveEnabled Whether the Save button accepts taps (false while saving or when the current
 *   selection cannot be saved). The pinned Save area is opaque and absorbs touches in both states,
 *   so scrolled content never shows through it nor receives taps meant for it.
 */
@Composable
fun PreferenceScreenStateless(
    modifier: Modifier = Modifier,
    selectedStudyTimes: List<StudyTime>,
    selectedSessionLength: SessionLength,
    selectedBreakDuration: BreakDuration,
    selectedBreakFrequency: BreakFrequency,
    selectedTrackedEventTypes: List<EventType> = PreferenceDefaults.DEFAULT_TRACKED_EVENT_TYPES,
    onImportClick: () -> Unit,
    onAddLocationClick: () -> Unit,
    preferredLocations: List<String> = emptyList(),
    onStudyTimeToggle: (StudyTime) -> Unit,
    onSessionLengthSelect: (SessionLength) -> Unit,
    onBreakDurationSelect: (BreakDuration) -> Unit,
    onBreakFrequencySelect: (BreakFrequency) -> Unit,
    onTrackedEventTypeToggle: (EventType) -> Unit = {},
    onSaveClick: () -> Unit,
    saveEnabled: Boolean = true,
    subjects: List<TrackedSubjectItem> = emptyList(),
    onSubjectAdd: (String) -> Boolean = { false },
    onSubjectToggle: (String) -> Unit = {},
    onSubjectPriorityChange: (String, SubjectPriority) -> Unit = { _, _ -> },
    subjectsSaveFailed: Boolean = false,
) {
  var showImportHelp by rememberSaveable { mutableStateOf(false) }

  if (showImportHelp) {
    ScheduleImportHelpDialog(onDismiss = { showImportHelp = false })
  }

  // outer box which contains the full screen content
  Box(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .testTag(Tags.PREFERENCE_SCREEN),
  ) {

    // inner container for the preference content
    Column(modifier = Modifier.fillMaxSize()) {

      // component which contains the scrollable content
      Column(
          modifier =
              Modifier.weight(1f)
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = Spacing.large, vertical = Spacing.small)
                  .testTag(Tags.PREFERENCE_SCROLL_CONTAINER),
          verticalArrangement = Arrangement.spacedBy(Spacing.small),
      ) {
        // import schedule section
        SectionLabel(
            stringResource(id = R.string.preferences_import_schedule_label),
            Tags.IMPORT_SCHEDULE_LABEL,
        )
        ImportScheduleRow(
            onImportClick = onImportClick,
            onHelpClick = { showImportHelp = true },
        )
        Text(
            text = stringResource(R.string.preferences_import_schedule_file_type),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // add study locations section
        SectionLabel(
            stringResource(id = R.string.preferences_add_study_locations_label),
            Tags.STUDY_LOCATIONS_LABEL,
        )
        WidePillButton(
            stringResource(id = R.string.preferences_add_study_locations_button),
            onAddLocationClick,
            Tags.ADD_STUDY_LOCATION_BUTTON,
        )
        preferredLocations.forEach { name ->
          Text(
              text = name,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(Tags.preferredLocationSaved(name)),
          )
        }

        // time_of_day preference section
        SectionLabel(
            stringResource(id = R.string.preferences_study_time_label),
            Tags.STUDY_TIME_LABEL,
        )
        MultiChoiceRow(
            options = StudyTime.entries,
            selected = selectedStudyTimes.toSet(),
            onToggle = onStudyTimeToggle,
        )

        // study_length preference section
        SectionLabel(
            stringResource(id = R.string.preferences_session_length_label),
            Tags.SESSION_LENGTH_LABEL,
        )
        SingleChoiceRow(
            options = SessionLength.entries,
            selected = selectedSessionLength,
            onSelect = onSessionLengthSelect,
        )

        // break_duration preference section
        SectionLabel(
            stringResource(id = R.string.preferences_break_duration_label),
            Tags.BREAK_DURATION_LABEL,
        )
        SingleChoiceRow(
            options = BreakDuration.entries,
            selected = selectedBreakDuration,
            onSelect = onBreakDurationSelect,
        )

        // break_frequency preference section
        SectionLabel(
            stringResource(id = R.string.preferences_break_frequency_label),
            Tags.BREAK_FREQUENCY_LABEL,
        )
        SingleChoiceRow(
            options = BreakFrequency.entries,
            selected = selectedBreakFrequency,
            onSelect = onBreakFrequencySelect,
        )

        // tracked_event_types preference section
        SectionLabel(
            stringResource(id = R.string.preferences_tracked_event_types_label),
            Tags.TRACKED_EVENT_TYPES_LABEL,
        )
        SegmentedChoiceRow(
            items = TrackedEventType.entries,
            isSelected = { it.eventType in selectedTrackedEventTypes },
            onClick = { onTrackedEventTypeToggle(it.eventType) },
            label = { stringResource(it.labelRes) },
            testTag = { it.testTag },
            role = Role.Checkbox,
            modifier = Modifier.testTag(Tags.TRACKED_EVENT_TYPES_ROW),
            itemWidth = Dimens.preferencesEventTypeChipWidth,
        )

        // choose subjects to track section
        TrackedSubjectsSection(
            subjects = subjects,
            onAdd = onSubjectAdd,
            onToggle = onSubjectToggle,
            onPriorityChange = onSubjectPriorityChange,
        )

        // Keeps the last row clear of the pinned Save button
        Spacer(Modifier.height(Dimens.fabClearance))
      }
    }

    // Save button, with the subjects error right above it so a failure is seen wherever the
    // student edited the list. The area has a solid background so scrolled content is clipped
    // above it, and a pointer handler so a disabled (non-clickable) Save button does not
    // let taps through to the controls scrolled behind it.
    Column(
        modifier =
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                  awaitPointerEventScope {
                    while (true) {
                      awaitPointerEvent().changes.forEach { it.consume() }
                    }
                  }
                }
                .padding(Spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
      if (subjectsSaveFailed) {
        Text(
            text = stringResource(R.string.preferences_subjects_save_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(Tags.SUBJECTS_SAVE_ERROR),
        )
      }
      WidePillButton(
          text = stringResource(id = R.string.preferences_save_button),
          onClick = onSaveClick,
          testTag = Tags.SAVE_BUTTON,
          enabled = saveEnabled,
          emphasized = true,
      )
    }
  }
}

/**
 * Displays the schedule import action alongside its help button.
 *
 * @param onImportClick Called when the import button is tapped.
 * @param onHelpClick Called when the help button is tapped.
 */
@Composable
private fun ImportScheduleRow(onImportClick: () -> Unit, onHelpClick: () -> Unit) {
  Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(Spacing.small),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    WidePillButton(
        text = stringResource(id = R.string.preferences_import_schedule_button),
        onClick = onImportClick,
        testTag = Tags.IMPORT_SCHEDULE_BUTTON,
        modifier = Modifier.weight(1f),
    )
    FilledTonalIconButton(
        onClick = onHelpClick,
        modifier =
            Modifier.size(Dimens.preferencesWideButtonHeight)
                .testTag(Tags.IMPORT_SCHEDULE_HELP_BUTTON),
    ) {
      Icon(
          imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
          contentDescription =
              stringResource(R.string.preferences_import_schedule_help_description),
      )
    }
  }
}

private const val KEY_USER_ID = "userId"
private const val KEY_PREFERRED_STUDY_TIMES = "preferredStudyTimes"
private const val KEY_PREFERRED_LOCATIONS = "preferredLocations"
private const val KEY_SESSION_LENGTH_MINUTES = "sessionLengthMinutes"
private const val KEY_BREAK_LENGTH_MINUTES = "breakLengthMinutes"
private const val KEY_BREAK_FREQUENCY_MINUTES = "breakFrequencyMinutes"
private const val KEY_TRACKED_EVENT_TYPES = "trackedEventTypes"

/**
 * [Saver] for [UserPreferences] so unsaved draft selections on [PreferencesScreen] survive
 * configuration changes such as screen rotation.
 */
private val UserPreferencesSaver: Saver<UserPreferences, Any> =
    mapSaver(
        save = { prefs ->
          mapOf(
              KEY_USER_ID to prefs.userId,
              KEY_PREFERRED_STUDY_TIMES to ArrayList(prefs.preferredStudyTimes.map { it.name }),
              KEY_PREFERRED_LOCATIONS to ArrayList(prefs.preferredLocations),
              KEY_SESSION_LENGTH_MINUTES to prefs.sessionLengthMinutes,
              KEY_BREAK_LENGTH_MINUTES to prefs.breakLengthMinutes,
              KEY_BREAK_FREQUENCY_MINUTES to prefs.breakFrequencyMinutes,
              KEY_TRACKED_EVENT_TYPES to ArrayList(prefs.trackedEventTypes.map { it.name }),
          )
        },
        restore = { saved ->
          @Suppress("UNCHECKED_CAST")
          UserPreferences(
              userId = saved[KEY_USER_ID] as String,
              preferredStudyTimes =
                  (saved[KEY_PREFERRED_STUDY_TIMES] as List<String>).map { TimeOfDay.valueOf(it) },
              preferredLocations = saved[KEY_PREFERRED_LOCATIONS] as List<String>,
              sessionLengthMinutes = saved[KEY_SESSION_LENGTH_MINUTES] as Int,
              breakLengthMinutes = saved[KEY_BREAK_LENGTH_MINUTES] as Int,
              breakFrequencyMinutes = saved[KEY_BREAK_FREQUENCY_MINUTES] as Int,
              trackedEventTypes =
                  (saved[KEY_TRACKED_EVENT_TYPES] as List<String>).map { EventType.valueOf(it) },
          )
        },
    )

/*
   Preview with the selected preferences and the subject cards (tracked ones with their priority,
   untracked ones without) being the ones from the mockup on Figma
*/

@Preview(heightDp = 1350)
@Composable
private fun PreferencesScreenPreview() {
  PreferencesScreenPreviewContent(saveEnabled = true)
}

/**
 * Preview of the edit mode with nothing to save yet, on a screen short enough for the content to
 * scroll behind the disabled Save button, which must stay opaque.
 */
@Preview(heightDp = Dimens.PREFERENCES_DISABLED_SAVE_PREVIEW_HEIGHT_DP)
@Composable
private fun PreferencesScreenSaveDisabledPreview() {
  PreferencesScreenPreviewContent(saveEnabled = false)
}

/**
 * Shared content of the previews, with the mockup's preferences and subjects.
 *
 * @param saveEnabled Whether the Save button is enabled.
 */
@Composable
private fun PreferencesScreenPreviewContent(saveEnabled: Boolean) {
  MaterialTheme {
    PreferenceScreenStateless(
        selectedStudyTimes = listOf(StudyTime.MORNING, StudyTime.AFTERNOON),
        selectedSessionLength = SessionLength.ONE_HOUR,
        selectedBreakDuration = BreakDuration.TEN_MIN,
        selectedBreakFrequency = BreakFrequency.EVERY_45_MIN,
        selectedTrackedEventTypes = PreferenceDefaults.DEFAULT_TRACKED_EVENT_TYPES,
        onImportClick = {},
        onAddLocationClick = {},
        onStudyTimeToggle = {},
        onSessionLengthSelect = {},
        onBreakDurationSelect = {},
        onBreakFrequencySelect = {},
        onTrackedEventTypeToggle = {},
        onSaveClick = {},
        saveEnabled = saveEnabled,
        subjects =
            listOf(
                TrackedSubjectItem("Algebra", tracked = true, priority = SubjectPriority(5)),
                TrackedSubjectItem("CompSec", tracked = true, priority = SubjectPriority(4)),
                TrackedSubjectItem("ModStoch", tracked = true),
                TrackedSubjectItem("SHS", tracked = false),
                TrackedSubjectItem("SwEnt", tracked = false),
            ),
    )
  }
}
