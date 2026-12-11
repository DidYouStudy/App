// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.sharedComponents

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.ui.theme.DidYouStudyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI tests for [ConfirmDeleteEventDialog]. */
@RunWith(AndroidJUnit4::class)
class ConfirmDeleteEventDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  /** Shows the dialog; [onConfirm] and [onDismiss] record that they were called. */
  private fun setDialog(onConfirm: () -> Unit = {}, onDismiss: () -> Unit = {}) {
    composeTestRule.setContent {
      ConfirmDeleteEventDialog(onConfirm = onConfirm, onDismiss = onDismiss)
    }
  }

  /** Returns the resolved text color of the button tagged [buttonTag], whose label is [label]. */
  private fun labelColorOf(buttonTag: String, label: String): Color {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNode(hasText(label) and hasAnyAncestor(hasTestTag(buttonTag)), useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.first().layoutInput.style.color
  }

  /** Verifies the dialog shows the title and both action buttons with their labels. */
  @Test
  fun dialogDisplaysTitleAndCancelAndDeleteButtons() {
    setDialog()

    composeTestRule.onNodeWithTag(ConfirmDeleteEventDialogTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.confirm_delete_event_dialog_title))
    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.CANCEL_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertTextEquals(context.getString(R.string.confirm_delete_event_dialog_cancel))
    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.CONFIRM_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertTextEquals(context.getString(R.string.confirm_delete_event_dialog_confirm))
  }

  /** Verifies the strings match the wording of the design. */
  @Test
  fun dialogTextMatchesTheDesign() {
    setDialog()

    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.TITLE)
        .assertTextEquals("Are you sure you want to delete this event?")
    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.CANCEL_BUTTON)
        .assertTextEquals("Cancel")
    composeTestRule
        .onNodeWithTag(ConfirmDeleteEventDialogTestTags.CONFIRM_BUTTON)
        .assertTextEquals("Delete")
  }

  /** Verifies tapping "Delete" invokes onConfirm and nothing else. */
  @Test
  fun tappingDeleteInvokesOnlyOnConfirm() {
    var confirmed = 0
    var dismissed = 0
    setDialog(onConfirm = { confirmed++ }, onDismiss = { dismissed++ })

    composeTestRule.onNodeWithTag(ConfirmDeleteEventDialogTestTags.CONFIRM_BUTTON).performClick()

    assertEquals(1, confirmed)
    assertEquals(0, dismissed)
  }

  /** Verifies tapping "Cancel" invokes onDismiss and nothing else. */
  @Test
  fun tappingCancelInvokesOnlyOnDismiss() {
    var confirmed = 0
    var dismissed = 0
    setDialog(onConfirm = { confirmed++ }, onDismiss = { dismissed++ })

    composeTestRule.onNodeWithTag(ConfirmDeleteEventDialogTestTags.CANCEL_BUTTON).performClick()

    assertEquals(0, confirmed)
    assertEquals(1, dismissed)
  }

  /**
   * Verifies the system Back action invokes onDismiss and not onConfirm. Tapping outside the dialog
   * reaches the same onDismissRequest callback, as the dialog wires both to onDismiss.
   */
  @Test
  fun pressingBackInvokesOnlyOnDismiss() {
    var confirmed = 0
    var dismissed = 0
    setDialog(onConfirm = { confirmed++ }, onDismiss = { dismissed++ })

    Espresso.pressBack()
    composeTestRule.waitForIdle()

    assertEquals(0, confirmed)
    assertEquals(1, dismissed)
  }

  /** Verifies "Delete" is drawn in the theme's error color while "Cancel" is not. */
  @Test
  fun deleteButtonUsesTheErrorColorAndCancelDoesNot() {
    var errorColor = Color.Unspecified
    composeTestRule.setContent {
      DidYouStudyTheme(darkTheme = false, dynamicColor = false) {
        errorColor = MaterialTheme.colorScheme.error
        ConfirmDeleteEventDialog(onConfirm = {}, onDismiss = {})
      }
    }

    val deleteColor =
        labelColorOf(
            ConfirmDeleteEventDialogTestTags.CONFIRM_BUTTON,
            context.getString(R.string.confirm_delete_event_dialog_confirm),
        )
    val cancelColor =
        labelColorOf(
            ConfirmDeleteEventDialogTestTags.CANCEL_BUTTON,
            context.getString(R.string.confirm_delete_event_dialog_cancel),
        )

    assertNotEquals(Color.Unspecified, errorColor)
    assertEquals(errorColor, deleteColor)
    assertNotEquals(errorColor, cancelColor)
  }

  /** Verifies both light and dark dialog previews compose without errors. */
  @Test
  fun lightAndDarkPreviewsRender() {
    composeTestRule.setContent {
      ConfirmDeleteEventDialogLightPreview()
      ConfirmDeleteEventDialogDarkPreview()
    }
    composeTestRule.waitForIdle()
  }
}
