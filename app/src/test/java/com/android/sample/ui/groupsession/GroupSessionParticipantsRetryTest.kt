// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.groupsession

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests for the Retry button of [GroupSessionParticipantsSheet]. */
@RunWith(AndroidJUnit4::class)
class GroupSessionParticipantsRetryTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** With a failed username, the Retry button is shown and a tap calls onRetry once. */
  @Test
  fun retryButton_isShownWithTheErrorAndCallsOnRetry() {
    var retries = 0
    showSheet(listOf(participant("ann"), participant("ben", isUnavailable = true))) { retries++ }

    composeTestRule
        .onNodeWithTag(GroupSessionParticipantsTestTags.RETRY)
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, retries)
  }

  /** When every username loaded, there is no error and no Retry button. */
  @Test
  fun retryButton_isHiddenWithoutAnError() {
    showSheet(listOf(participant("ann"), participant("ben")))

    composeTestRule.onNodeWithTag(GroupSessionParticipantsTestTags.RETRY).assertDoesNotExist()
  }

  /** Shows the sheet with every member of [rows] already resolved. */
  private fun showSheet(rows: List<GroupSessionParticipant>, onRetry: () -> Unit = {}) {
    composeTestRule.setContent {
      GroupSessionParticipantsSheet(
          state =
              GroupSessionParticipantsSheetState(
                  sessionSubject = "Physics",
                  participantCount = rows.size,
                  rows = rows,
              ),
          onDismiss = {},
          onRetry = onRetry,
      )
    }
  }

  /** A roster row; an unavailable one has no username, like the ViewModel publishes it. */
  private fun participant(userId: String, isUnavailable: Boolean = false) =
      GroupSessionParticipant(
          userId = userId,
          username = if (isUnavailable) null else userId,
          isHost = false,
          isCurrentUser = false,
          isUnavailable = isUnavailable,
      )
}
