// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.sharedComponents

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.R
import com.android.sample.ui.theme.DidYouStudyTheme

/** Test tags of [TextLimitMessage]. */
object TextLimitMessageTestTags {
  const val MESSAGE = "textLimitMessage"
}

/**
 * Message for under a text field that stops accepting text at [limit] characters, so the user knows
 * why typing no longer works. Shows nothing while the text is shorter than [limit], unless the last
 * edit was cut.
 *
 * @param length Current number of characters in the field.
 * @param limit Most characters the field accepts.
 * @param modifier Modifier applied to the message.
 * @param wasCut Whether the last edit was cut. An emoji that does not fit is dropped whole, which
 *   can leave the text one character below [limit].
 */
@Composable
fun TextLimitMessage(
    length: Int,
    limit: Int,
    modifier: Modifier = Modifier,
    wasCut: Boolean = false,
) {
  if (length < limit && !wasCut) return
  Text(
      text = pluralStringResource(R.plurals.text_limit_reached, limit, limit),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.error,
      modifier =
          modifier.testTag(TextLimitMessageTestTags.MESSAGE).semantics {
            // TalkBack reads the message when it appears, without moving focus off the field.
            liveRegion = LiveRegionMode.Polite
          },
  )
}

/** Design-time preview of the message for a full field. */
@Preview(showBackground = true)
@Composable
internal fun TextLimitMessagePreview() {
  DidYouStudyTheme { TextLimitMessage(length = 100, limit = 100) }
}
