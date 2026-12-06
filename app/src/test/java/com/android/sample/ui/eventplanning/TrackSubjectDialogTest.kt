// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.eventplanning

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.ui.sharedComponents.FormContentTestTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests for [TrackSubjectDialog]. */
@RunWith(AndroidJUnit4::class)
class TrackSubjectDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun dialogDisplaysSubjectNamePriorityMessageAndActionButtons() {
    composeTestRule.setContent {
      TrackSubjectDialog(
          prompt = SubjectTrackingPromptState(subject = "Linear Algebra", isEditing = false),
          onConfirm = {},
          onDecline = {},
          onDismiss = {},
      )
    }

    composeTestRule.onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_TITLE)
        .assertIsDisplayed()
        .assertTextEquals(
            context.getString(R.string.event_planning_track_subject_title, "Linear Algebra")
        )
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(
            context.getString(
                R.string.event_planning_track_subject_message,
                DEFAULT_TRACKED_SUBJECT_PRIORITY,
            )
        )
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_CONFIRM_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertTextEquals(context.getString(R.string.event_planning_track_subject_confirm))
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_DECLINE_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertTextEquals(context.getString(R.string.event_planning_track_subject_decline))
    composeTestRule.onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_ERROR).assertDoesNotExist()
  }

  @Test
  fun tappingConfirmInvokesOnConfirm() {
    var confirmed = false
    composeTestRule.setContent {
      TrackSubjectDialog(
          prompt = SubjectTrackingPromptState(subject = "Linear Algebra", isEditing = false),
          onConfirm = { confirmed = true },
          onDecline = {},
          onDismiss = {},
      )
    }

    composeTestRule.onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_CONFIRM_BUTTON).performClick()

    assertTrue(confirmed)
  }

  @Test
  fun tappingDeclineInvokesOnDecline() {
    var declined = false
    composeTestRule.setContent {
      TrackSubjectDialog(
          prompt = SubjectTrackingPromptState(subject = "Linear Algebra", isEditing = false),
          onConfirm = {},
          onDecline = { declined = true },
          onDismiss = {},
      )
    }

    composeTestRule.onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_DECLINE_BUTTON).performClick()

    assertTrue(declined)
  }

  @Test
  fun errorAndSavingStatesRenderErrorTextAndDisableButtons() {
    composeTestRule.setContent {
      TrackSubjectDialog(
          prompt =
              SubjectTrackingPromptState(
                  subject = "Linear Algebra",
                  isEditing = false,
                  isSaving = true,
                  error = EventPlanningError.FAILED_TO_SAVE_TRACKING_DECISION,
              ),
          onConfirm = {},
          onDecline = {},
          onDismiss = {},
      )
    }

    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(
            context.getString(R.string.event_planning_error_failed_to_save_tracking_decision)
        )
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_CONFIRM_BUTTON)
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(FormContentTestTags.TRACK_SUBJECT_DECLINE_BUTTON)
        .assertIsNotEnabled()
  }

  @Test
  fun lightAndDarkPreviewsRender() {
    composeTestRule.setContent {
      TrackSubjectDialogLightPreview()
      TrackSubjectDialogDarkPreview()
    }
    composeTestRule.waitForIdle()
  }
}
