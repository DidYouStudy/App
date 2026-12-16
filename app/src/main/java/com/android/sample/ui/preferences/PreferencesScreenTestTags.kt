// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.preferences

object PreferencesScreenTestTags {
  // Screen / layout
  const val PREFERENCE_SCREEN = "preferenceScreen"
  const val PREFERENCE_TITLE = "preferenceTitle"
  const val PREFERENCE_SCROLL_CONTAINER = "preferenceScrollContainer"

  // Import course schedule
  const val IMPORT_SCHEDULE_LABEL = "importScheduleLabel"
  const val IMPORT_SCHEDULE_BUTTON = "importScheduleButton"

  // Import schedule help
  const val IMPORT_SCHEDULE_HELP_BUTTON = "importScheduleHelpButton"
  const val IMPORT_HELP_DIALOG = "importHelpDialog"
  const val IMPORT_HELP_ICON = "importHelpIcon"
  const val IMPORT_HELP_STEPS = "importHelpSteps"
  const val IMPORT_HELP_CONFIRM_BUTTON = "importHelpConfirmButton"

  /** Test tag of the text of step [number] (1 to 5), without its number. */
  fun importHelpStep(number: Int) = "importHelpStep_$number"

  // Add study locations
  const val STUDY_LOCATIONS_LABEL = "studyLocationsLabel"
  const val ADD_STUDY_LOCATION_BUTTON = "addStudyLocationButton"
  const val PREFERRED_LOCATIONS_DIALOG = "preferredLocationsDialog"
  const val PREFERRED_LOCATIONS_SEARCH_FIELD = "preferredLocationsSearchField"
  const val PREFERRED_LOCATIONS_EMPTY = "preferredLocationsEmpty"
  const val PREFERRED_LOCATIONS_NO_RESULTS = "preferredLocationsNoResults"
  const val PREFERRED_LOCATIONS_LIMIT_MESSAGE = "preferredLocationsLimitMessage"
  const val PREFERRED_LOCATIONS_DONE = "preferredLocationsDone"
  const val PREFERRED_LOCATIONS_CANCEL = "preferredLocationsCancel"

  fun preferredLocationFavorite(name: String) = "preferredLocationFavorite_$name"

  fun preferredLocationRemove(name: String) = "preferredLocationRemove_$name"

  fun preferredLocationResult(name: String) = "preferredLocationResult_$name"

  fun preferredLocationSaved(name: String) = "preferredLocationSaved_$name"

  // time_of_day preferences
  const val STUDY_TIME_LABEL = "studyTimeLabel"
  const val STUDY_TIME_MORNING = "studyTimeMorning"
  const val STUDY_TIME_AFTERNOON = "studyTimeAfternoon"
  const val STUDY_TIME_EVENING = "studyTimeEvening"
  const val STUDY_TIME_NIGHT = "studyTimeNight"

  // study_length preferences
  const val SESSION_LENGTH_LABEL = "sessionLengthLabel"
  const val SESSION_LENGTH_30_MIN = "sessionLength30Min"
  const val SESSION_LENGTH_1_HOUR = "sessionLength1Hour"
  const val SESSION_LENGTH_2_HOURS = "sessionLength2Hours"
  const val SESSION_LENGTH_3_HOURS = "sessionLength3Hours"

  // break_duration preferences
  const val BREAK_DURATION_LABEL = "breakDurationLabel"
  const val BREAK_DURATION_5_MIN = "breakDuration5Min"
  const val BREAK_DURATION_10_MIN = "breakDuration10Min"
  const val BREAK_DURATION_15_MIN = "breakDuration15Min"
  const val BREAK_DURATION_20_MIN = "breakDuration20Min"

  // break_frequency preferences
  const val BREAK_FREQUENCY_LABEL = "breakFrequencyLabel"
  const val BREAK_FREQUENCY_30_MIN = "breakFrequency30Min"
  const val BREAK_FREQUENCY_45_MIN = "breakFrequency45Min"
  const val BREAK_FREQUENCY_1_HOUR = "breakFrequency1Hour"

  // Choose subjects to track
  const val SUBJECTS_LABEL = "subjectsLabel"
  const val SUBJECTS_SUBTITLE = "subjectsSubtitle"
  const val SUBJECT_INPUT = "subjectInput"
  const val SUBJECT_ADD_BUTTON = "subjectAddButton"
  const val SUBJECTS_COUNTER = "subjectsCounter"
  const val SUBJECTS_LIMIT_MESSAGE = "subjectsLimitMessage"
  const val SUBJECTS_SAVE_ERROR = "subjectsSaveError"

  /** Test tag of the card of the subject spelled [spelling]. */
  fun subjectCard(spelling: String) = "subjectCard_$spelling"

  /** Test tag of the trash can button on the card of the subject spelled [spelling]. */
  fun subjectDeleteButton(spelling: String) = "subjectDeleteButton_$spelling"

  /** Test tag of the "Not tracked" label on the card of the subject spelled [spelling]. */
  fun subjectNotTrackedLabel(spelling: String) = "subjectNotTracked_$spelling"

  /** Test tag of the "Priority N of 5" label on the card of the subject spelled [spelling]. */
  fun subjectPriorityLabel(spelling: String) = "subjectPriorityLabel_$spelling"

  /** Test tag of the row of 1 to 5 priority buttons on the card of [spelling]. */
  fun subjectPriorityRow(spelling: String) = "subjectPriorityRow_$spelling"

  /** Test tag of the priority button for [priority] on the card of the subject [spelling]. */
  fun subjectPriorityButton(spelling: String, priority: Int) =
      "subjectPriorityButton_${spelling}_$priority"

  // tracked_event_types preferences
  const val TRACKED_EVENT_TYPES_LABEL = "trackedEventTypesLabel"
  const val TRACKED_EVENT_TYPES_ROW = "trackedEventTypesRow"
  const val TRACKED_EVENT_TYPE_STUDY = "trackedEventTypeStudy"
  const val TRACKED_EVENT_TYPE_COURSE = "trackedEventTypeCourse"
  const val TRACKED_EVENT_TYPE_EXERCISE = "trackedEventTypeExercise"
  const val TRACKED_EVENT_TYPE_LAB = "trackedEventTypeLab"
  const val TRACKED_EVENT_TYPE_PROJECT = "trackedEventTypeProject"
  const val TRACKED_EVENT_TYPE_EXAM = "trackedEventTypeExam"
  const val TRACKED_EVENT_TYPE_OTHER = "trackedEventTypeOther"

  // Save
  const val SAVE_BUTTON = "savePreferenceButton"
}
