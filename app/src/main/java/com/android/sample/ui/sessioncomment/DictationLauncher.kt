// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import androidx.compose.runtime.Composable

/**
 * Returns an action that opens the system speech recognizer
 * (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, free-form language model).
 *
 * The first recognized result is passed to [onText]; a cancelled or empty result calls nothing.
 * When no speech app can handle the request, [onUnavailable] is called instead of launching.
 *
 * @param onText receives the recognized text.
 * @param onUnavailable called when voice input is not available on this device.
 */
@Composable
internal fun rememberDictationLauncher(
    onText: (String) -> Unit,
    onUnavailable: () -> Unit,
): () -> Unit {
  TODO("Slice A-S2")
}
