// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.sample.ui.sessioncomment

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.android.sample.R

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
  val context = LocalContext.current
  val prompt = stringResource(R.string.session_comment_dictation_prompt)
  val currentOnText by rememberUpdatedState(onText)
  val currentOnUnavailable by rememberUpdatedState(onUnavailable)
  val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
        ->
        if (result.resultCode == Activity.RESULT_OK) {
          val spoken =
              result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
          if (!spoken.isNullOrBlank()) currentOnText(spoken)
        }
      }

  return {
    val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    if (intent.resolveActivity(context.packageManager) == null) {
      currentOnUnavailable()
    } else {
      try {
        launcher.launch(intent)
      } catch (_: ActivityNotFoundException) {
        currentOnUnavailable()
      }
    }
  }
}
