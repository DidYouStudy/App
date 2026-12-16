// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.sharedComponents

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Checks when [TextLimitMessage] shows and what it says. */
@RunWith(AndroidJUnit4::class)
class TextLimitMessageTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private fun message() = composeTestRule.onNodeWithTag(TextLimitMessageTestTags.MESSAGE)

  /** The message appears exactly at the limit and goes away when the text gets shorter. */
  @Test
  fun message_showsOnlyWhileTheLimitIsReached() {
    var length by mutableIntStateOf(99)
    composeTestRule.setContent { TextLimitMessage(length = length, limit = 100) }
    message().assertDoesNotExist()

    length = 100
    message().assertIsDisplayed()

    length = 99
    message().assertDoesNotExist()
  }

  /** The message also shows below the limit when the last edit was cut. */
  @Test
  fun message_showsBelowTheLimitWhenTheEditWasCut() {
    composeTestRule.setContent { TextLimitMessage(length = 99, limit = 100, wasCut = true) }

    message().assertIsDisplayed()
  }

  /** The message names the limit, also for stored text that is already over it. */
  @Test
  fun message_namesTheLimitForOverLimitText() {
    composeTestRule.setContent { TextLimitMessage(length = 250, limit = 200) }

    message()
        .assertTextEquals(
            context.resources.getQuantityString(R.plurals.text_limit_reached, 200, 200)
        )
  }

  /** TalkBack announces the message when it appears. */
  @Test
  fun message_isALiveRegion() {
    composeTestRule.setContent { TextLimitMessage(length = 100, limit = 100) }

    message()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
  }

  /** The design-time preview renders the message. */
  @Test
  fun preview_showsTheMessage() {
    composeTestRule.setContent { TextLimitMessagePreview() }

    message().assertIsDisplayed()
  }
}
