// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.subject.SubjectPriority
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowToast

/** UI tests of the dashboard stats card: formatting, subject selection and callbacks. */
@RunWith(AndroidJUnit4::class)
class DashboardStatsCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val week =
      DashboardStatsValues(
          averageDailyStudyTime = Duration.ofMinutes(90),
          totalSessions = 5,
          averageFocusDuration = Duration.ofHours(2),
          focusScorePercent = 82,
      )
  private val math =
      DashboardSubjectStat(
          subject = "Math",
          stats = DashboardStatsValues(Duration.ofMinutes(15), 1, Duration.ofMinutes(45), 75),
          priority = SubjectPriority(SubjectPriority.MAX),
      )
  private val biology = DashboardSubjectStat(subject = "Biology")

  @Test
  fun weekValuesAreFormattedAndFillTheFocusRing() {
    setContent()

    assertShown(
        DashboardContentTestTags.STAT_AVERAGE_DAILY,
        context.getString(R.string.dashboard_stat_duration_hours_minutes, 1, 30),
    )
    assertShown(
        DashboardContentTestTags.STAT_TOTAL_SESSIONS,
        context.resources.getQuantityString(R.plurals.dashboard_stat_sessions, 5, 5),
    )
    assertShown(
        DashboardContentTestTags.STAT_AVERAGE_FOCUS,
        context.getString(R.string.dashboard_stat_duration_hours, 2),
    )
    assertShown(
        DashboardContentTestTags.STAT_FOCUS_SCORE,
        context.getString(R.string.dashboard_stat_percent, 82),
    )
    composeTestRule
        .onNode(
            hasProgressBarRangeInfo(ProgressBarRangeInfo(0.82f, 0f..1f)),
            useUnmergedTree = true,
        )
        .assertExists()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_HINT).assertDoesNotExist()
    assertSelector(context.getString(R.string.dashboard_stats_general))
  }

  @Test
  fun selectingSubjectShowsItsFiguresAndPriority() {
    setContent()

    selectSubject(0)

    assertSelector("Math")
    assertShown(
        DashboardContentTestTags.STAT_AVERAGE_FOCUS,
        context.getString(R.string.dashboard_stat_duration_minutes, 45),
    )
    assertShown(
        DashboardContentTestTags.STAT_TOTAL_SESSIONS,
        context.resources.getQuantityString(R.plurals.dashboard_stat_sessions, 1, 1),
    )
    assertShown(
        DashboardContentTestTags.SUBJECT_PRIORITY,
        context.getString(
            R.string.dashboard_stat_priority_value,
            SubjectPriority.MAX,
            SubjectPriority.MAX,
        ),
    )
  }

  @Test
  fun subjectWithoutDataShowsEmptyValuesAndHint() {
    setContent()

    selectSubject(1)

    val empty = context.getString(R.string.dashboard_stat_empty_value)
    assertShown(DashboardContentTestTags.STAT_FOCUS_SCORE, empty)
    assertShown(DashboardContentTestTags.STAT_TOTAL_SESSIONS, empty)
    assertShown(DashboardContentTestTags.SUBJECT_PRIORITY, empty)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_HINT).assertExists()
  }

  @Test
  fun generalOptionReturnsToTheWeek() {
    setContent()
    selectSubject(0)

    click(DashboardContentTestTags.STATS_SELECTOR)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_OPTION_WEEK).performClick()

    assertSelector(context.getString(R.string.dashboard_stats_general))
    composeTestRule.onNodeWithTag(DashboardContentTestTags.SUBJECT_STATS).assertDoesNotExist()
  }

  @Test
  fun untrackedSubjectIsNotReselectedWhenTrackedAgain() {
    var subjects by mutableStateOf(listOf(math, biology))
    composeTestRule.setContent { DashboardContent(sessions = emptyList(), subjectStats = subjects) }
    selectSubject(0)

    subjects = listOf(biology)

    assertSelector(context.getString(R.string.dashboard_stats_general))
    composeTestRule.onNodeWithTag(DashboardContentTestTags.SUBJECT_STATS).assertDoesNotExist()

    subjects = listOf(math, biology)
    composeTestRule.waitForIdle()

    assertSelector(context.getString(R.string.dashboard_stats_general))
    composeTestRule.onNodeWithTag(DashboardContentTestTags.SUBJECT_STATS).assertDoesNotExist()
  }

  @Test
  fun selectedSubjectSurvivesStateRestoration() {
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent { DashboardContent(sessions = emptyList(), subjectStats = listOf(math)) }
    selectSubject(0)

    restoration.emulateSavedInstanceStateRestore()

    assertSelector("Math")
  }

  /** Keeps the selected-subject preview representative and interactive. */
  @Test
  fun selectedSubjectPreviewShowsItsStatistics() {
    composeTestRule.setContent { DashboardStatsCardSubjectSelectedPreview() }

    assertSelector("Mathematics")
    assertShown(
        DashboardContentTestTags.STAT_FOCUS_SCORE,
        context.getString(R.string.dashboard_stat_percent, 75),
    )
    assertShown(
        DashboardContentTestTags.SUBJECT_PRIORITY,
        context.getString(R.string.dashboard_stat_priority_value, 4, SubjectPriority.MAX),
    )
    composeTestRule.onNodeWithTag(DashboardContentTestTags.SUBJECT_STATS).performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).performClick()
  }

  @Test
  fun screenForwardsMoreOptionsCallbackWithTheSelectedSubject() {
    val subjectsClicked = mutableListOf<String>()
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(isLoading = false, subjectStats = listOf(math, biology)),
          navigationActions = null,
          onMoreStatsClick = { subjectsClicked += it },
      )
    }
    selectSubject(1)

    click(DashboardContentTestTags.STATS_MORE_OPTIONS)

    assertEquals(listOf("Biology"), subjectsClicked)
  }

  /** Hides "View more options" while General is selected, both with and without subjects. */
  @Test
  fun moreOptionsIsHiddenWhenGeneralIsSelected() {
    setContent()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertDoesNotExist()
  }

  /** Hides "View more options" when there are no tracked subjects at all. */
  @Test
  fun moreOptionsIsHiddenWhenNoSubjectsAreTracked() {
    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), subjectStats = emptyList())
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertDoesNotExist()
  }

  /** Shows "View more options" for a selected subject and hides it again on General. */
  @Test
  fun moreOptionsHidesWhenSwitchingBackToGeneral() {
    setContent()
    selectSubject(0)

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertExists()

    click(DashboardContentTestTags.STATS_SELECTOR)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_OPTION_WEEK).performClick()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertDoesNotExist()
  }

  /** Hides "View more options" when the selected subject stops being tracked. */
  @Test
  fun moreOptionsHidesWhenSelectedSubjectStopsBeingTracked() {
    var subjects by mutableStateOf(listOf(math, biology))
    composeTestRule.setContent { DashboardContent(sessions = emptyList(), subjectStats = subjects) }
    selectSubject(0)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertExists()

    subjects = listOf(biology)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertDoesNotExist()
  }

  /** Reports the selected subject when tapping "View more options" after selecting one. */
  @Test
  fun contentReportsTheSelectedSubject() {
    val reported = mutableListOf<String>()
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          subjectStats = listOf(math, biology),
          onMoreStatsClick = { reported += it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS).assertDoesNotExist()
    selectSubject(0)
    click(DashboardContentTestTags.STATS_MORE_OPTIONS)

    assertEquals(listOf("Math"), reported)
  }

  /** Shows the fallback toast when tapping "View more options" without a destination callback. */
  @Test
  fun moreOptionsWithoutDestinationShowsToast() {
    composeTestRule.setContent {
      DashboardScreen(
          uiState = DashboardUiState(isLoading = false, subjectStats = listOf(math)),
          navigationActions = null,
      )
    }
    selectSubject(0)

    click(DashboardContentTestTags.STATS_MORE_OPTIONS)
    composeTestRule.waitForIdle()

    assertEquals(1, ShadowToast.shownToastCount())
  }

  private fun setContent() {
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          stats = week.toDisplayStats(),
          subjectStats = listOf(math, biology),
      )
    }
  }

  private fun click(tag: String) {
    composeTestRule.onNodeWithTag(tag).performScrollTo().performClick()
  }

  private fun selectSubject(index: Int) {
    click(DashboardContentTestTags.STATS_SELECTOR)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.statsSubjectOption(index)).performClick()
  }

  private fun assertSelector(text: String) {
    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_SELECTOR).assertTextContains(text)
  }

  /** Asserts that [text] is displayed inside the node tagged [tag]. */
  private fun assertShown(tag: String, text: String) {
    composeTestRule
        .onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
        .assertExists()
  }
}
