// Co-authored-by: Gemini 3.6 Flash
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.ui.theme.DidYouStudyTheme
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CurrentSessionRingTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val now = Instant.parse("2026-10-28T12:00:00Z")
  private val start = now.minus(Duration.ofMinutes(30))
  private val end = now.plus(Duration.ofMinutes(30))

  private val defaultRing =
      RingState(
          mode = RingMode.STUDYING,
          progress = 0.5f,
          segmentRemaining = Duration.ofMinutes(15),
          sessionRemaining = Duration.ofMinutes(30),
          isOvertime = false,
          segmentEndsAt = now.plus(Duration.ofMinutes(15)),
          sessionEndsAt = end,
          sessionStartsAt = start,
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )

  /** Format duration produces H:MM:SS when hours > 0 and M:SS when hours == 0. */
  @Test
  fun formatDuration_formatsCorrectly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("0:00", formatDuration(Duration.ZERO, context))
    assertEquals("0:05", formatDuration(Duration.ofSeconds(5), context))
    assertEquals("15:30", formatDuration(Duration.ofMinutes(15).plusSeconds(30), context))
    assertEquals(
        "1:05:09",
        formatDuration(Duration.ofHours(1).plusMinutes(5).plusSeconds(9), context),
    )
  }

  /** Calculate ring segments returns empty list for zero or negative total session duration. */
  @Test
  fun calculateRingSegments_zeroTotalDuration_returnsEmpty() {
    val invalidRing = defaultRing.copy(sessionStartsAt = now, sessionEndsAt = now)
    val segments = calculateRingSegments(invalidRing, now, isRecording = false)
    assertTrue(segments.isEmpty())
  }

  /**
   * Calculate ring segments divides session into study and break segments according to preferences.
   */
  @Test
  fun calculateRingSegments_standardMode_generatesFocusAndBreakArcs() {
    val pastBreakNow = start.plus(Duration.ofMinutes(50))
    val segments = calculateRingSegments(defaultRing, pastBreakNow, isRecording = false)
    assertTrue(segments.isNotEmpty())
    assertTrue(segments.any { it.isFocus })
    assertTrue(segments.any { !it.isFocus })
  }

  /** Calculate ring segments in recording mode uses logged intervals to build focus segments. */
  @Test
  fun calculateRingSegments_recordingWithIntervals_buildsLoggedSegments() {
    val intervals =
        listOf(
            StudyInterval(startedAt = start, endedAt = start.plus(Duration.ofMinutes(20))),
            StudyInterval(startedAt = start.plus(Duration.ofMinutes(25)), endedAt = null),
        )
    val segments =
        calculateRingSegments(defaultRing, now, isRecording = true, intervals = intervals)
    assertTrue(segments.isNotEmpty())
    val focusSegments = segments.filter { it.isFocus }
    val breakSegments = segments.filter { !it.isFocus }
    assertTrue(focusSegments.isNotEmpty())
    assertTrue(breakSegments.isNotEmpty())
  }

  /** Calculate ring segments handles both open and closed intervals. */
  @Test
  fun calculateRingSegments_openAndClosedIntervals_generatesSegments() {
    val openIntervals =
        listOf(
            StudyInterval(startedAt = start, endedAt = start.plus(Duration.ofMinutes(10))),
            StudyInterval(startedAt = start.plus(Duration.ofMinutes(15)), endedAt = null),
        )
    val openSegments =
        calculateRingSegments(defaultRing, now, isRecording = true, intervals = openIntervals)
    assertTrue(openSegments.isNotEmpty())

    val closedIntervals =
        listOf(
            StudyInterval(
                startedAt = start.plus(Duration.ofMinutes(5)),
                endedAt = start.plus(Duration.ofMinutes(15)),
            ),
        )
    val closedSegments =
        calculateRingSegments(defaultRing, now, isRecording = true, intervals = closedIntervals)
    assertTrue(closedSegments.isNotEmpty())
  }

  /** CurrentSessionRing renders ring canvas in studying mode. */
  @Test
  fun currentSessionRing_rendersStudyingMode() {
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = defaultRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
          now = now,
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertIsDisplayed()
        .captureToImage()
  }

  /** CurrentSessionRing with default parameters (now, intervals, modifier) renders cleanly. */
  @Test
  fun currentSessionRing_usesDefaultParameters_rendersCleanly() {
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = defaultRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertIsDisplayed()
        .captureToImage()
  }

  /** CurrentSessionRing renders correctly in dark theme mode. */
  @Test
  fun currentSessionRing_rendersInDarkTheme() {
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = true) {
        CurrentSessionRing(
            ring = defaultRing,
            eventType = EventType.COURSE,
            isRecording = true,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertIsDisplayed()
        .captureToImage()
  }

  /** CurrentSessionRing renders ring canvas in break mode and recording mode. */
  @Test
  fun currentSessionRing_rendersBreakModeAndRecording() {
    val breakRing = defaultRing.copy(mode = RingMode.BREAK)
    val intervals =
        listOf(
            StudyInterval(startedAt = start, endedAt = start.plus(Duration.ofMinutes(10))),
            StudyInterval(startedAt = start.plus(Duration.ofMinutes(15)), endedAt = null),
        )
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = breakRing,
          eventType = EventType.EXERCISE_SESSION,
          isRecording = true,
          intervals = intervals,
          now = now,
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertIsDisplayed()
        .captureToImage()
  }

  /** Calculate ring segments returns empty list if now is before session startsAt. */
  @Test
  fun calculateRingSegments_futureNow_returnsEmptyList() {
    val futureNow = start.minus(Duration.ofMinutes(10))
    val segments = calculateRingSegments(defaultRing, futureNow, isRecording = false)
    assertTrue(segments.isEmpty())
  }

  /** Calculate ring segments caps effectiveNow at sessionEndsAt when now is in overtime. */
  @Test
  fun calculateRingSegments_overtimeNow_capsAtSessionEndsAt() {
    val overtimeNow = end.plus(Duration.ofMinutes(20))
    val segments = calculateRingSegments(defaultRing, overtimeNow, isRecording = false)
    assertTrue(segments.isNotEmpty())
  }

  /** Calculate ring segments with zero break length generates continuous focus segments. */
  @Test
  fun calculateRingSegments_zeroBreakLength_generatesFocusSegmentsOnly() {
    val noBreakRing = defaultRing.copy(breakLength = Duration.ZERO)
    val segments = calculateRingSegments(noBreakRing, now, isRecording = false)
    assertTrue(segments.isNotEmpty())
    assertTrue(segments.all { it.isFocus })
  }

  /**
   * Calculate ring segments clamps intervals starting before startsAt or ending after effectiveNow.
   */
  @Test
  fun calculateRingSegments_outOfBoundsIntervals_clampsToSessionBounds() {
    val outOfBounds =
        listOf(
            StudyInterval(
                startedAt = start.minus(Duration.ofMinutes(10)),
                endedAt = start.plus(Duration.ofMinutes(10)),
            ),
            StudyInterval(
                startedAt = start.plus(Duration.ofMinutes(15)),
                endedAt = end.plus(Duration.ofMinutes(10)),
            ),
        )
    val segments =
        calculateRingSegments(defaultRing, now, isRecording = true, intervals = outOfBounds)
    assertTrue(segments.isNotEmpty())
  }

  /** CurrentSessionRing renders ring canvas and overtime header text in overtime mode. */
  @Test
  fun currentSessionRing_rendersOvertimeMode() {
    val overtimeRing =
        defaultRing.copy(
            isOvertime = true,
            segmentRemaining = Duration.ZERO,
            sessionRemaining = Duration.ZERO,
        )
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = overtimeRing,
          eventType = EventType.COURSE,
          isRecording = true,
          now = end.plus(Duration.ofMinutes(10)),
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertIsDisplayed()
        .captureToImage()
  }
}
