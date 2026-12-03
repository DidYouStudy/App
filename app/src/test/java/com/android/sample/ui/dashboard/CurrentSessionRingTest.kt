// Co-authored-by: Gemini 3.6 Flash
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.model.studylog.StudyInterval
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.EventTypeCourse
import com.android.sample.ui.theme.EventTypeCourseDark
import com.android.sample.ui.theme.EventTypeStudySessionDark
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

  /**
   * Format duration produces H:MM:SS when hours > 0, M:SS when hours == 0, and clamps negatives.
   */
  @Test
  fun formatDuration_formatsCorrectly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("0:00", formatDuration(Duration.ofSeconds(-10), context))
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
    assertTrue(calculateRingSegments(invalidRing, now, isRecording = false).isEmpty())
  }

  /** Calculate ring segments returns empty list if now is before session startsAt. */
  @Test
  fun calculateRingSegments_futureNow_returnsEmptyList() {
    val futureNow = start.minus(Duration.ofMinutes(10))
    assertTrue(calculateRingSegments(defaultRing, futureNow, isRecording = false).isEmpty())
  }

  /**
   * Calculate ring segments divides untracked sessions into exact planned study and break arcs
   * according to breakFrequency and breakLength.
   */
  @Test
  fun calculateRingSegments_untrackedSchedule_generatesExactFocusAndBreakArcs() {
    val pastBreakNow = start.plus(Duration.ofMinutes(50))
    val segments =
        calculateRingSegments(defaultRing, pastBreakNow, isRecording = false, canRecord = false)
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 270f, isFocus = true),
            RingArcSegment(startAngle = 180f, sweepAngle = 30f, isFocus = false),
        ),
        segments,
    )
  }

  /**
   * Calculate ring segments renders elapsed time as dashed break before a trackable session starts
   * recording, matching the leading break segment once recording starts.
   */
  @Test
  fun calculateRingSegments_trackableNotStarted_rendersDashedBreakUntilRecordingStarts() {
    val startTrackingAt = start.plus(Duration.ofMinutes(15))
    val beforeStart =
        calculateRingSegments(
            defaultRing,
            startTrackingAt,
            isRecording = false,
            intervals = emptyList(),
            canRecord = true,
        )
    assertEquals(
        listOf(RingArcSegment(startAngle = -90f, sweepAngle = 90f, isFocus = false)),
        beforeStart,
    )

    val afterStartNow = start.plus(Duration.ofMinutes(30))
    val afterStart =
        calculateRingSegments(
            defaultRing,
            afterStartNow,
            isRecording = true,
            intervals = listOf(StudyInterval(startedAt = startTrackingAt, endedAt = null)),
            canRecord = true,
        )
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 90f, isFocus = false),
            RingArcSegment(startAngle = 0f, sweepAngle = 90f, isFocus = true),
        ),
        afterStart,
    )
  }

  /** Calculate ring segments builds exact focus and gap arcs from open and closed intervals. */
  @Test
  fun calculateRingSegments_recordingWithIntervals_buildsExactFocusAndBreakSegments() {
    val intervals =
        listOf(
            StudyInterval(startedAt = start, endedAt = start.plus(Duration.ofMinutes(20))),
            StudyInterval(startedAt = start.plus(Duration.ofMinutes(25)), endedAt = null),
        )
    val segments =
        calculateRingSegments(defaultRing, now, isRecording = true, intervals = intervals)
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 120f, isFocus = true),
            RingArcSegment(startAngle = 30f, sweepAngle = 30f, isFocus = false),
            RingArcSegment(startAngle = 60f, sweepAngle = 30f, isFocus = true),
        ),
        segments,
    )
  }

  /** Calculate ring segments emits leading and trailing break arcs around a closed interval. */
  @Test
  fun calculateRingSegments_closedInterval_includesLeadingAndTrailingBreaks() {
    val closedInterval =
        StudyInterval(
            startedAt = start.plus(Duration.ofMinutes(5)),
            endedAt = start.plus(Duration.ofMinutes(15)),
        )
    val segments =
        calculateRingSegments(
            defaultRing,
            now,
            isRecording = false,
            intervals = listOf(closedInterval),
        )
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 30f, isFocus = false),
            RingArcSegment(startAngle = -60f, sweepAngle = 60f, isFocus = true),
            RingArcSegment(startAngle = 0f, sweepAngle = 90f, isFocus = false),
        ),
        segments,
    )
  }

  /** Calculate ring segments clamps intervals starting before startsAt or ending after now. */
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
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 60f, isFocus = true),
            RingArcSegment(startAngle = -30f, sweepAngle = 30f, isFocus = false),
            RingArcSegment(startAngle = 0f, sweepAngle = 90f, isFocus = true),
        ),
        segments,
    )
  }

  /** Calculate ring segments caps effectiveNow at sessionEndsAt when now is past planned end. */
  @Test
  fun calculateRingSegments_overtimeNow_capsAtSessionEndsAt() {
    val overtimeNow = end.plus(Duration.ofMinutes(20))
    val segments = calculateRingSegments(defaultRing, overtimeNow, isRecording = false)
    assertEquals(
        listOf(RingArcSegment(startAngle = -90f, sweepAngle = 360f, isFocus = false)),
        segments,
    )
  }

  /** Calculate ring segments fills the full 360-degree ring whenever isOvertime is true. */
  @Test
  fun calculateRingSegments_isOvertimeTrueWithEarlierNow_fillsFullRing() {
    val overtimeRing = defaultRing.copy(isOvertime = true, progress = 1f)
    val segments = calculateRingSegments(overtimeRing, now, isRecording = true)
    assertEquals(
        listOf(RingArcSegment(startAngle = -90f, sweepAngle = 360f, isFocus = true)),
        segments,
    )
  }

  /** Calculate ring segments with zero break length generates continuous focus segments. */
  @Test
  fun calculateRingSegments_zeroBreakLength_generatesFocusSegmentsOnly() {
    val noBreakRing = defaultRing.copy(breakLength = Duration.ZERO)
    val segments =
        calculateRingSegments(
            noBreakRing,
            start.plus(Duration.ofMinutes(50)),
            isRecording = false,
            canRecord = false,
        )
    assertEquals(
        listOf(
            RingArcSegment(startAngle = -90f, sweepAngle = 270f, isFocus = true),
            RingArcSegment(startAngle = 180f, sweepAngle = 30f, isFocus = true),
        ),
        segments,
    )
  }

  /**
   * Half-elapsed focus interval draws a solid foreground arc on the right and track on the left.
   */
  @Test
  fun currentSessionRing_focusArcIsDrawnSolid() {
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = defaultRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = true,
          intervals = listOf(StudyInterval(start)),
          now = now,
          darkTheme = false,
      )
    }

    val image =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
            .captureToImage()
            .toPixelMap()
    val middle = image.height / 2
    val thickness = image.width * 30 / 210
    val rightX = image.width - thickness / 2
    val rightSample = (middle - 20..middle + 20).map { y -> image[rightX, y] }

    assertTrue(
        "Right half must be solid foreground colour",
        rightSample.all { it == EventTypeStudySessionDark },
    )
    assertTrue(
        "Unelapsed left half must not use foreground arc colour",
        image[thickness / 2, middle] != EventTypeStudySessionDark,
    )
  }

  /** Half-elapsed break period draws a dashed foreground arc with alternating dashes and gaps. */
  @Test
  fun currentSessionRing_breakArcIsDrawnDashed() {
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = defaultRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
          intervals = emptyList(),
          now = now,
          darkTheme = false,
          canRecord = true,
      )
    }

    val image =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
            .captureToImage()
            .toPixelMap()
    val middle = image.height / 2
    val thickness = image.width * 30 / 210
    val rightX = image.width - thickness / 2
    val rightSample = (middle - 20..middle + 20).map { y -> image[rightX, y] }

    assertTrue(
        "Dashed break arc must include foreground dash pixels",
        rightSample.any { it == EventTypeStudySessionDark },
    )
    assertTrue(
        "Dashed break arc must include gaps between dashes",
        rightSample.any { it != EventTypeStudySessionDark },
    )
  }

  /** Dark theme renders the bright course colour for the solid foreground arc. */
  @Test
  fun currentSessionRing_darkTheme_usesDarkThemeForegroundColor() {
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = true) {
        CurrentSessionRing(
            ring = defaultRing,
            eventType = EventType.COURSE,
            isRecording = true,
            intervals = listOf(StudyInterval(start)),
            now = now,
            darkTheme = true,
        )
      }
    }

    val image =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
            .captureToImage()
            .toPixelMap()
    val middle = image.height / 2
    val thickness = image.width * 30 / 210
    val rightX = image.width - thickness / 2
    val rightSample = (middle - 20..middle + 20).map { y -> image[rightX, y] }

    assertTrue(
        "Dark theme arc must use bright EventTypeCourse colour",
        rightSample.all { it == EventTypeCourse },
    )
    assertTrue(
        "Dark theme arc must not use light-theme foreground colour",
        rightSample.none { it == EventTypeCourseDark },
    )
  }

  /**
   * Studying mode shows focus title, segment countdown, next-break subtitle, and whole-session
   * accessibility percentage (matching the ring fill rather than segment progress).
   */
  @Test
  fun currentSessionRing_studyingBeforeBreak_showsTitleCountdownSubtitleAndDescription() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val minute36 = start.plus(Duration.ofMinutes(36))
    val studyRing =
        defaultRing.copy(
            progress = 0.8f,
            segmentRemaining = Duration.ofMinutes(9),
            sessionRemaining = Duration.ofMinutes(24),
            segmentEndsAt = start.plus(Duration.ofMinutes(45)),
        )
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = studyRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
          now = minute36,
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertContentDescriptionEquals(
            context.getString(
                R.string.dashboard_ring_content_description,
                context.getString(R.string.dashboard_ring_mode_study),
                60,
            )
        )
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_time_to_focus))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("9:00").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_until_next_break))
        .assertIsDisplayed()
  }

  /** Break mode shows break title, segment countdown, next-focus subtitle, and session %. */
  @Test
  fun currentSessionRing_breakBeforeFocus_showsTitleCountdownSubtitleAndDescription() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val breakRing = defaultRing.copy(mode = RingMode.BREAK, progress = 0.25f)
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = breakRing,
          eventType = EventType.EXERCISE_SESSION,
          isRecording = false,
          now = now,
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
        .assertContentDescriptionEquals(
            context.getString(
                R.string.dashboard_ring_content_description,
                context.getString(R.string.dashboard_ring_mode_break),
                50,
            )
        )
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_break_time))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("15:00").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_until_next_focus_period))
        .assertIsDisplayed()
  }

  /** Overtime mode shows Overtime header, elapsed overtime duration, subtitle, and a11y label. */
  @Test
  fun currentSessionRing_overtimeMode_showsHeaderElapsedCounterSubtitleAndDescription() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val overtimeRing =
        defaultRing.copy(
            progress = 1f,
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
        .assertContentDescriptionEquals(
            context.getString(
                R.string.dashboard_ring_content_description,
                context.getString(R.string.dashboard_overtime),
                100,
            )
        )
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_overtime))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("10:00").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_past_planned_end))
        .assertIsDisplayed()
  }

  /** CurrentSessionRing shows "until session ends" on the final focus segment. */
  @Test
  fun currentSessionRing_finalFocusSegment_showsUntilSessionEndsSubtitle() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val finalSegmentRing = defaultRing.copy(segmentEndsAt = end, sessionEndsAt = end)
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = finalSegmentRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
          now = now,
      )
    }

    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_until_session_ends))
        .assertIsDisplayed()
  }

  /** CurrentSessionRing shows "until session ends" on a final break segment clipped by end. */
  @Test
  fun currentSessionRing_finalBreakSegment_showsUntilSessionEndsSubtitle() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val finalBreakRing =
        defaultRing.copy(mode = RingMode.BREAK, segmentEndsAt = end, sessionEndsAt = end)
    composeTestRule.setContent {
      CurrentSessionRing(
          ring = finalBreakRing,
          eventType = EventType.STUDY_SESSION,
          isRecording = false,
          now = now,
      )
    }

    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_until_session_ends))
        .assertIsDisplayed()
  }

  /**
   * At the largest font scale (2x), title, timer, and subtitle all render below the ring with no
   * overlap or text clipping.
   */
  @Test
  fun currentSessionRing_atLargestFontScale_doesNotOverlapRingAndShowsFullText() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = baseDensity.density, fontScale = 2f)
      ) {
        DidYouStudyTheme {
          CurrentSessionRing(
              ring = defaultRing,
              eventType = EventType.STUDY_SESSION,
              isRecording = false,
              now = now,
          )
        }
      }
    }

    val rootBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val ringBottom = rootBounds.top + Dimens.currentSessionRingSize

    val titleNode =
        composeTestRule
            .onNodeWithText(context.getString(R.string.dashboard_time_to_focus))
            .assertIsDisplayed()
    val timerNode = composeTestRule.onNodeWithText("15:00").assertIsDisplayed()
    val subtitleNode =
        composeTestRule
            .onNodeWithText(context.getString(R.string.dashboard_until_next_break))
            .assertIsDisplayed()

    val titleBounds = titleNode.getUnclippedBoundsInRoot()
    val timerBounds = timerNode.getUnclippedBoundsInRoot()
    val subtitleBounds = subtitleNode.getUnclippedBoundsInRoot()

    assertTrue("Title must render below the ring at 2x font scale", titleBounds.top >= ringBottom)
    assertTrue("Timer must render below title", timerBounds.top >= titleBounds.bottom)
    assertTrue("Subtitle must render below timer", subtitleBounds.top >= timerBounds.bottom)
    assertNoVisualOverflow(titleNode, context.getString(R.string.dashboard_time_to_focus))
    assertNoVisualOverflow(timerNode, "15:00")
    assertNoVisualOverflow(subtitleNode, context.getString(R.string.dashboard_until_next_break))
  }

  /**
   * At the largest font scale (2x) in overtime mode, title, long H:MM:SS timer, and "past planned
   * end" all render cleanly below the ring without losing words.
   */
  @Test
  fun currentSessionRing_overtimeAtLargestFontScale_showsCompletePastPlannedEndWithoutOverflow() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val overtimeRing =
        defaultRing.copy(
            progress = 1f,
            isOvertime = true,
            segmentRemaining = Duration.ZERO,
            sessionRemaining = Duration.ZERO,
        )
    val overtimeNow = end.plus(Duration.ofHours(1).plusMinutes(5).plusSeconds(9))
    composeTestRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = baseDensity.density, fontScale = 2f)
      ) {
        DidYouStudyTheme {
          CurrentSessionRing(
              ring = overtimeRing,
              eventType = EventType.COURSE,
              isRecording = true,
              now = overtimeNow,
          )
        }
      }
    }

    val rootBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val ringBottom = rootBounds.top + Dimens.currentSessionRingSize

    val titleNode =
        composeTestRule
            .onNodeWithText(context.getString(R.string.dashboard_overtime))
            .assertIsDisplayed()
    val timerNode = composeTestRule.onNodeWithText("1:05:09").assertIsDisplayed()
    val subtitleNode =
        composeTestRule
            .onNodeWithText(context.getString(R.string.dashboard_past_planned_end))
            .assertIsDisplayed()

    val titleBounds = titleNode.getUnclippedBoundsInRoot()
    val timerBounds = timerNode.getUnclippedBoundsInRoot()
    val subtitleBounds = subtitleNode.getUnclippedBoundsInRoot()

    assertTrue("Overtime title must render below ring", titleBounds.top >= ringBottom)
    assertTrue("Overtime timer must render below title", timerBounds.top >= titleBounds.bottom)
    assertTrue(
        "Overtime subtitle must render below timer",
        subtitleBounds.top >= timerBounds.bottom,
    )
    assertNoVisualOverflow(titleNode, context.getString(R.string.dashboard_overtime))
    assertNoVisualOverflow(timerNode, "1:05:09")
    assertNoVisualOverflow(subtitleNode, context.getString(R.string.dashboard_past_planned_end))
  }

  private fun assertNoVisualOverflow(node: SemanticsNodeInteraction, expectedText: String) {
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
    val layout = layouts.single()
    val lastLine = layout.lineCount - 1
    assertEquals(
        "All characters must be laid out without truncation",
        expectedText.length,
        layout.getLineEnd(lastLine, visibleEnd = true),
    )
    assertFalse("Text must not overflow vertically", layout.didOverflowHeight)
    assertFalse("Text must not be ellipsized", layout.isLineEllipsized(lastLine))
    for (line in 0..lastLine) {
      val renderedWidth = layout.getLineRight(line) - layout.getLineLeft(line)
      assertTrue(
          "Rendered line width ($renderedWidth) must fit within layout width (${layout.size.width})",
          renderedWidth <= layout.size.width + 1f,
      )
    }
  }
}
