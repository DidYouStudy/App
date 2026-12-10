// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Covers the Save button's disabled appearance and the pinned area's input handling. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreferencesSaveButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Verifies the disabled container hides a high-contrast underlay without relying on its shade.
   */
  @Test
  fun disabledSaveButtonContainerIsOpaque() {
    composeTestRule.setContent {
      MaterialTheme(
          colorScheme =
              lightColorScheme(
                  background = Color.White,
                  primary = Color.Blue,
                  onSurface = Color.Black,
              )
      ) {
        Box(
            Modifier.fillMaxWidth().height(100.dp).background(Color.Red),
            contentAlignment = Alignment.Center,
        ) {
          WidePillButton(
              text = "Save",
              onClick = {},
              testTag = Tags.SAVE_BUTTON,
              enabled = false,
              emphasized = true,
          )
        }
      }
    }

    val pixels = composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).captureToImage().toPixelMap()
    val sample = pixels[pixels.width / 2, pixels.height / 4]

    assertTrue(
        "The disabled fill should cover the red underlay with a neutral opaque color",
        sample.red > 0.8f &&
            sample.green > 0.8f &&
            sample.blue > 0.8f &&
            abs(sample.red - sample.green) < 0.05f &&
            abs(sample.green - sample.blue) < 0.05f,
    )
  }

  /** Verifies that the pinned input shield consumes taps instead of forwarding them behind it. */
  @Test
  fun pinnedSaveAreaConsumesPointerEvents() {
    var underlyingClicks = 0
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().clickable { underlyingClicks++ })
        Box(
            Modifier.matchParentSize()
                .background(Color.White)
                .consumePointerEvents()
                .testTag(SAVE_AREA_TAG)
        )
      }
    }

    composeTestRule.onNodeWithTag(SAVE_AREA_TAG).performTouchInput { click() }

    assertEquals(0, underlyingClicks)
  }

  /** Verifies the actual Save button uses the primary container when enabled. */
  @Test
  fun enabledSaveButtonUsesPrimaryContainerColor() {
    composeTestRule.setContent {
      MaterialTheme(
          colorScheme =
              lightColorScheme(
                  background = Color.White,
                  primary = Color.Blue,
                  onSurface = Color.Black,
              )
      ) {
        PreferenceScreenStateless(
            selectedStudyTimes = listOf(StudyTime.MORNING),
            selectedSessionLength = SessionLength.ONE_HOUR,
            selectedBreakDuration = BreakDuration.FIVE_MIN,
            selectedBreakFrequency = BreakFrequency.EVERY_30_MIN,
            onImportClick = {},
            onAddLocationClick = {},
            onStudyTimeToggle = {},
            onSessionLengthSelect = {},
            onBreakDurationSelect = {},
            onBreakFrequencySelect = {},
            onSaveClick = {},
            saveEnabled = true,
        )
      }
    }

    val pixels = composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).captureToImage().toPixelMap()
    val sample = pixels[pixels.width / 2, pixels.height / 4]

    assertEquals(Color.Blue, sample)
  }

  /** Renders the enabled preview so its wrapper and shared preview content are covered. */
  @Test
  fun enabledSaveButtonPreviewIsEnabled() {
    composeTestRule.setContent { PreferencesScreenPreview() }

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled()
  }

  /**
   * Renders the disabled preview so its wrapper passes the disabled state to the shared content.
   */
  @Test
  fun disabledSaveButtonPreviewIsDisabled() {
    composeTestRule.setContent { PreferencesScreenSaveDisabledPreview() }

    composeTestRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()
  }

  private companion object {
    const val SAVE_AREA_TAG = "saveAreaInputShield"
    val Tags = PreferencesScreenTestTags
  }
}
