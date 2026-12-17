// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini 3.6 Flash
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

/** Test tags for the dashboard content, shared by the UI and its tests. */
object DashboardContentTestTags {
  const val CONTENT = "dashboard_content"
  const val YOUR_DAY_CARD = "dashboard_yourDayCard"
  const val YOUR_DAY_TITLE = "dashboard_yourDayTitle"
  const val EMPTY_DAY = "dashboard_emptyDay"
  const val EMPTY_DAY_TITLE = "dashboard_emptyDayTitle"
  const val EMPTY_DAY_HINT = "dashboard_emptyDayHint"
  const val STATS_CARD = "dashboard_statsCard"
  const val STATS_TITLE = "dashboard_statsTitle"
  const val ADD_BUTTON = "dashboard_addButton"
  const val FAB_MENU_EVENT_BUTTON = "dashboard_fabMenuEventButton"
  const val FAB_MENU_GROUP_SESSION_BUTTON = "dashboard_fabMenuGroupSessionButton"
  const val STAT_AVERAGE_DAILY = "dashboard_statAverageDaily"
  const val STAT_TOTAL_SESSIONS = "dashboard_statTotalSessions"
  const val STAT_AVERAGE_FOCUS = "dashboard_statAverageFocus"
  const val STAT_FOCUS_SCORE = "dashboard_statFocusScore"
  const val STATS_HINT = "dashboard_statsHint"
  const val STATS_SELECTOR = "dashboard_statsSelector"
  const val STATS_OPTION_WEEK = "dashboard_statsOptionWeek"
  const val STATS_MORE_OPTIONS = "dashboard_statsMoreOptions"
  const val SUBJECT_STATS = "dashboard_subjectStats"
  const val SUBJECT_PRIORITY = "dashboard_subjectPriority"
  const val LOADING_INDICATOR = "dashboard_loadingIndicator"
  const val ERROR_CONTAINER = "dashboard_errorContainer"
  const val ERROR_TEXT = "dashboard_errorText"
  const val RETRY_BUTTON = "dashboard_retryButton"
  const val ACTION_ERROR_SNACKBAR = "dashboard_actionErrorSnackbar"

  const val CURRENT_EVENT_CARD_SECTION = "dashboard_currentEventCardSection"
  const val CURRENT_EVENT_TITLE = "dashboard_currentEventTitle"
  const val CURRENT_EVENT_PAGER = "dashboard_currentEventPager"
  const val CURRENT_EVENT_PAGER_INDICATOR = "dashboard_currentEventPagerIndicator"
  const val CURRENT_EVENT_CARD = "dashboard_currentEventCard"
  const val CURRENT_EVENT_RING = "dashboard_currentEventRing"
  const val START_TRACKING_BUTTON = "dashboard_startTrackingButton"
  const val PAUSE_TRACKING_BUTTON = "dashboard_pauseTrackingButton"
  const val END_EVENT_BUTTON = "dashboard_endEventButton"
  const val END_EVENT_DIALOG = "dashboard_endEventDialog"
  const val END_EVENT_DIALOG_CONFIRM = "dashboard_endEventDialogConfirm"
  const val END_EVENT_DIALOG_CANCEL = "dashboard_endEventDialogCancel"
  const val START_NOW_DIALOG = "dashboard_startNowDialog"
  const val START_NOW_DIALOG_CONFIRM = "dashboard_startNowDialogConfirm"
  const val START_NOW_DIALOG_CANCEL = "dashboard_startNowDialogCancel"
  const val UNTRACKED_HELPER_TEXT = "dashboard_untrackedHelperText"
  const val TASKS_CONTAINER = "dashboard_tasksContainer"

  /** Tag for current event card at [index]. */
  fun currentEventCard(index: Int) = "dashboard_currentEventCard_$index"

  /**
   * Tag of the session row at [index], one per row, so tests can target and order individual rows.
   */
  fun sessionItem(index: Int) = "dashboard_sessionItem_$index"

  /** Tag for the time column within the session row at [index]. */
  fun sessionTime(index: Int) = "dashboard_sessionTime_$index"

  /** Tag for the start time text within the session row at [index]. */
  fun sessionStartTime(index: Int) = "dashboard_sessionStartTime_$index"

  /** Tag for the end time text within the session row at [index]. */
  fun sessionEndTime(index: Int) = "dashboard_sessionEndTime_$index"

  /** Tag for the vertical timeline rail and dot within the session row at [index]. */
  fun sessionTimelineRail(index: Int) = "dashboard_sessionTimelineRail_$index"

  /** Tag for the optional group session participants pill within the session row at [index]. */
  fun sessionParticipantsPill(index: Int) = "dashboard_sessionParticipantsPill_$index"

  /** Tag for the optional "Start now" button within the session row at [index]. */
  fun sessionStartNowButton(index: Int) = "dashboard_sessionStartNowButton_$index"

  /** Tag for the optional location text within the session row at [index]. */
  fun sessionLocation(index: Int) = "dashboard_sessionLocation_$index"

  /** Tag for the subject text within the session row at [index]. */
  fun sessionSubject(index: Int) = "dashboard_sessionSubject_$index"

  /** Tag for the event type label within the session row at [index]. */
  fun sessionType(index: Int) = "dashboard_sessionType_$index"

  /** Tag of the dropdown option of the tracked subject at [index]. */
  fun statsSubjectOption(index: Int) = "dashboard_statsSubjectOption_$index"

  /** Tag for task item at [index]. */
  fun taskItem(index: Int) = "dashboard_taskItem_$index"

  /** Tag for task checkbox at [index]. */
  fun taskCheckbox(index: Int) = "dashboard_taskCheckbox_$index"
}
