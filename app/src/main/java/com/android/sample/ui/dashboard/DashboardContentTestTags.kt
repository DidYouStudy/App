// Co-authored-by: Gemini 3.6 Flash
package com.android.sample.ui.dashboard

/** Test tags for the dashboard content, shared by the UI and its tests. */
object DashboardContentTestTags {
  const val CONTENT = "dashboard_content"
  const val YOUR_DAY_CARD = "dashboard_yourDayCard"
  const val YOUR_DAY_TITLE = "dashboard_yourDayTitle"
  const val EMPTY_DAY = "dashboard_emptyDay"
  const val STATS_CARD = "dashboard_statsCard"
  const val STATS_TITLE = "dashboard_statsTitle"
  const val ADD_BUTTON = "dashboard_addButton"
  const val FAB_MENU_EVENT_BUTTON = "dashboard_fabMenuEventButton"
  const val FAB_MENU_GROUP_SESSION_BUTTON = "dashboard_fabMenuGroupSessionButton"
  const val STAT_AVERAGE_DAILY = "dashboard_statAverageDaily"
  const val STAT_TOTAL_SESSIONS = "dashboard_statTotalSessions"
  const val STAT_AVERAGE_FOCUS = "dashboard_statAverageFocus"
  const val STATS_HINT = "dashboard_statsHint"
  const val LOADING_INDICATOR = "dashboard_loadingIndicator"
  const val ERROR_CONTAINER = "dashboard_errorContainer"
  const val ERROR_TEXT = "dashboard_errorText"
  const val RETRY_BUTTON = "dashboard_retryButton"
  const val CURRENT_EVENT_RING = "dashboard_currentEventRing"

  /**
   * Tag of the session row at [index], one per row, so tests can target and order individual rows.
   */
  fun sessionItem(index: Int) = "dashboard_sessionItem_$index"

  /** Tag for the time range text within the session row at [index]. */
  fun sessionTime(index: Int) = "dashboard_sessionTime_$index"

  /** Tag for the optional location text within the session row at [index]. */
  fun sessionLocation(index: Int) = "dashboard_sessionLocation_$index"

  /** Tag for the subject text within the session row at [index]. */
  fun sessionSubject(index: Int) = "dashboard_sessionSubject_$index"

  /** Tag for the event type label within the session row at [index]. */
  fun sessionType(index: Int) = "dashboard_sessionType_$index"
}
