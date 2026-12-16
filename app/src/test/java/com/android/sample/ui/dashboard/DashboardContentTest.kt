// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.dashboard

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.android.sample.model.session.RingMode
import com.android.sample.model.session.RingState
import com.android.sample.ui.eventplanning.EventKind
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.color
import com.android.sample.ui.theme.labelRes
import com.android.sample.ui.theme.pluralLabelRes
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class DashboardContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun createTestRing(
      mode: RingMode = RingMode.STUDYING,
      progress: Float = 0.5f,
      segmentRemaining: Duration = Duration.ofMinutes(15),
      sessionRemaining: Duration = Duration.ofMinutes(45),
      isOvertime: Boolean = false,
      now: Instant = Instant.now(),
  ): RingState =
      RingState(
          mode = mode,
          progress = progress,
          segmentRemaining = segmentRemaining,
          sessionRemaining = sessionRemaining,
          isOvertime = isOvertime,
          segmentEndsAt = now.plus(segmentRemaining),
          sessionEndsAt = now.plus(sessionRemaining),
          sessionStartsAt = now.minus(Duration.ofMinutes(15)),
          breakFrequency = Duration.ofMinutes(45),
          breakLength = Duration.ofMinutes(15),
      )

  /** Displays the current event section and card when current sessions list is not empty. */
  @Test
  fun showsCurrentEventCardWhenCurrentSessionsNotEmpty() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session = DashboardSession("09:00", "10:30", "Algebra", EventType.STUDY_SESSION),
            ring = ring,
            canRecord = true,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_CARD_SECTION)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_CARD, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /** Hides the current event section when current sessions list is empty. */
  @Test
  fun hidesCurrentEventCardWhenCurrentSessionsEmpty() {
    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), currentSessions = emptyList())
    }
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_CARD_SECTION)
        .assertDoesNotExist()
  }

  /** Displays the start tracking button when canRecord is true and not recording. */
  @Test
  fun showsStartTrackingButtonWhenCanRecordAndNotRecording() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session = DashboardSession("09:00", "10:30", "Algebra", EventType.STUDY_SESSION),
            ring = ring,
            canRecord = true,
            isRecording = false,
        )

    var startClicks = 0
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
          onStartTracking = { startClicks++ },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, startClicks)
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertDoesNotExist()
  }

  /** Displays the pause tracking button when isRecording is true. */
  @Test
  fun showsPauseTrackingButtonWhenIsRecording() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session = DashboardSession("09:00", "10:30", "Algebra", EventType.STUDY_SESSION),
            ring = ring,
            canRecord = true,
            isRecording = true,
        )

    var pauseClicks = 0
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
          onPauseTracking = { pauseClicks++ },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, pauseClicks)
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertDoesNotExist()
  }

  /** Displays untracked helper message when canRecord is false. */
  @Test
  fun showsUntrackedHelperMessageWhenCanRecordIsFalse() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session =
                DashboardSession("09:00", "10:30", "History", EventType.COURSE, isClickable = true),
            ring = ring,
            canRecord = false,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_BUTTON).assertIsDisplayed()
  }

  /**
   * Still shows the pause tracking button when an already-recording session becomes untracked
   * (canRecord is false, isRecording is true).
   */
  @Test
  fun showsPauseTrackingButtonWhenRecordingBecomesUntracked() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session =
                DashboardSession("09:00", "10:30", "History", EventType.COURSE, isClickable = true),
            ring = ring,
            canRecord = false,
            isRecording = true,
        )

    var pauseClicks = 0
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
          onPauseTracking = { pauseClicks++ },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, pauseClicks)
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertDoesNotExist()
  }

  /**
   * Displays the event-type-specific untracked message (with plural event type name and preferences
   * hint) when untrackedReason is EVENT_TYPE.
   */
  @Test
  fun showsUntrackedEventTypeMessageForEachEventType() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ring = createTestRing()
    var eventType by mutableStateOf(EventType.COURSE)

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions =
              listOf(
                  CurrentSession(
                      session =
                          DashboardSession(
                              "09:00",
                              "10:30",
                              "Algebra",
                              eventType,
                              isClickable = true,
                          ),
                      ring = ring,
                      canRecord = false,
                      untrackedReason = UntrackedReason.EVENT_TYPE,
                  )
              ),
      )
    }

    EventType.entries.forEach { type ->
      eventType = type
      composeTestRule.waitForIdle()
      val expected =
          context.getString(
              R.string.dashboard_untracked_event_type_helper,
              context.getString(type.pluralLabelRes()),
          )
      composeTestRule
          .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
          .assertIsDisplayed()
          .assertTextEquals(expected)
    }
  }

  /** Displays the untracked subject message when untrackedReason is SUBJECT. */
  @Test
  fun showsUntrackedSubjectMessageWhenReasonIsSubject() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ring = createTestRing()
    val session =
        CurrentSession(
            session =
                DashboardSession(
                    "09:00",
                    "10:30",
                    "History",
                    EventType.STUDY_SESSION,
                    isClickable = true,
                ),
            ring = ring,
            canRecord = false,
            untrackedReason = UntrackedReason.SUBJECT,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.dashboard_untracked_helper))
  }

  /** Renders task checklist section and forwards task toggle clicks. */
  @Test
  fun rendersTasksListAndCheckbox() {
    val ring = createTestRing()
    val session =
        CurrentSession(
            session = DashboardSession("09:00", "10:30", "Algebra", EventType.STUDY_SESSION),
            ring = ring,
            canRecord = true,
            tasks = listOf(EventTask("Exercise 1"), EventTask("Exercise 2")),
        )

    var toggledIdx: Int? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
          onToggleTask = { _, idx -> toggledIdx = idx },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.TASKS_CONTAINER, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.taskItem(0), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.taskCheckbox(0), useUnmergedTree = true)
        .performClick()
    assertEquals(0, toggledIdx)
  }

  /** Displays Your Day card with localized title. */
  @Test
  fun showsYourDayCardWithLocalizedTitle() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardContent(sessions = emptyList()) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.CONTENT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.YOUR_DAY_CARD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.YOUR_DAY_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_your_day))
  }

  @Test
  fun showsStatsCardWithLocalizedTitle() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardContent(sessions = emptyList()) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.STATS_CARD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.STATS_TITLE)
        .assertTextEquals(context.getString(R.string.dashboard_your_stats))
  }

  /**
   * Tapping "View more options" for a subject invokes its callback; tapping the day card does not.
   */
  @Test
  fun tappingMoreOptionsInvokesOnMoreStatsClick() {
    var moreStatsClicks = 0
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          subjectStats = listOf(DashboardSubjectStat(subject = "Math")),
          onMoreStatsClick = { moreStatsClicks++ },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.YOUR_DAY_CARD).performClick()
    assertEquals(0, moreStatsClicks)

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.STATS_SELECTOR)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.statsSubjectOption(0)).performClick()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.STATS_MORE_OPTIONS)
        .performScrollTo()
        .performClick()
    assertEquals(1, moreStatsClicks)
  }

  @Test
  fun clickingSessionItemInvokesOnEventCardClickWithSessionId() {
    val session =
        DashboardSession(
            id = "test-session-123",
            startTime = "09:00",
            endTime = "10:30",
            subject = "Physics",
            eventType = EventType.STUDY_SESSION,
        )
    var clickedId: String? = null
    var clickedKind: EventKind? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = listOf(session),
          onEventCardClick = { id, kind ->
            clickedId = id
            clickedKind = kind
          },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
    assertEquals("test-session-123", clickedId)
    assertEquals(EventKind.PERSONAL, clickedKind)
  }

  @Test
  fun clickingGroupSessionItemInvokesOnEventCardClickWithGroupKind() {
    val session =
        DashboardSession(
            id = "group-session-456",
            startTime = "10:15",
            endTime = "12:00",
            subject = "Algebra",
            eventType = EventType.STUDY_SESSION,
            location = "CO1",
            isClickable = true,
            participantCount = 4,
            eventKind = EventKind.GROUP_SESSION,
        )
    var clickedId: String? = null
    var clickedKind: EventKind? = null
    var clickedParticipantsId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = listOf(session),
          onEventCardClick = { id, kind ->
            clickedId = id
            clickedKind = kind
          },
          onParticipantsClick = { clickedParticipantsId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).performClick()
    assertEquals("group-session-456", clickedId)
    assertEquals(EventKind.GROUP_SESSION, clickedKind)
    assertNull(clickedParticipantsId)
  }

  @Test
  fun nonClickableSessionItemHasNoClickAction() {
    val session =
        DashboardSession(
            id = "group-session-123",
            startTime = "09:00",
            endTime = "10:30",
            subject = "Physics",
            eventType = EventType.STUDY_SESSION,
            isClickable = false,
        )
    var clickedId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = listOf(session),
          onEventCardClick = { id, _ -> clickedId = id },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionItem(0))
        .assertHasNoClickAction()
        .performClick()
    assertNull(clickedId)
  }

  // Checks that an empty day shows the non-clickable empty container with title above helper text.
  @Test
  fun emptySessionsShowLocalizedEmptyDayWithoutSessionItemsOrTimelineRail() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val emptyTitle = context.getString(R.string.dashboard_no_sessions)
    val emptyHint = context.getString(R.string.dashboard_no_sessions_hint)
    composeTestRule.setContent { DashboardContent(sessions = emptyList()) }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.EMPTY_DAY)
        .assertIsDisplayed()
        .assertHasNoClickAction()
        .assert(
            hasAnyDescendant(hasText(emptyTitle, substring = false))
                .and(hasAnyDescendant(hasText(emptyHint, substring = false)))
        )
    val titleNode = composeTestRule.onNodeWithText(emptyTitle, useUnmergedTree = true)
    val hintNode = composeTestRule.onNodeWithText(emptyHint, useUnmergedTree = true)
    titleNode.assertIsDisplayed()
    hintNode.assertIsDisplayed()
    assertTrue(
        "Empty day title must appear above helper text",
        titleNode.getUnclippedBoundsInRoot().bottom <= hintNode.getUnclippedBoundsInRoot().top,
    )
    composeTestRule.onNodeWithTag(DashboardContentTestTags.sessionItem(0)).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionTimelineRail(0))
        .assertDoesNotExist()
  }

  // Checks that the empty day container expands without clipping under a large font scale.
  @Test
  fun emptyDayContainerExpandsWithoutClippingUnderLargeFontScale() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val emptyTitle = context.getString(R.string.dashboard_no_sessions)
    val emptyHint = context.getString(R.string.dashboard_no_sessions_hint)
    composeTestRule.setContent {
      val currentDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides androidx.compose.ui.unit.Density(currentDensity.density, 2f)
      ) {
        DashboardDayCard(sessions = emptyList())
      }
    }

    val containerBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.EMPTY_DAY)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val titleBounds =
        composeTestRule
            .onNodeWithText(emptyTitle, useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val hintBounds =
        composeTestRule
            .onNodeWithText(emptyHint, useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

    assertTrue(
        "Title must stay inside the empty day container",
        titleBounds.top >= containerBounds.top && titleBounds.bottom <= containerBounds.bottom,
    )
    assertTrue(
        "Helper text must stay inside the empty day container",
        hintBounds.top >= containerBounds.top && hintBounds.bottom <= containerBounds.bottom,
    )
  }

  @Test
  fun sessionItemsShowStackedTimesTimelineRailAndTextsInOrder() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sessions =
        listOf(
            DashboardSession(
                startTime = "08:15",
                endTime = "09:45",
                subject = "Algebra",
                eventType = EventType.STUDY_SESSION,
            ),
            DashboardSession(
                startTime = "13:00",
                endTime = "14:30",
                subject = "Chemistry",
                eventType = EventType.EXERCISE_SESSION,
            ),
        )
    composeTestRule.setContent { DashboardContent(sessions = sessions) }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.EMPTY_DAY).assertDoesNotExist()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_no_sessions))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithText(context.getString(R.string.dashboard_no_sessions_hint))
        .assertDoesNotExist()
    sessions.forEachIndexed { index, session ->
      val itemTag = DashboardContentTestTags.sessionItem(index)
      val itemNode = composeTestRule.onNodeWithTag(itemTag, useUnmergedTree = true)
      itemNode.assertIsDisplayed()

      val startNode =
          composeTestRule
              .onNodeWithTag(
                  DashboardContentTestTags.sessionStartTime(index),
                  useUnmergedTree = true,
              )
              .assertIsDisplayed()
              .assertTextEquals(session.startTime)
      val endNode =
          composeTestRule
              .onNodeWithTag(DashboardContentTestTags.sessionEndTime(index), useUnmergedTree = true)
              .assertIsDisplayed()
              .assertTextEquals(session.endTime)
      assertTrue(
          "startTime must appear above endTime",
          startNode.getUnclippedBoundsInRoot().top < endNode.getUnclippedBoundsInRoot().top,
      )
      composeTestRule
          .onNodeWithTag(
              DashboardContentTestTags.sessionTimelineRail(index),
              useUnmergedTree = true,
          )
          .assertIsDisplayed()

      val typeLabel = context.getString(session.eventType.labelRes())
      val subject = requireNotNull(session.subject)
      listOf(session.startTime, session.endTime, subject, typeLabel).forEach { text ->
        composeTestRule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
        composeTestRule
            .onAllNodes(hasText(text, substring = false), useUnmergedTree = true)
            .assertCountEquals(1)
      }
      itemNode.assert(
          hasAnyDescendant(hasText(session.startTime, substring = false))
              .and(hasAnyDescendant(hasText(session.endTime, substring = false)))
              .and(hasAnyDescendant(hasText(subject, substring = false)))
              .and(hasAnyDescendant(hasText(typeLabel, substring = false)))
      )
      if (index > 0) {
        val previousTop =
            composeTestRule
                .onNodeWithTag(
                    DashboardContentTestTags.sessionItem(index - 1),
                    useUnmergedTree = true,
                )
                .getUnclippedBoundsInRoot()
                .top
        val currentTop = itemNode.getUnclippedBoundsInRoot().top
        assertTrue(
            "Session item ${index - 1} must appear above session item $index",
            previousTop < currentTop,
        )
      }
    }
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionItem(sessions.size))
        .assertDoesNotExist()
  }

  @Test
  fun sessionItemWithLocationDisplaysStackedTimesAndLocationBelowType() {
    val session =
        DashboardSession(
            startTime = "10:00",
            endTime = "11:30",
            subject = "Physics",
            eventType = EventType.COURSE,
            location = "CO 020",
        )
    composeTestRule.setContent { DashboardContent(sessions = listOf(session)) }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionTime(0), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartTime(0), useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals("10:00")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionEndTime(0), useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals("11:30")
    val subjectBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionSubject(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Physics")
            .getUnclippedBoundsInRoot()
    val typeBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionType(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val locationBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionLocation(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("CO 020")
            .getUnclippedBoundsInRoot()

    assertTrue("Event type must appear below subject", typeBounds.top >= subjectBounds.bottom)
    assertTrue("Location must appear below event type", locationBounds.top >= typeBounds.bottom)
  }

  @Test
  fun nullSubjectFallsBackToOtherLabelAndMissingLocationOmitsRow() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val session =
        DashboardSession(
            startTime = "11:00",
            endTime = "12:00",
            subject = null,
            eventType = EventType.LAB,
            location = "  ",
        )
    composeTestRule.setContent { DashboardContent(sessions = listOf(session)) }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionSubject(0), useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.event_type_other))
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionLocation(0), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun longSubjectTruncatesToSingleLineWithEllipsis() {
    val longSubject = "Advanced statistical mechanics and computational modelling workshop"
    composeTestRule.setContent {
      Box(Modifier.requiredSize(width = 360.dp, height = 800.dp)) {
        DashboardContent(
            sessions =
                listOf(
                    DashboardSession(
                        startTime = "10:00",
                        endTime = "12:00",
                        subject = longSubject,
                    ),
                ),
        )
      }
    }

    var textLayoutResult: TextLayoutResult? = null
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionSubject(0), useUnmergedTree = true)
        .assertIsDisplayed()
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getTextLayoutResult ->
          val results = mutableListOf<TextLayoutResult>()
          assertTrue(getTextLayoutResult.invoke(results))
          textLayoutResult = results.single()
        }

    val layoutResult = checkNotNull(textLayoutResult)
    assertEquals(1, layoutResult.lineCount)
    assertTrue(layoutResult.hasVisualOverflow)
  }

  @Test
  fun groupSessionShowsClickableParticipantsPillAndPersonalSessionOmitsIt() {
    val sessions =
        listOf(
            DashboardSession(
                id = "group-1",
                startTime = "10:15",
                endTime = "12:00",
                subject = "Algebra",
                eventType = EventType.STUDY_SESSION,
                location = "CO1",
                isClickable = false,
                participantCount = 4,
            ),
            DashboardSession(
                id = "personal-1",
                startTime = "14:00",
                endTime = "15:30",
                subject = "SwEnt",
                eventType = EventType.LAB,
                isClickable = true,
                participantCount = null,
            ),
        )
    var clickedParticipantsId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = sessions,
          onParticipantsClick = { clickedParticipantsId = it },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionParticipantsPill(0))
        .assertIsDisplayed()
        .performClick()
    assertEquals("group-1", clickedParticipantsId)

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionParticipantsPill(1))
        .assertDoesNotExist()
  }

  /** Verifies that DashboardSessionRow renders custom trailing content in its bottom-right slot. */
  @Test
  fun sessionRowSupportsTrailingContentSlot() {
    val session =
        DashboardSession(
            id = "personal-1",
            startTime = "14:00",
            endTime = "15:30",
            subject = "SwEnt",
            eventType = EventType.LAB,
            location = "CM5",
        )
    composeTestRule.setContent {
      DashboardSessionRow(
          session = session,
          index = 0,
          trailingContent = {
            Text(text = "Start now", modifier = Modifier.testTag("custom_trailing_slot"))
          },
      )
    }

    composeTestRule
        .onNodeWithTag("custom_trailing_slot", useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Verifies that timeline rails draw each session's eventType.color dot and connect subsequent
   * rows with a top line segment.
   */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun timelineRailsDrawEventTypeDotColorsAndConnectingLineAcrossSessions() {
    val sessions =
        listOf(
            DashboardSession(
                id = "session-1",
                startTime = "08:15",
                endTime = "10:00",
                subject = "Physics",
                eventType = EventType.COURSE,
                location = "CO 020",
            ),
            DashboardSession(
                id = "session-2",
                startTime = "10:15",
                endTime = "12:00",
                subject = "Algorithms",
                eventType = EventType.EXAM,
                location = "BC 420",
            ),
        )
    var expectedCourseDot = androidx.compose.ui.graphics.Color.Unspecified
    var expectedExamDot = androidx.compose.ui.graphics.Color.Unspecified
    var expectedLineColor = androidx.compose.ui.graphics.Color.Unspecified
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
        expectedCourseDot = EventType.COURSE.color
        expectedExamDot = EventType.EXAM.color
        expectedLineColor = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant
        Box(Modifier.requiredSize(width = 360.dp, height = 800.dp)) {
          DashboardDayCard(sessions = sessions)
        }
      }
    }

    val firstRail =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionTimelineRail(0))
            .captureToImage()
            .toPixelMap()
    val secondRail =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionTimelineRail(1))
            .captureToImage()
            .toPixelMap()

    val firstCenterColumn =
        (0 until firstRail.height).map { y -> firstRail[firstRail.width / 2, y] }
    val secondCenterColumn =
        (0 until secondRail.height).map { y -> secondRail[secondRail.width / 2, y] }

    assertTrue(
        "First rail dot must use EventType.COURSE.color",
        firstCenterColumn.any { it == expectedCourseDot },
    )
    assertTrue(
        "Second rail dot must use EventType.EXAM.color",
        secondCenterColumn.any { it == expectedExamDot },
    )
    assertFalse(
        "First row must not draw a connecting line segment above its dot",
        firstRail[firstRail.width / 2, 0] == expectedLineColor,
    )
    assertTrue(
        "Second row must draw a connecting line segment above its dot",
        secondRail[secondRail.width / 2, 0] == expectedLineColor,
    )
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun largeFontScaleRendersTimelineSessionWithoutOverlap() {
    val session =
        DashboardSession(
            id = "session-1",
            startTime = "10:15",
            endTime = "12:00",
            subject = "Algebra",
            eventType = EventType.STUDY_SESSION,
            location = "CO1",
        )
    composeTestRule.setContent {
      val currentDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = currentDensity.density, fontScale = 2.0f)
      ) {
        Box(Modifier.requiredSize(width = 360.dp, height = 800.dp)) {
          DashboardContent(sessions = listOf(session))
        }
      }
    }

    val startBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionStartTime(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val endBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionEndTime(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val railBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionTimelineRail(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val subjectBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.sessionSubject(0), useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

    assertTrue("startTime must not overlap endTime", startBounds.bottom <= endBounds.top)
    assertTrue("Times must stay left of timeline rail", startBounds.right <= railBounds.left)
    assertTrue(
        "Card content must stay right of timeline rail",
        railBounds.right <= subjectBounds.left,
    )
  }

  @Test
  fun lastOfEightSessionsCanBeScrolledIntoView() {
    val sessions =
        (1..8).map { index ->
          DashboardSession(
              startTime = "%02d:00".format(index),
              endTime = "%02d:00".format(index + 1),
              subject = "Subject $index",
          )
        }
    val lastSession = sessions.last()
    val lastSessionTag = DashboardContentTestTags.sessionItem(sessions.lastIndex)
    composeTestRule.setContent { DashboardContent(sessions = sessions) }

    composeTestRule.onNodeWithTag(lastSessionTag).performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText(requireNotNull(lastSession.subject)).assertIsDisplayed()
  }

  @Test
  fun statsTilesShowTheirLocalizedLabels() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardContent(sessions = emptyList()) }

    listOf(
            DashboardContentTestTags.STAT_AVERAGE_DAILY to R.string.dashboard_stat_average_daily,
            DashboardContentTestTags.STAT_TOTAL_SESSIONS to R.string.dashboard_stat_total_sessions,
            DashboardContentTestTags.STAT_AVERAGE_FOCUS to R.string.dashboard_stat_average_focus,
        )
        .forEach { (tileTag, labelResource) ->
          composeTestRule.onNodeWithTag(tileTag).onChildren().assertCountEquals(2)
          composeTestRule
              .onNodeWithTag(tileTag)
              .assert(
                  hasAnyDescendant(hasText(context.getString(labelResource), substring = false))
              )
        }
  }

  @Test
  fun statsCardShowsLocalizedHint() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent { DashboardContent(sessions = emptyList()) }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.STATS_HINT)
        .assertTextEquals(context.getString(R.string.dashboard_stats_placeholder))
  }

  @Test
  fun defaultStatsShowLocalizedEmptyValueInEveryTile() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val emptyValue = context.getString(R.string.dashboard_stat_empty_value)
    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), stats = DashboardStats())
    }

    listOf(
            DashboardContentTestTags.STAT_AVERAGE_DAILY,
            DashboardContentTestTags.STAT_TOTAL_SESSIONS,
            DashboardContentTestTags.STAT_AVERAGE_FOCUS,
        )
        .forEach { tileTag ->
          composeTestRule.onNodeWithTag(tileTag).onChildren().assertCountEquals(2)
          composeTestRule
              .onNodeWithTag(tileTag)
              .assert(hasAnyDescendant(hasText(emptyValue, substring = false)))
        }
  }

  @Test
  fun populatedStatsShowOnlyTheirOwnValueInEachTile() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val emptyValue = context.getString(R.string.dashboard_stat_empty_value)
    val stats =
        DashboardStats(
            averageDailyStudyTime = "1h 20m",
            totalSessions = "12",
            averageFocusDuration = "35m",
            // The focus ring shows an em dash too, so it needs a value for none to remain.
            focusScorePercent = "80%",
            focusScoreProgress = 0.8f,
        )
    val tileValues =
        listOf(
            DashboardContentTestTags.STAT_AVERAGE_DAILY to "1h 20m",
            DashboardContentTestTags.STAT_TOTAL_SESSIONS to "12",
            DashboardContentTestTags.STAT_AVERAGE_FOCUS to "35m",
        )
    composeTestRule.setContent { DashboardContent(sessions = emptyList(), stats = stats) }

    tileValues.forEach { (tileTag, value) ->
      composeTestRule.onNodeWithTag(tileTag).onChildren().assertCountEquals(2)
      composeTestRule
          .onNodeWithTag(tileTag)
          .assert(hasAnyDescendant(hasText(value, substring = false)))
    }
    composeTestRule
        .onNodeWithText(emptyValue, substring = false, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun mixedStatsShowEmDashOnlyForMissingValues() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val emptyValue = context.getString(R.string.dashboard_stat_empty_value)
    val stats =
        DashboardStats(
            averageDailyStudyTime = "1h 20m",
            totalSessions = null,
            averageFocusDuration = "35m",
        )
    val tileValues =
        listOf(
            DashboardContentTestTags.STAT_AVERAGE_DAILY to "1h 20m",
            DashboardContentTestTags.STAT_TOTAL_SESSIONS to emptyValue,
            DashboardContentTestTags.STAT_AVERAGE_FOCUS to "35m",
        )
    composeTestRule.setContent { DashboardContent(sessions = emptyList(), stats = stats) }

    tileValues.forEach { (tileTag, value) ->
      val tile = composeTestRule.onNodeWithTag(tileTag)
      tile.onChildren().assertCountEquals(2)
      tile.assert(hasAnyDescendant(hasText(value, substring = false)))
      (tileValues.map { it.second } - value).forEach { otherValue ->
        tile.assert(hasAnyDescendant(hasText(otherValue, substring = false)).not())
      }
    }
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun sideBySideStatTilesHaveEqualHeightWhenLabelsWrap() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent {
      Box(Modifier.requiredSize(width = 360.dp, height = 800.dp)) {
        DashboardContent(sessions = emptyList())
      }
    }

    val longLabelLayout = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithText(
            context.getString(R.string.dashboard_stat_average_daily),
            useUnmergedTree = true,
        )
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getTextLayoutResult ->
          assertTrue(getTextLayoutResult.invoke(longLabelLayout))
        }
    assertTrue(
        "The narrow layout must wrap the longer label",
        longLabelLayout.single().lineCount > 1,
    )

    val averageDailyBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.STAT_AVERAGE_DAILY)
            .getUnclippedBoundsInRoot()
    val totalSessionsBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.STAT_TOTAL_SESSIONS)
            .getUnclippedBoundsInRoot()
    assertEquals(
        "Side-by-side statistic tiles must have equal heights",
        averageDailyBounds.bottom - averageDailyBounds.top,
        totalSessionsBounds.bottom - totalSessionsBounds.top,
    )
  }

  /** Carousel displays pager indicator dots and cards when multiple current sessions exist. */
  @Test
  fun currentSessionCarousel_rendersCarouselAndDotsForMultipleSessions() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val session1 =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = false,
        )
    val session2 =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s2",
                    startTime = "11:00",
                    endTime = "12:30",
                    subject = "Physics",
                    eventType = EventType.EXERCISE_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = false,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session1, session2),
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER_INDICATOR)
        .assertIsDisplayed()
  }

  /** Clicking Start, Pause, and task checkboxes invokes corresponding callbacks. */
  @Test
  fun currentSessionCard_trackingControlButtonsTriggerCallbacks() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val stoppedSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = false,
            tasks = listOf(EventTask("Task A")),
        )

    var startedId: String? = null
    var toggledIndex: Int? = null

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(stoppedSession),
          onStartTracking = { startedId = it },
          onToggleTask = { _, idx -> toggledIndex = idx },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON).performClick()
    assertEquals("s1", startedId)

    composeTestRule.onNodeWithTag(DashboardContentTestTags.taskCheckbox(0)).performClick()
    assertEquals(0, toggledIndex)
  }

  /** Pause button triggers onPauseTracking when recording. */
  @Test
  fun currentSessionCard_pauseButtonTriggersPauseCallback() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val recordingSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = true,
        )

    var pausedId: String? = null

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(recordingSession),
          onPauseTracking = { pausedId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON).performClick()
    assertEquals("s1", pausedId)
  }

  /** Resume button in Break mode invokes onStartTracking callback. */
  @Test
  fun currentSessionCard_breakModeButtonTriggersResume() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.BREAK,
            progress = 0.7f,
            segmentRemaining = Duration.ofMinutes(8),
            sessionRemaining = Duration.ofMinutes(30),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(8)),
            sessionEndsAt = now.plus(Duration.ofMinutes(30)),
            sessionStartsAt = now.minus(Duration.ofMinutes(60)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val breakSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Physics",
                    eventType = EventType.EXERCISE_SESSION,
                ),
            ring = ring,
            canRecord = true,
            isRecording = false,
        )

    var resumedId: String? = null

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(breakSession),
          onStartTracking = { resumedId = it },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON).performClick()
    assertEquals("s1", resumedId)
  }

  /** Untracked sessions display tracking unavailable notice. */
  @Test
  fun currentSessionCard_untrackedSessionDisplaysNotice() {
    val now = Instant.now()
    val ring =
        RingState(
            mode = RingMode.STUDYING,
            progress = 0.5f,
            segmentRemaining = Duration.ofMinutes(15),
            sessionRemaining = Duration.ofMinutes(45),
            isOvertime = false,
            segmentEndsAt = now.plus(Duration.ofMinutes(15)),
            sessionEndsAt = now.plus(Duration.ofMinutes(45)),
            sessionStartsAt = now.minus(Duration.ofMinutes(45)),
            breakFrequency = Duration.ofMinutes(45),
            breakLength = Duration.ofMinutes(15),
        )
    val untrackedSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "14:00",
                    endTime = "15:30",
                    subject = "History",
                    eventType = EventType.COURSE,
                ),
            ring = ring,
            canRecord = false,
            isRecording = false,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(untrackedSession),
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_BUTTON).assertIsDisplayed()
  }

  /**
   * Group sessions hide End event, tracking buttons, and untracked helper, and are not clickable.
   */
  @Test
  fun currentSessionCard_groupSession_hidesEndEventAndTrackingControls() {
    val groupSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "group-1",
                    startTime = "14:00",
                    endTime = "15:30",
                    subject = "Algorithms",
                    eventType = EventType.STUDY_SESSION,
                    isClickable = true,
                    eventKind = EventKind.GROUP_SESSION,
                ),
            ring = createTestRing(),
            canRecord = false,
            isRecording = false,
        )

    var clickedEvent: Pair<String, EventKind>? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(groupSession),
          onEventCardClick = { id, kind -> clickedEvent = id to kind },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.currentEventCard(0))
        .assertIsDisplayed()
        .performClick()
    composeTestRule.onNodeWithTag(DashboardContentTestTags.END_EVENT_BUTTON).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.UNTRACKED_HELPER_TEXT)
        .assertDoesNotExist()
    assertEquals("group-1" to EventKind.GROUP_SESSION, clickedEvent)
  }

  /** Rapid double taps on Start/Pause within the cooldown window ignore the second tap. */
  @Test
  fun currentSessionCard_trackingToggleCooldown_ignoresRapidDoubleTap() {
    var isRecording by mutableStateOf(false)
    val calls = mutableListOf<String>()
    val baseSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
            isRecording = false,
        )

    composeTestRule.setContent {
      CurrentSessionCard(
          currentSession = baseSession.copy(isRecording = isRecording),
          onStartTracking = {
            calls.add("start")
            isRecording = true
          },
          onPauseTracking = {
            calls.add("pause")
            isRecording = false
          },
      )
    }
    composeTestRule.waitForIdle()
    composeTestRule.mainClock.autoAdvance = false

    // First tap starts tracking; Pause replaces Start but stays disabled during the cooldown.
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(150L)

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertIsDisplayed()
        .assertIsNotEnabled()
        .performClick()
    assertEquals(listOf("start"), calls)

    // After the cooldown expires, Pause becomes enabled and handles a tap; immediate re-start is
    // ignored during the next cooldown window.
    composeTestRule.mainClock.advanceTimeBy(600L)
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.PAUSE_TRACKING_BUTTON)
        .assertIsEnabled()
        .performClick()
    composeTestRule.mainClock.advanceTimeBy(150L)

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertIsDisplayed()
        .assertIsNotEnabled()
        .performClick()
    assertEquals(listOf("start", "pause"), calls)

    composeTestRule.mainClock.advanceTimeBy(600L)
    composeTestRule.onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON).assertIsEnabled()
  }

  /** A very long location must not squeeze the subject out of view on a 411 dp screen. */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun currentSessionCard_longLocation_keepsSubjectVisibleOnSingleLine() {
    val longLocation = "Rolex Learning Center, study room 3, second floor near the cafeteria"
    val session =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Linear Algebra",
                    eventType = EventType.STUDY_SESSION,
                    location = longLocation,
                ),
            ring = createTestRing(),
            canRecord = true,
            isRecording = false,
        )

    composeTestRule.setContent {
      Box(Modifier.requiredSize(width = 411.dp, height = 800.dp)) {
        DashboardContent(sessions = emptyList(), currentSessions = listOf(session))
      }
    }

    val subjectNode = composeTestRule.onNodeWithText("Linear Algebra").assertIsDisplayed()
    val subjectBounds = subjectNode.getUnclippedBoundsInRoot()
    assertTrue("Subject must have positive width", subjectBounds.right - subjectBounds.left > 0.dp)

    val subjectLayouts = mutableListOf<TextLayoutResult>()
    subjectNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
      assertTrue(it(subjectLayouts))
    }
    assertEquals(1, subjectLayouts.single().lineCount)
    composeTestRule.onNodeWithText(longLocation).assertIsDisplayed()
  }

  /**
   * Tracking and End event button labels render without truncation at 360 dp (1x, 2x) and 411 dp
   * (2x).
   */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun currentSessionCard_controlButtons_neverTruncateAtNarrowWidthsOrLargeFontScale() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pauseLabel = context.getString(R.string.dashboard_pause_tracking_time)
    val startLabel = context.getString(R.string.dashboard_start_tracking_time)
    val endLabel = context.getString(R.string.dashboard_end_event)

    val baseSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
            isRecording = true,
        )

    var widthDp by mutableStateOf(360.dp)
    var fontScale by mutableStateOf(1f)
    var isRecording by mutableStateOf(true)

    composeTestRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale)
      ) {
        Box(Modifier.requiredSize(width = widthDp, height = 1000.dp)) {
          DashboardContent(
              sessions = emptyList(),
              currentSessions = listOf(baseSession.copy(isRecording = isRecording)),
          )
        }
      }
    }

    val scenarios =
        listOf(
            Triple(360.dp, 1f, true),
            Triple(360.dp, 2f, true),
            Triple(411.dp, 2f, false),
        )
    scenarios.forEach { (w, scale, recording) ->
      widthDp = w
      fontScale = scale
      isRecording = recording
      composeTestRule.waitForIdle()

      val expectedTrackingLabel = if (recording) pauseLabel else startLabel
      assertFullButtonTextVisible(expectedTrackingLabel)
      assertFullButtonTextVisible(endLabel)
    }
  }

  private fun assertFullButtonTextVisible(expectedText: String) {
    val node =
        composeTestRule.onNodeWithText(expectedText, useUnmergedTree = true).assertIsDisplayed()
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
    val layout = layouts.single()
    val lastLine = layout.lineCount - 1
    assertEquals(expectedText.length, layout.getLineEnd(lastLine, visibleEnd = true))
    assertFalse(
        "Button text '$expectedText' must not be ellipsized",
        layout.isLineEllipsized(lastLine),
    )
    assertFalse(
        "Button text '$expectedText' must not overflow vertically",
        layout.didOverflowHeight,
    )
  }

  /** Start button is disabled and ignores clicks when another overlapping session is running. */
  @Test
  fun currentSessionCard_blockedByOtherRunning_disablesStartButton() {
    val blockedSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "blocked-1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Physics",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
            isBlockedByOtherRunning = true,
            isRecording = false,
        )
    var startedId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(blockedSession),
          onStartTracking = { startedId = it },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.START_TRACKING_BUTTON)
        .assertIsDisplayed()
        .assertIsNotEnabled()
        .performClick()
    assertNull(startedId)
  }

  /** Tapping a personal current session card invokes onEventCardClick with its session id. */
  @Test
  fun currentSessionCard_personalCardClick_invokesOnEventCardClickWithId() {
    val personalSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "personal-42",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                    isClickable = true,
                ),
            ring = createTestRing(),
            canRecord = true,
            isRecording = false,
        )
    var clickedId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(personalSession),
          onEventCardClick = { id, _ -> clickedId = id },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.currentEventCard(0)).performClick()
    assertEquals("personal-42", clickedId)
  }

  /** Swiping the carousel to page 1 displays the second session and moves the active dot. */
  @Test
  fun currentSessionCarousel_swipeToSecondPage_showsSecondSessionAndMovesActiveDot() {
    val session1 =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
        )
    val session2 =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s2",
                    startTime = "09:00",
                    endTime = "11:00",
                    subject = "Quantum Mechanics",
                    eventType = EventType.COURSE,
                ),
            ring = createTestRing(),
            canRecord = false,
        )

    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session1, session2),
      )
    }

    composeTestRule.onNodeWithText("Algebra").assertIsDisplayed()
    val dots =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER_INDICATOR)
            .onChildren()
    dots.assertCountEquals(2)
    dots[0].assertIsSelected()
    dots[1].assertIsNotSelected()

    composeTestRule.onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER).performTouchInput {
      swipeLeft()
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Quantum Mechanics").assertIsDisplayed()
    dots[0].assertIsNotSelected()
    dots[1].assertIsSelected()
  }

  /** Removing an earlier session keeps the pager anchored on the session currently viewed. */
  @Test
  fun currentSessionCarousel_whenEarlierSessionEnds_staysOnCurrentSession() {
    val algebra =
        CurrentSession(
            session =
                DashboardSession(
                    id = "algebra",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
        )
    val biology =
        CurrentSession(
            session =
                DashboardSession(
                    id = "biology",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Biology",
                    eventType = EventType.COURSE,
                ),
            ring = createTestRing(),
            canRecord = true,
        )
    val chem =
        CurrentSession(
            session =
                DashboardSession(
                    id = "chem",
                    startTime = "09:00",
                    endTime = "11:00",
                    subject = "Chem",
                    eventType = EventType.LAB,
                ),
            ring = createTestRing(),
            canRecord = true,
        )

    var sessions by mutableStateOf(listOf(algebra, biology, chem))
    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), currentSessions = sessions)
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER).performTouchInput {
      swipeLeft()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Biology").assertIsDisplayed()

    // Algebra ends and disappears from the list; the pager must stay on Biology, not jump to Chem.
    sessions = listOf(biology, chem)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Biology").assertIsDisplayed()
    composeTestRule.onNodeWithText("Chem").assertDoesNotExist()
  }

  /** Pager indicator dots are hidden when only one current session is active. */
  @Test
  fun currentSessionCarousel_singleSession_hidesPagerIndicator() {
    val session =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
        )
    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), currentSessions = listOf(session))
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_PAGER_INDICATOR)
        .assertDoesNotExist()
  }

  /** Overtime card shows the "Overtime" label both inside the ring and below the ring. */
  @Test
  fun currentSessionCard_overtime_showsOvertimeTextBelowRing() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val overtimeLabel = context.getString(R.string.dashboard_overtime)
    val overtimeSession =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Analysis",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring =
                createTestRing(
                    progress = 1f,
                    segmentRemaining = Duration.ZERO,
                    sessionRemaining = Duration.ZERO,
                    isOvertime = true,
                ),
            canRecord = true,
            isRecording = true,
        )

    composeTestRule.setContent {
      DashboardContent(sessions = emptyList(), currentSessions = listOf(overtimeSession))
    }

    val ringBounds =
        composeTestRule
            .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
    val overtimeNodes = composeTestRule.onAllNodesWithText(overtimeLabel, useUnmergedTree = true)
    overtimeNodes.assertCountEquals(2)
    val belowRingExists =
        (0 until 2).any { idx ->
          overtimeNodes[idx].getUnclippedBoundsInRoot().top >= ringBounds.bottom
        }
    assertTrue("Expected an 'Overtime' label below the ring", belowRingExists)
  }

  /** Tapping the second task checkbox invokes onToggleTask with index 1 (not 0). */
  @Test
  fun currentSessionCard_tappingSecondTask_invokesOnToggleTaskWithIndex1() {
    val session =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                ),
            ring = createTestRing(),
            canRecord = true,
            tasks = listOf(EventTask("Task A"), EventTask("Task B")),
        )
    var toggledEventId: String? = null
    var toggledIndex: Int? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = emptyList(),
          currentSessions = listOf(session),
          onToggleTask = { eventId, index ->
            toggledEventId = eventId
            toggledIndex = index
          },
      )
    }

    composeTestRule.onNodeWithTag(DashboardContentTestTags.taskCheckbox(1)).performClick()
    assertEquals("s1", toggledEventId)
    assertEquals(1, toggledIndex)
  }

  /** The entire CurrentSessionCard remains readable without clipped text at 2x font scale. */
  @Test
  @Config(qualifiers = "w360dp-h1200dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun currentSessionCard_atLargestFontScale_rendersFullCardWithoutClipping() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val session =
        CurrentSession(
            session =
                DashboardSession(
                    id = "s1",
                    startTime = "09:00",
                    endTime = "10:30",
                    subject = "Algebra",
                    eventType = EventType.STUDY_SESSION,
                    location = "CE 1 515",
                ),
            ring = createTestRing(),
            canRecord = true,
            isRecording = false,
            tasks = listOf(EventTask("Read chapter 3")),
        )

    composeTestRule.setContent {
      val baseDensity = LocalDensity.current
      CompositionLocalProvider(
          LocalDensity provides Density(density = baseDensity.density, fontScale = 2f)
      ) {
        DashboardContent(sessions = emptyList(), currentSessions = listOf(session))
      }
    }

    assertFullTextVisible("Algebra")
    assertFullTextVisible("CE 1 515")
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.CURRENT_EVENT_RING, useUnmergedTree = true)
        .assertIsDisplayed()
    assertFullTextVisible(context.getString(R.string.dashboard_start_tracking_time))
    assertFullTextVisible(context.getString(R.string.dashboard_end_event))
    assertFullTextVisible("Read chapter 3")
  }

  private fun assertFullTextVisible(expectedText: String) {
    val node =
        composeTestRule.onNodeWithText(expectedText, useUnmergedTree = true).assertIsDisplayed()
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
    val layout = layouts.single()
    val lastLine = layout.lineCount - 1
    assertEquals(expectedText.length, layout.getLineEnd(lastLine, visibleEnd = true))
    assertFalse("Text '$expectedText' must not be ellipsized", layout.isLineEllipsized(lastLine))
    assertFalse("Text '$expectedText' must not overflow vertically", layout.didOverflowHeight)
  }

  /** Shows the "Start now" button only when canStartNow is true and forwards its click. */
  @Test
  fun yourDayCard_showsStartNowButtonOnlyWhenCanStartNowAndInvokesCallback() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sessions =
        listOf(
            DashboardSession(
                id = "started-1",
                startTime = "09:00",
                endTime = "10:30",
                subject = "Already started",
                eventType = EventType.STUDY_SESSION,
                canStartNow = false,
            ),
            DashboardSession(
                id = "upcoming-1",
                startTime = "14:00",
                endTime = "15:30",
                subject = "Upcoming personal",
                eventType = EventType.EXERCISE_SESSION,
                location = "CM5",
                canStartNow = true,
            ),
            DashboardSession(
                id = "group-1",
                startTime = "16:00",
                endTime = "17:00",
                subject = "Group study",
                eventType = EventType.STUDY_SESSION,
                participantCount = 4,
                eventKind = EventKind.GROUP_SESSION,
                canStartNow = false,
            ),
        )
    var startedId: String? = null
    var cardClickedId: String? = null
    composeTestRule.setContent {
      DashboardContent(
          sessions = sessions,
          onEventCardClick = { id, _ -> cardClickedId = id },
          onStartEventNow = { startedId = it },
      )
    }

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(0))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(2))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionParticipantsPill(2))
        .assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(DashboardContentTestTags.sessionStartNowButton(1))
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.dashboard_start_now))
        .performClick()

    assertEquals("upcoming-1", startedId)
    assertNull(cardClickedId)
  }

  /** Verifies that all Compose @Preview functions render and execute cleanly without crashing. */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun previewFunctionsExecuteCleanly() {
    composeTestRule.setContent {
      Column {
        DashboardCurrentSessionStudyPreview()
        DashboardCurrentSessionBreakPreview()
        DashboardCurrentSessionUntrackedPreview()
        DashboardCurrentSessionOvertimePreview()
      }
    }
  }
}
